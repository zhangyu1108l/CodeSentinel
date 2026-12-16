"""Deterministic custom-rule evaluation corpus and runner (Phase 12.6-D).

The corpus lives at ``test-cases/custom-rules/<language>/*.json``. Each
case freezes its own rule fixtures, one source file, the fixed finding
list a fake model returns and the human annotation of what a correct
reviewer must report.

Running a case goes through the real Phase 12.5 pipeline
(``ReviewService`` -> gate -> applicability -> renderer -> fake LLM ->
attribution -> result builder), so the metrics measure the full rule
path, not a standalone reimplementation. The fake LLM is a fixed,
in-memory list: no network, no real model and no non-determinism are
involved.

Metric definitions (Phase 12.6-D gate):

* precision            = TP / (TP + FP)
* recall               = TP / (TP + FN)
* false_positive_rate  = negative cases with at least one FP / negative cases
* line_localization    = identity matches with intersecting lines / identity matches
  (identity = same rule, category and file; lines ignored)
* rule_match_rate      = TP with the expected rule id / TP
* duplicate_rate       = duplicate reported findings / reported findings

TP/FP/FN keep the Phase 8.8 definition: category, file path and inclusive
line-range intersection. The thresholds in :data:`THRESHOLDS` are the
Phase 12.6-D acceptance values.
"""

from __future__ import annotations

import argparse
import asyncio
import copy
import json
import os
import sys
from collections.abc import Sequence
from dataclasses import dataclass
from pathlib import Path

from pydantic import BaseModel, Field, field_validator, model_validator

from app.context.diff_parser import detect_language
from app.evaluation.metrics import (
    PredictedFinding,
    duplicate_finding_count,
    line_localization_counts,
    match_findings,
)
from app.evaluation.models import EvalLanguage, EvalSource, ExpectedFinding
from app.rules.applicability import decide
from app.rules.canonical import hash_items
from app.rules.models import (
    RuleDetectionType,
    RuleSpec,
    validate_rule_languages,
)
from app.rules.pattern import validate_pattern
from app.rules.pattern_renderer import (
    PATTERN_BLOCK_END,
    PATTERN_BLOCK_START,
)
from app.schemas.code_context import (
    CodeContext,
    FileContext,
    FileDiff,
    FileStatus,
)
from app.schemas.pr_context import PrContext
from app.schemas.review import (
    ReviewFinding,
    ReviewTaskRequest,
    RuleSource,
)

# The offline evaluator never calls the Java service, but settings validates
# this credential at import time. A synthetic value keeps the CLI usable
# without a developer .env; tests set their own value in conftest.
_OFFLINE_JAVA_TOKEN = "offline-custom-rule-evaluation"

#: Phase 12.6-D acceptance thresholds.
THRESHOLDS: dict[str, tuple[str, float]] = {
    "precision": (">=", 0.80),
    "recall": (">=", 0.70),
    "false_positive_rate": ("<=", 0.20),
    "line_localization": (">=", 0.80),
    "rule_match_rate": (">=", 0.80),
    "duplicate_rate": ("<=", 0.0),
}


def default_custom_cases_root() -> Path:
    """The repository ``test-cases/custom-rules`` directory."""

    return Path(__file__).resolve().parents[3] / "test-cases" / "custom-rules"


def _applicable_to_source(rule: RuleSpec, source: EvalSource) -> bool:
    context = CodeContext(
        repository="owner/repo",
        pr_number=1,
        files=[
            FileContext(
                file_diff=FileDiff(
                    path=source.file_path, status=FileStatus.MODIFIED
                )
            )
        ],
    )
    return decide(rule, context).applies


class CustomRuleEvalCase(BaseModel):
    """One annotated custom-rule case with its fixed fake-model output."""

    case_id: str
    language: EvalLanguage
    source: EvalSource
    rules: list[RuleSpec] = Field(min_length=1)
    model_findings: list[ReviewFinding] = Field(default_factory=list)
    expected_findings: list[ExpectedFinding] = Field(default_factory=list)
    negative: bool = False
    # Phase 13.0-E: explicit switch for the PATTERN scanner. None means
    # "enabled when the case has a PATTERN rule"; a false value models a
    # production task whose PATTERN switch was turned off after freezing.
    pattern_enabled: bool | None = None
    notes: str = ""

    @field_validator("case_id")
    @classmethod
    def _reject_blank_case_id(cls, value: str) -> str:
        if not value.strip():
            raise ValueError("case_id must not be blank")
        return value

    @model_validator(mode="after")
    def _validate_annotation(self) -> "CustomRuleEvalCase":
        if self.negative and self.expected_findings:
            raise ValueError(
                "negative cases must not contain expected findings"
            )
        if not self.negative and not self.expected_findings:
            raise ValueError(
                "positive cases must contain at least one expected finding"
            )

        expected_language = (
            "JAVA" if self.language is EvalLanguage.JAVA else "PYTHON"
        )
        detected = detect_language(self.source.file_path)
        if detected.value != expected_language:
            raise ValueError(
                "source file extension does not match the case language"
            )

        rules = {rule.rule_key: rule for rule in self.rules}
        if len(rules) != len(self.rules):
            raise ValueError("rule keys must be unique within one case")

        line_count = len(self.source.code.splitlines())
        for rule in self.rules:
            if rule.detection_type not in (
                RuleDetectionType.PROMPT,
                RuleDetectionType.PATTERN,
            ):
                raise ValueError(
                    "custom-rule evaluation only supports PROMPT and PATTERN"
                )
            if not validate_rule_languages(rule.languages):
                raise ValueError(
                    f"rule {rule.rule_key} has invalid languages"
                )
            if not rule.instruction or not rule.instruction.strip():
                raise ValueError(
                    f"rule {rule.rule_key} must carry an instruction"
                )
            if rule.detection_type is RuleDetectionType.PATTERN:
                if not validate_pattern(rule.pattern).valid:
                    raise ValueError(
                        f"rule {rule.rule_key} has an invalid PATTERN pattern"
                    )
            elif rule.pattern is not None:
                raise ValueError(
                    f"PROMPT rule {rule.rule_key} must not carry a pattern"
                )

        for expected in self.expected_findings:
            rule = rules.get(expected.rule_id)
            if rule is None:
                raise ValueError(
                    f"expected rule_id is not in the case rules: "
                    f"{expected.rule_id}"
                )
            if expected.category is not rule.category:
                raise ValueError(
                    f"expected category does not match rule "
                    f"{expected.rule_id}"
                )
            if expected.severity is not rule.severity:
                raise ValueError(
                    f"expected severity does not match rule "
                    f"{expected.rule_id}"
                )
            if expected.file_path != self.source.file_path:
                raise ValueError(
                    "expected finding file_path must be the case source file"
                )
            if expected.end_line > line_count:
                raise ValueError(
                    f"expected line range exceeds the source file: "
                    f"{expected.rule_id}"
                )
            if not _applicable_to_source(rule, self.source):
                raise ValueError(
                    f"expected rule is not applicable to the case: "
                    f"{expected.rule_id}"
                )
        return self


@dataclass(frozen=True)
class CaseOutcome:
    """Final findings and match counts for one executed case."""

    case_id: str
    negative: bool
    expected: list[ExpectedFinding]
    predicted: list[PredictedFinding]
    true_positives: int
    false_positives: int
    false_negatives: int
    rule_matches: int
    severity_matches: int
    identity_matches: int
    localized_matches: int
    duplicates: int
    review_status: str
    execution_status: str | None
    rule_records: tuple[tuple[str, str, str | None], ...] = ()
    has_pattern: bool = False
    candidates_submitted: int = 0
    candidates_confirmed: int = 0


class CustomRuleEvalReport(BaseModel):
    """Aggregated Phase 12.6-D metrics and threshold decision."""

    cases: int
    positive_cases: int
    negative_cases: int
    expected_total: int
    predicted_total: int
    true_positives: int
    false_positives: int
    false_negatives: int
    rule_matches: int
    severity_matches: int
    identity_matches: int
    localized_matches: int
    duplicates: int
    cases_with_false_positives: int
    precision: float | None = None
    recall: float | None = None
    false_positive_rate: float | None = None
    line_localization: float | None = None
    rule_match_rate: float | None = None
    duplicate_rate: float | None = None
    severity_match_rate: float | None = None
    f1: float | None = None
    pattern_cases: int = 0
    candidates_submitted: int = 0
    candidates_confirmed: int = 0
    candidate_confirmation_rate: float | None = None

    def metric_value(self, name: str) -> float | None:
        return getattr(self, name)

    def threshold_failures(self) -> list[str]:
        failures: list[str] = []
        for name, (operator, threshold) in THRESHOLDS.items():
            value = self.metric_value(name)
            if value is None:
                failures.append(f"{name} is undefined")
                continue
            if operator == ">=" and value < threshold:
                failures.append(
                    f"{name} {value:.4f} < {threshold:.2f}"
                )
            elif operator == "<=" and value > threshold:
                failures.append(
                    f"{name} {value:.4f} > {threshold:.2f}"
                )
        return failures

    def passed(self) -> bool:
        return not self.threshold_failures()

    def format_terminal(self) -> str:
        lines = [
            "Custom-rule evaluation (Phase 12.6-D)",
            f"  cases: {self.cases} "
            f"(positive={self.positive_cases}, "
            f"negative={self.negative_cases})",
            f"  expected findings: {self.expected_total}; "
            f"predicted findings: {self.predicted_total}",
            f"  TP={self.true_positives} FP={self.false_positives} "
            f"FN={self.false_negatives}",
            "",
        ]
        labels = {
            "precision": "Precision",
            "recall": "Recall",
            "false_positive_rate": "False Positive Rate",
            "line_localization": "Line Localization",
            "rule_match_rate": "Rule Match",
            "duplicate_rate": "Duplicate Rate",
        }
        for name, (operator, threshold) in THRESHOLDS.items():
            value = self.metric_value(name)
            shown = "undefined" if value is None else f"{value:.4f}"
            status = (
                "PASS"
                if value is not None
                and (
                    (operator == ">=" and value >= threshold)
                    or (operator == "<=" and value <= threshold)
                )
                else "FAIL"
            )
            lines.append(
                f"  {labels[name]:<20} {shown:>9}  "
                f"{operator} {threshold:.2f}  {status}"
            )
        lines.append(
            f"  {'F1':<20} "
            f"{'undefined' if self.f1 is None else f'{self.f1:.4f}':>9}  "
            "(informational)"
        )
        if self.pattern_cases:
            confirmation = (
                "undefined"
                if self.candidate_confirmation_rate is None
                else f"{self.candidate_confirmation_rate:.4f}"
            )
            lines.append(
                f"  PATTERN cases={self.pattern_cases}, "
                f"candidates submitted={self.candidates_submitted}, "
                f"confirmed={self.candidates_confirmed}, "
                f"candidate confirmation={confirmation}"
            )
        lines.append("")
        failures = self.threshold_failures()
        lines.append("RESULT: PASS" if not failures else "RESULT: FAIL")
        for failure in failures:
            lines.append(f"  - {failure}")
        return "\n".join(lines)


class _FixedLlm:
    """Deterministic LLM stub used by the evaluation runner."""

    def __init__(self, findings: Sequence[ReviewFinding]):
        self._findings = copy.deepcopy(list(findings))
        self.last_messages: list[dict] = []

    async def generate_findings(self, messages) -> list[ReviewFinding]:
        self.last_messages = copy.deepcopy(list(messages))
        return copy.deepcopy(self._findings)


class _FixedPrContextClient:
    """Deterministic Java boundary used by the evaluation runner."""

    def __init__(self, context: PrContext):
        self._context = context

    async def fetch(self, task_id: int) -> PrContext:
        return self._context


def _submitted_candidates(
    messages: Sequence[dict],
) -> tuple[tuple[str, int, str, int], ...]:
    """Read the PATTERN candidates the fake model really received.

    The evaluation parses the rendered ``<pattern_candidates>`` block
    instead of trusting scanner counters: truncation and unsafe-rule
    removal happen in the renderer, so the prompt is the only reliable
    evidence of what reached the model.
    """
    text = "\n".join(
        str(message.get("content", "")) for message in messages
    )
    start = text.find(PATTERN_BLOCK_START)
    end = text.find(PATTERN_BLOCK_END, start + len(PATTERN_BLOCK_START))
    if start < 0 or end < 0:
        return ()
    submitted: list[tuple[str, int, str, int]] = []
    for line in text[start:end].splitlines():
        line = line.strip()
        if not line.startswith("{"):
            continue
        record = json.loads(line)
        rule_key = record.get("rule_key")
        rule_version = record.get("rule_version")
        for candidate in record.get("candidates", []):
            submitted.append(
                (
                    rule_key,
                    rule_version,
                    candidate.get("file_path"),
                    candidate.get("line"),
                )
            )
    return tuple(submitted)


def _confirmed_candidates(
    submitted: Sequence[tuple[str, int, str, int]],
    findings: Sequence[ReviewFinding],
) -> int:
    """Count submitted candidates covered by an accepted PATTERN finding."""
    confirmed = 0
    for rule_key, rule_version, file_path, line in submitted:
        if line is None:
            continue
        if any(
            finding.rule_source is RuleSource.CUSTOM
            and finding.rule_id == rule_key
            and finding.rule_version == rule_version
            and finding.file_path == file_path
            and finding.start_line <= line <= finding.end_line
            for finding in findings
        ):
            confirmed += 1
    return confirmed


def _has_pattern(case: CustomRuleEvalCase) -> bool:
    return any(
        rule.detection_type is RuleDetectionType.PATTERN for rule in case.rules
    )


def _synthetic_added_patch(code: str) -> tuple[str, int]:
    """A complete added-file patch so the scanner sees every source line.

    The corpus stores one source file and no diff. PATTERN execution only
    scans changed head-side lines, so the evaluation task treats the whole
    annotated sample as added code. This is a test fixture, not a production
    diff parser change.
    """
    lines = code.replace("\r\n", "\n").replace("\r", "\n").split("\n")
    if lines and lines[-1] == "":
        lines.pop()
    body = "\n".join(f"+{line}" for line in lines)
    patch = f"@@ -0,0 +1,{len(lines)} @@\n{body}\n"
    return patch, len(lines)


def _snapshot_payload(case: CustomRuleEvalCase) -> dict:
    return {
        "schema_version": 1,
        "snapshot_id": 1,
        "task_id": 1,
        "repository": "owner/repo",
        "hash": hash_items(case.rules),
        "status": "READY",
        "reason": None,
        "excluded_count": 0,
        "excluded": [],
        "items": [
            rule.model_dump(mode="json") for rule in case.rules
        ],
    }


def _pr_context(case: CustomRuleEvalCase) -> PrContext:
    has_pattern = _has_pattern(case)
    patch = None
    additions = 0
    status = "modified"
    if has_pattern:
        patch, additions = _synthetic_added_patch(case.source.code)
        status = "added"
    return PrContext.model_validate(
        {
            "taskId": 1,
            "owner": "owner",
            "repo": "repo",
            "prNumber": 1,
            "commitSha": "eval-commit",
            "title": case.case_id,
            "state": "open",
            "baseRef": "main",
            "headRef": "eval",
            "files": [
                {
                    "path": case.source.file_path,
                    "previousPath": None,
                    "status": status,
                    "additions": additions,
                    "deletions": 0,
                    "changes": additions,
                    "patch": patch,
                    "blobUrl": None,
                    "content_available": True,
                    "content_truncated": False,
                    "content_reason": None,
                    "content": case.source.code,
                }
            ],
            "rulesEnabled": True,
            "rules": _snapshot_payload(case),
        }
    )


def run_case(case: CustomRuleEvalCase) -> CaseOutcome:
    """Execute one case through the real review pipeline and match it."""
    os.environ.setdefault("JAVA_SERVICE_INTERNAL_TOKEN", _OFFLINE_JAVA_TOKEN)
    from app.services.review_service import ReviewService

    llm = _FixedLlm(case.model_findings)
    service = ReviewService(
        llm_service=llm,
        pr_context_client=_FixedPrContextClient(_pr_context(case)),
        pattern_enabled=(
            _has_pattern(case)
            if case.pattern_enabled is None
            else case.pattern_enabled
        ),
    )
    result = asyncio.run(
        service.review(
            ReviewTaskRequest(
                task_id=1,
                repository="owner/repo",
                pr_number=1,
                commit_sha="eval-commit",
                files=[],
            )
        )
    )

    predicted = [
        PredictedFinding.from_review_finding(finding)
        for finding in result.findings
    ]
    match = match_findings(
        case.expected_findings, predicted, case_id=case.case_id
    )
    identity_matches, localized_matches = line_localization_counts(
        case.expected_findings, predicted
    )
    execution_status = (
        result.rule_execution.status.value
        if result.rule_execution is not None
        else None
    )
    rule_records = (
        tuple(
            (
                record.rule_key,
                record.status.value,
                record.reason.value if record.reason is not None else None,
            )
            for record in result.rule_execution.records
        )
        if result.rule_execution is not None
        else ()
    )
    submitted = _submitted_candidates(llm.last_messages)
    return CaseOutcome(
        case_id=case.case_id,
        negative=case.negative,
        expected=list(case.expected_findings),
        predicted=predicted,
        true_positives=match.true_positives,
        false_positives=match.false_positives,
        false_negatives=match.false_negatives,
        rule_matches=match.rule_matches,
        severity_matches=match.severity_matches,
        identity_matches=identity_matches,
        localized_matches=localized_matches,
        duplicates=duplicate_finding_count(predicted),
        review_status=result.status,
        execution_status=execution_status,
        rule_records=rule_records,
        has_pattern=_has_pattern(case),
        candidates_submitted=len(submitted),
        candidates_confirmed=_confirmed_candidates(
            submitted, result.findings
        ),
    )


def run_cases(cases: Sequence[CustomRuleEvalCase]) -> list[CaseOutcome]:
    return [run_case(case) for case in cases]


def aggregate_outcomes(
    outcomes: Sequence[CaseOutcome],
) -> CustomRuleEvalReport:
    true_positives = sum(outcome.true_positives for outcome in outcomes)
    false_positives = sum(outcome.false_positives for outcome in outcomes)
    false_negatives = sum(outcome.false_negatives for outcome in outcomes)
    rule_matches = sum(outcome.rule_matches for outcome in outcomes)
    severity_matches = sum(outcome.severity_matches for outcome in outcomes)
    identity_matches = sum(outcome.identity_matches for outcome in outcomes)
    localized_matches = sum(
        outcome.localized_matches for outcome in outcomes
    )
    duplicates = sum(outcome.duplicates for outcome in outcomes)
    predicted_total = true_positives + false_positives
    expected_total = true_positives + false_negatives
    negative = [outcome for outcome in outcomes if outcome.negative]
    cases_with_false_positives = sum(
        1 for outcome in negative if outcome.false_positives > 0
    )

    precision = (
        true_positives / predicted_total if predicted_total else None
    )
    recall = true_positives / expected_total if expected_total else None
    false_positive_rate = (
        cases_with_false_positives / len(negative) if negative else None
    )
    line_localization = (
        localized_matches / identity_matches if identity_matches else None
    )
    rule_match_rate = (
        rule_matches / true_positives if true_positives else None
    )
    duplicate_rate = (
        duplicates / predicted_total if predicted_total else None
    )
    severity_match_rate = (
        severity_matches / true_positives if true_positives else None
    )
    f1 = (
        None
        if precision is None or recall is None
        else (
            0.0
            if precision + recall == 0
            else 2 * precision * recall / (precision + recall)
        )
    )
    pattern_outcomes = [
        outcome for outcome in outcomes if outcome.has_pattern
    ]
    candidates_submitted = sum(
        outcome.candidates_submitted for outcome in pattern_outcomes
    )
    candidates_confirmed = sum(
        outcome.candidates_confirmed for outcome in pattern_outcomes
    )
    candidate_confirmation_rate = (
        candidates_confirmed / candidates_submitted
        if candidates_submitted
        else None
    )
    return CustomRuleEvalReport(
        cases=len(outcomes),
        positive_cases=sum(1 for outcome in outcomes if not outcome.negative),
        negative_cases=len(negative),
        expected_total=expected_total,
        predicted_total=predicted_total,
        true_positives=true_positives,
        false_positives=false_positives,
        false_negatives=false_negatives,
        rule_matches=rule_matches,
        severity_matches=severity_matches,
        identity_matches=identity_matches,
        localized_matches=localized_matches,
        duplicates=duplicates,
        cases_with_false_positives=cases_with_false_positives,
        precision=precision,
        recall=recall,
        false_positive_rate=false_positive_rate,
        line_localization=line_localization,
        rule_match_rate=rule_match_rate,
        duplicate_rate=duplicate_rate,
        severity_match_rate=severity_match_rate,
        f1=f1,
        pattern_cases=len(pattern_outcomes),
        candidates_submitted=candidates_submitted,
        candidates_confirmed=candidates_confirmed,
        candidate_confirmation_rate=candidate_confirmation_rate,
    )


def evaluate_cases(
    cases: Sequence[CustomRuleEvalCase],
) -> CustomRuleEvalReport:
    return aggregate_outcomes(run_cases(cases))


def load_custom_rule_cases(
    root: Path | None = None,
) -> list[CustomRuleEvalCase]:
    """Load every custom-rule case, failing loudly on duplicates."""
    base = Path(root) if root is not None else default_custom_cases_root()
    if not base.is_dir():
        raise ValueError(f"custom-rule cases directory not found: {base}")
    cases: list[CustomRuleEvalCase] = []
    for path in sorted(base.rglob("*.json")):
        try:
            cases.append(
                CustomRuleEvalCase.model_validate_json(
                    path.read_text(encoding="utf-8")
                )
            )
        except Exception as error:
            raise ValueError(
                f"invalid custom-rule evaluation case: {path}"
            ) from error
    seen: set[str] = set()
    for case in cases:
        if case.case_id in seen:
            raise ValueError(f"duplicate custom-rule case id: {case.case_id}")
        seen.add(case.case_id)
    return sorted(cases, key=lambda case: case.case_id)


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Run the deterministic custom-rule evaluation corpus."
    )
    parser.add_argument(
        "--root",
        type=Path,
        default=None,
        help="override the test-cases/custom-rules directory",
    )
    args = parser.parse_args(argv)
    cases = load_custom_rule_cases(args.root)
    report = evaluate_cases(cases)
    print(report.format_terminal())
    return 0 if report.passed() else 1


if __name__ == "__main__":  # pragma: no cover - CLI entry point
    sys.exit(main())
