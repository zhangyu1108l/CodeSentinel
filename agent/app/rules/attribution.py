"""Deterministic finding-source validation against a frozen snapshot.

REV 3.2 D6: source/version are never trusted from a model.  This module is
a pure guard used by the shared fixture tests; it does not execute rules,
build prompts or touch the production review service.  It mirrors the Java
result-path rule: CUSTOM must hit an included winner with matching version,
while AI / STATIC / null source may not occupy *any* snapshot key.
"""

from __future__ import annotations

from collections.abc import Mapping, Sequence
from dataclasses import dataclass, field
from typing import Any

from pydantic import ValidationError

from app.rules.gate import RuleGateResult
from app.schemas.code_context import CodeContext, FileStatus
from app.schemas.review import ReviewFinding, RuleSource
from app.schemas.static_analysis import is_repo_relative_path


@dataclass(frozen=True)
class FindingDecision:
    rule_id: str
    accepted: bool
    code: str
    finding: ReviewFinding | None = None


@dataclass(frozen=True)
class AttributionResult:
    decisions: tuple[FindingDecision, ...]
    # Phase 12.5-C: accepted CUSTOM counts by (rule_key, rule_version).
    custom_counts: Mapping[tuple[str, int], int] = field(
        default_factory=dict
    )

    @property
    def accepted(self) -> tuple[FindingDecision, ...]:
        return tuple(item for item in self.decisions if item.accepted)

    @property
    def rejected(self) -> tuple[FindingDecision, ...]:
        return tuple(item for item in self.decisions if not item.accepted)


def _coerce(value: Any) -> ReviewFinding:
    if isinstance(value, ReviewFinding):
        return value
    try:
        return ReviewFinding.model_validate(value)
    except (ValidationError, TypeError, ValueError) as error:
        raise ValueError(f"invalid finding for attribution: {error}") from error


def validate_finding_sources(
    findings: Sequence[Any], gate: RuleGateResult
) -> AttributionResult:
    """Classify each finding as accepted or rejected against ``gate``."""

    included = {
        (item.rule_key, item.rule_version) for item in gate.executable_items
    }
    all_keys = {item.rule_key for item in gate.executable_items}
    all_keys.update(item.rule_key for item in gate.excluded)

    decisions: list[FindingDecision] = []
    for value in findings:
        finding = _coerce(value)
        rule_id = finding.rule_id
        if finding.rule_source is RuleSource.CUSTOM:
            identity = (rule_id, finding.rule_version)
            accepted = identity in included
            code = "CUSTOM" if accepted else "custom_not_included"
        elif rule_id in all_keys:
            accepted = False
            code = "snapshot_key_reserved"
        else:
            accepted = True
            code = (
                finding.rule_source.value
                if finding.rule_source is not None
                else "AI"
            )
        decisions.append(
            FindingDecision(
                rule_id=rule_id,
                accepted=accepted,
                code=code,
                finding=finding,
            )
        )
    return AttributionResult(decisions=tuple(decisions))


def _known_paths(context: CodeContext) -> set[str]:
    """Head-side repository paths that are legitimately in this review."""
    paths: set[str] = set()
    for file_context in context.files:
        path = file_context.file_diff.path
        if (
            is_repo_relative_path(path)
            and file_context.file_diff.status is not FileStatus.REMOVED
        ):
            paths.add(path)
    return paths


def _line_limit(file_context) -> int:
    """Largest head-side line known for one changed file."""
    if file_context.line_count > 0:
        return file_context.line_count
    limit = 0
    for changed in file_context.file_diff.changed_ranges:
        limit = max(limit, changed.end_line)
    for hunk in file_context.file_diff.hunks:
        for line in hunk.lines:
            if line.new_line_no is not None:
                limit = max(limit, line.new_line_no)
    return limit


def _guard_ok(finding: ReviewFinding, context: CodeContext | None) -> bool:
    """Path and line guard. Skipped only when no context was loaded at all.

    With no context the historical Phase 5 behaviour is preserved: findings
    are not rejected because context could not be fetched. When a context
    exists every finding must point at a real head-side file in that PR.
    """
    if context is None:
        return True
    path = finding.file_path
    if not is_repo_relative_path(path) or path not in _known_paths(context):
        return False
    if finding.start_line < 1 or finding.end_line < finding.start_line:
        return False
    limit = 0
    for file_context in context.files:
        if file_context.file_diff.path == path:
            limit = _line_limit(file_context)
            break
    return limit > 0 and finding.end_line <= limit


def attribute_findings(
    findings: Sequence[Any],
    gate: RuleGateResult,
    context: CodeContext | None = None,
) -> AttributionResult:
    """Server-side CUSTOM attribution of raw, untrusted model findings.

    source, rule_version and severity are always derived from the validated
    frozen snapshot. The model never supplies them: a forged CUSTOM source
    on an unknown key is downgraded to AI, and a forged version is replaced.
    Findings on reserved (excluded) keys are discarded, never relabelled AI.
    """
    included = {item.rule_key: item for item in gate.executable_items}
    reserved = {item.rule_key for item in gate.excluded}
    all_keys = set(included) | reserved

    decisions: list[FindingDecision] = []
    counts: dict[tuple[str, int], int] = {}
    seen: set[tuple[str, int, int, str]] = set()

    for value in findings:
        finding = _coerce(value)
        rule_id = finding.rule_id
        if not _guard_ok(finding, context):
            decisions.append(
                FindingDecision(rule_id, False, "finding_guard_rejected", None)
            )
            continue
        identity = (
            finding.file_path,
            finding.start_line,
            finding.end_line,
            rule_id,
        )
        if identity in seen:
            decisions.append(
                FindingDecision(rule_id, False, "duplicate_finding", None)
            )
            continue

        if rule_id in included:
            item = included[rule_id]
            attributed = finding.model_copy(
                update={
                    "rule_source": RuleSource.CUSTOM,
                    "rule_version": item.rule_version,
                    "severity": item.severity,
                }
            )
            seen.add(identity)
            counts[(item.rule_key, item.rule_version)] = (
                counts.get((item.rule_key, item.rule_version), 0) + 1
            )
            decisions.append(
                FindingDecision(rule_id, True, "CUSTOM", attributed)
            )
            continue

        if rule_id in all_keys:
            decisions.append(
                FindingDecision(rule_id, False, "snapshot_key_reserved", None)
            )
            continue

        # Unknown key: keep a historical AI finding as-is, but never let a
        # model-declared CUSTOM source or version survive attribution.
        attributed = finding
        if finding.rule_source is RuleSource.CUSTOM or finding.rule_version is not None:
            attributed = finding.model_copy(
                update={"rule_source": RuleSource.AI, "rule_version": None}
            )
        seen.add(identity)
        decisions.append(
            FindingDecision(
                rule_id,
                True,
                attributed.rule_source.value
                if attributed.rule_source is not None
                else "AI",
                attributed,
            )
        )

    return AttributionResult(
        decisions=tuple(decisions), custom_counts=counts
    )


__all__ = [
    "AttributionResult",
    "FindingDecision",
    "attribute_findings",
    "validate_finding_sources",
]
