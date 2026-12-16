"""Phase 13.0-E deterministic PATTERN rule evaluation.

The corpus under ``test-cases/custom-rules-pattern`` is a human annotation
like the Phase 12.6-D corpus.  Every outcome is produced by the real review
pipeline (``ReviewService`` -> gate -> scanner -> executor -> fake LLM ->
attribution -> result builder).  The fake LLM is a fixed in-memory list, so
no network, real model, GitHub or database call is involved.

Metrics are reported only for this deterministic corpus.  They are not a
measurement of real DeepSeek review quality.
"""

from __future__ import annotations

import json
from pathlib import Path

import pytest
from pydantic import ValidationError

from app.evaluation.custom_rules import (
    CustomRuleEvalCase,
    aggregate_outcomes,
    load_custom_rule_cases,
    run_case,
)
from app.rules import pattern as pattern_module
from app.rules.attribution import attribute_findings
from app.rules.gate import evaluate_rules_gate
from app.rules.pattern import (
    PatternCandidate,
    PatternScanLimits,
    PatternScanOutcome,
    scan_pattern_candidates,
)
from app.rules.pattern_renderer import (
    PatternRenderableRule,
    render_pattern_candidates_block,
)
from app.rules.result_models import RuleExecutionReason
from app.schemas.review import (
    Category,
    ReviewFinding,
    RuleSource,
    Severity,
)
from tests.rule_execution_helpers import (
    make_file_context,
    make_payload,
    make_rule,
)
from app.schemas.code_context import CodeContext

PATTERN_ROOT = (
    Path(__file__).resolve().parents[2]
    / "test-cases"
    / "custom-rules-pattern"
)


@pytest.fixture(scope="module")
def pattern_cases():
    return load_custom_rule_cases(PATTERN_ROOT)


@pytest.fixture(scope="module")
def pattern_outcomes(pattern_cases):
    return [run_case(case) for case in pattern_cases]


def case_by_id(cases, case_id):
    matches = [case for case in cases if case.case_id == case_id]
    assert len(matches) == 1
    return matches[0]


class TestCorpus:
    def test_corpus_shape_is_frozen(self, pattern_cases):
        assert len(pattern_cases) == 10
        assert sum(1 for case in pattern_cases if case.negative) == 5
        assert sum(
            len(case.expected_findings) for case in pattern_cases
        ) == 6
        assert all(
            any(
                rule.detection_type.value == "PATTERN"
                for rule in case.rules
            )
            for case in pattern_cases
        )
        assert len({case.case_id for case in pattern_cases}) == 10

    def test_one_case_exercises_mixed_prompt_and_pattern(self, pattern_cases):
        case = case_by_id(pattern_cases, "pattern-java-003")
        detection = {
            rule.detection_type.value for rule in case.rules
        }
        assert detection == {"PROMPT", "PATTERN"}
        assert len(case.expected_findings) == 2


class TestMetrics:
    def test_reported_metrics_are_computed_from_pipeline_outcomes(
        self, pattern_outcomes
    ):
        report = aggregate_outcomes(pattern_outcomes)

        assert report.cases == 10
        assert report.pattern_cases == 10
        assert report.positive_cases == 5
        assert report.negative_cases == 5
        assert report.expected_total == 6
        assert report.predicted_total == 5
        assert (report.true_positives, report.false_positives,
                report.false_negatives) == (5, 0, 1)
        assert report.precision == pytest.approx(1.0)
        assert report.recall == pytest.approx(5 / 6)
        assert report.f1 == pytest.approx(10 / 11)
        assert report.false_positive_rate == pytest.approx(0.0)
        assert report.duplicate_rate == pytest.approx(0.0)
        assert report.line_localization == pytest.approx(1.0)
        assert report.rule_match_rate == pytest.approx(1.0)
        assert report.candidates_submitted == 6
        assert report.candidates_confirmed == 4
        assert report.candidate_confirmation_rate == pytest.approx(2 / 3)

    def test_terminal_report_shows_f1_and_candidate_confirmation(
        self, pattern_outcomes
    ):
        text = aggregate_outcomes(pattern_outcomes).format_terminal()

        assert "F1" in text
        assert "candidate confirmation" in text
        assert "PATTERN cases=10" in text


class TestScenarioOutcomes:
    def test_normal_hit_keeps_snapshot_metadata(self, pattern_cases):
        outcome = run_case(case_by_id(pattern_cases, "pattern-java-001"))

        assert (outcome.true_positives, outcome.false_positives,
                outcome.false_negatives) == (1, 0, 0)
        assert outcome.candidates_submitted == 1
        assert outcome.candidates_confirmed == 1
        assert outcome.predicted[0].rule_id == "CS-SEC-PARAM-001"
        assert outcome.predicted[0].severity is Severity.HIGH
        assert outcome.predicted[0].category is Category.SECURITY

    def test_no_match_submits_no_candidate(self, pattern_cases):
        outcome = run_case(case_by_id(pattern_cases, "pattern-java-002"))

        assert outcome.predicted == []
        assert outcome.candidates_submitted == 0

    def test_model_rejection_is_not_a_finding(self, pattern_cases):
        outcome = run_case(case_by_id(pattern_cases, "pattern-java-004"))

        assert outcome.negative is True
        assert outcome.predicted == []
        assert outcome.candidates_submitted == 1
        assert outcome.candidates_confirmed == 0

    def test_forged_metadata_is_overridden(self, pattern_cases):
        outcome = run_case(case_by_id(pattern_cases, "pattern-java-005"))

        assert outcome.true_positives == 1
        finding = outcome.predicted[0]
        assert finding.rule_id == "CS-SEC-PARAM-001"
        assert finding.category is Category.SECURITY
        assert finding.severity is Severity.HIGH

    def test_wrong_attribution_is_rejected(self, pattern_cases):
        outcome = run_case(case_by_id(pattern_cases, "pattern-java-006"))

        assert outcome.predicted == []
        assert (outcome.true_positives, outcome.false_positives,
                outcome.false_negatives) == (0, 0, 1)
        assert outcome.candidates_submitted == 1
        assert outcome.candidates_confirmed == 0

    def test_unexecuted_rule_claim_is_rejected(self, pattern_cases):
        outcome = run_case(case_by_id(pattern_cases, "pattern-java-007"))

        assert outcome.predicted == []
        assert outcome.rule_records == (
            ("CS-SEC-PY-PARAM-001", "SKIPPED", "LANGUAGE_MISMATCH"),
        )
    def test_switch_off_never_scans_or_accepts(self, pattern_cases):
        outcome = run_case(case_by_id(pattern_cases, "pattern-java-008"))

        assert outcome.predicted == []
        assert outcome.candidates_submitted == 0
        assert outcome.rule_records == (
            ("CS-SEC-PARAM-001", "SKIPPED", "DISABLED"),
        )

    def test_python_hit_is_attributed(self, pattern_cases):
        outcome = run_case(case_by_id(pattern_cases, "pattern-python-001"))

        assert outcome.true_positives == 1
        assert outcome.predicted[0].severity is Severity.CRITICAL
        assert outcome.candidates_confirmed == 1


class TestInvalidPattern:
    @pytest.mark.parametrize(
        "pattern",
        [
            "(",  # syntax error
            "(?=foo)",  # lookaround is outside the shared dialect
            "(?P<name>a)",  # Python named group is not portable
        ],
    )
    def test_invalid_or_incompatible_regex_is_rejected(
        self, pattern_cases, pattern
    ):
        data = case_by_id(
            pattern_cases, "pattern-java-001"
        ).model_dump(mode="json")
        data["rules"][0]["pattern"] = pattern

        with pytest.raises(ValidationError, match="invalid PATTERN pattern"):
            CustomRuleEvalCase.model_validate(data)


class _RaisingPattern:
    def search(self, _text, timeout=None):
        assert timeout is not None
        raise TimeoutError


def _scan_context():
    return CodeContext(
        repository="owner/repo",
        pr_number=1,
        files=[
            make_file_context(
                "src/A.java",
                content="TODO\n",
                changed_ranges=[(1, 1)],
            )
        ],
    )


def _scan_gate():
    rule = make_rule(
        detection_type="PATTERN",
        pattern="TODO",
        title="Find TODOs",
        description="Changed lines must not keep TODO markers.",
        instruction="Flag TODO markers in changed lines.",
    )
    return evaluate_rules_gate(
        True, make_payload([rule]), task_id=1, repository="owner/repo"
    )


class TestScanFailureMatrix:
    def test_timeout_is_reported_not_treated_as_no_match(self, monkeypatch):
        gate = _scan_gate()
        monkeypatch.setattr(
            pattern_module.regex,
            "compile",
            lambda _pattern: _RaisingPattern(),
        )
        result = scan_pattern_candidates(
            gate,
            _scan_context(),
            PatternScanLimits(
                line_timeout_seconds=0.05, task_budget_seconds=2
            ),
        )
        scan = next(iter(result.rules.values()))

        assert scan.outcome is PatternScanOutcome.FAILED
        assert scan.reason is RuleExecutionReason.PATTERN_TIMEOUT

    def test_task_budget_exhaustion_is_reported(self, monkeypatch):
        gate = _scan_gate()
        monkeypatch.setattr(
            pattern_module.regex,
            "compile",
            lambda _pattern: _RaisingPattern(),
        )
        result = scan_pattern_candidates(
            gate,
            _scan_context(),
            PatternScanLimits(
                line_timeout_seconds=10.0, task_budget_seconds=0.001
            ),
        )
        scan = next(iter(result.rules.values()))

        assert scan.outcome is PatternScanOutcome.FAILED
        assert scan.reason is RuleExecutionReason.PATTERN_BUDGET_EXCEEDED


class TestTruncationAndUnknownKey:
    def test_candidate_truncation_removes_tail_evidence(self):
        rule = make_rule(
            detection_type="PATTERN",
            pattern="TODO",
            title="Find TODOs",
            description="Changed lines must not keep TODO markers.",
            instruction="Flag TODO markers in changed lines.",
        )
        candidates = tuple(
            PatternCandidate(rule.rule_key, rule.rule_version, "src/A.java", line)
            for line in range(1, 11)
        )
        item = PatternRenderableRule(rule, candidates, len(candidates))
        full = render_pattern_candidates_block([item], max_chars=10000)
        trimmed = render_pattern_candidates_block(
            [item], max_chars=full.chars - 1
        )

        assert trimmed.block is not None
        assert trimmed.chars < full.chars
        assert len(
            trimmed.submitted[(rule.rule_key, rule.rule_version)]
        ) < len(candidates)
        records = [
            json.loads(line)
            for line in trimmed.block.splitlines()
            if line.startswith("{")
        ]
        assert records[0]["truncated"] is True

    def test_unknown_key_custom_claim_is_downgraded_to_ai(self):
        rule = make_rule()
        gate = evaluate_rules_gate(
            True, make_payload([rule]), task_id=1, repository="owner/repo"
        )
        finding = ReviewFinding(
            category=Category.SECURITY,
            severity=Severity.HIGH,
            confidence=0.8,
            rule_id="UNKNOWN-RULE-001",
            rule_source=RuleSource.CUSTOM,
            rule_version=7,
            title="Unknown key",
            file_path="src/A.java",
            start_line=1,
            end_line=1,
            description="Unknown keys keep Phase 12 semantics.",
            reason="No frozen rule carries this key.",
            suggestion="Report it as an AI finding.",
            references=[],
        )

        attribution = attribute_findings(
            [finding],
            gate,
            context=None,
            executed_keys=frozenset(),
        )

        accepted = attribution.accepted[0]
        assert accepted.accepted is True
        assert accepted.finding.rule_source is RuleSource.AI
        assert accepted.finding.rule_version is None
