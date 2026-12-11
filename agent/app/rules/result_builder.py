"""Pure rule execution result builder (Phase 12.4-B2, REV 3.2).

The builder consumes an already validated snapshot gate result and *real*
execution records.  It never executes a rule, never calls an LLM and never
invents a ``CHECKED`` record: completeness is checked against the frozen
snapshot and any missing evidence is an error.  Budget exclusions are
supplied separately and become ``BUDGET_EXCLUDED`` records, never ``FAILED``.
"""

from __future__ import annotations

from collections.abc import Mapping, Sequence
from dataclasses import dataclass
from enum import Enum
from typing import Any

from pydantic import ValidationError

from app.rules.gate import RuleGateResult
from app.rules.models import RuleSnapshotStatus
from app.rules.result_models import (
    BUDGET_EXCLUSION_REASONS,
    RuleExecutionExclusion,
    RuleExecutionPayload,
    RuleExecutionRecord,
    RuleExecutionStatus,
    RuleExecutionTaskStatus,
    RuleExecutionTotals,
    RuleExclusionReason,
    RuleExecutionReason,
)

COMPLETED = "COMPLETED"
DEGRADED = "DEGRADED"
_VALID_REVIEW_STATUSES = frozenset({COMPLETED, DEGRADED})


class RuleExecutionBuildError(ValueError):
    """A result combination rejected by the REV 3.2 state contract."""

    def __init__(self, code: str, message: str) -> None:
        super().__init__(f"{code}: {message}")
        self.code = code
        self.message = message


@dataclass(frozen=True)
class RuleExecutionBuildResult:
    """The payload plus the review status implied by the snapshot."""

    payload: RuleExecutionPayload
    expected_review_status: str
    unavailable_reason: str | None = None


def _read(value: Any, name: str) -> Any:
    if isinstance(value, Mapping):
        try:
            return value[name]
        except KeyError as error:
            raise RuleExecutionBuildError(
                "invalid_execution_input", f"missing field {name}"
            ) from error
    try:
        return getattr(value, name)
    except AttributeError as error:
        raise RuleExecutionBuildError(
            "invalid_execution_input", f"missing field {name}"
        ) from error


def _coerce_record(value: Any) -> RuleExecutionRecord:
    if isinstance(value, RuleExecutionRecord):
        return value
    try:
        return RuleExecutionRecord.model_validate(value)
    except (ValidationError, TypeError, ValueError) as error:
        raise RuleExecutionBuildError(
            "invalid_execution_input", f"invalid execution record: {error}"
        ) from error


def _coerce_exclusion(value: Any) -> RuleExecutionExclusion:
    if isinstance(value, RuleExecutionExclusion):
        return value
    try:
        return RuleExecutionExclusion.model_validate(value)
    except (ValidationError, TypeError, ValueError) as error:
        raise RuleExecutionBuildError(
            "invalid_execution_input", f"invalid exclusion: {error}"
        ) from error


def _empty_totals() -> RuleExecutionTotals:
    return RuleExecutionTotals(
        checked_count=0,
        skipped_count=0,
        failed_count=0,
        budget_excluded_count=0,
    )


def _totals_from_records(
    records: Sequence[RuleExecutionRecord],
) -> RuleExecutionTotals:
    return RuleExecutionTotals(
        checked_count=sum(
            r.status is RuleExecutionStatus.CHECKED for r in records
        ),
        skipped_count=sum(
            r.status is RuleExecutionStatus.SKIPPED for r in records
        ),
        failed_count=sum(
            r.status is RuleExecutionStatus.FAILED for r in records
        ),
        budget_excluded_count=sum(
            r.status is RuleExecutionStatus.BUDGET_EXCLUDED for r in records
        ),
    )


def _check_review_status(expected: str, review_status: str | None) -> None:
    if review_status is None:
        return
    if review_status not in _VALID_REVIEW_STATUSES:
        raise RuleExecutionBuildError(
            "invalid_review_status", f"unknown review status {review_status!r}"
        )
    if review_status != expected:
        raise RuleExecutionBuildError(
            "review_status_mismatch",
            f"expected {expected}, got {review_status}",
        )


def _echo_exclusions(gate: RuleGateResult) -> list[RuleExecutionExclusion]:
    """Stable-sort the validated exclusions without changing their meaning."""

    echoed = [
        RuleExecutionExclusion(
            rule_key=item.rule_key,
            rule_version=item.rule_version,
            source_rule_set_id=item.source_rule_set_id,
            reason=RuleExclusionReason(item.reason),
        )
        for item in gate.excluded
    ]
    return sorted(
        echoed,
        key=lambda item: (item.rule_key, item.rule_version, item.reason.value),
    )


def build_rule_execution(
    gate: RuleGateResult,
    execution_records: Sequence[Any] = (),
    budget_exclusions: Sequence[Any] = (),
    *,
    review_status: str | None = None,
) -> RuleExecutionBuildResult:
    """Build one ``rule_execution`` result from explicit, real inputs.

    ``execution_records`` may only contain CHECKED / SKIPPED / FAILED records
    for included winners.  ``budget_exclusions`` carries the resolution-time
    budget exclusion triples; each becomes exactly one BUDGET_EXCLUDED
    record.  Passing an empty ``execution_records`` when the snapshot has
    included winners is an error, never an inferred success.
    """

    if gate.is_not_applicable:
        _check_review_status(COMPLETED, review_status)
        return RuleExecutionBuildResult(
            payload=RuleExecutionPayload(
                status=RuleExecutionTaskStatus.NOT_APPLICABLE,
                totals=_empty_totals(),
            ),
            expected_review_status=COMPLETED,
        )

    if gate.is_unavailable:
        _check_review_status(DEGRADED, review_status)
        return RuleExecutionBuildResult(
            payload=RuleExecutionPayload(
                status=RuleExecutionTaskStatus.UNAVAILABLE,
                totals=_empty_totals(),
            ),
            expected_review_status=DEGRADED,
            unavailable_reason=gate.unavailable_reason,
        )

    if gate.status not in (
        RuleSnapshotStatus.READY,
        RuleSnapshotStatus.DEGRADED,
    ):
        raise RuleExecutionBuildError(
            "invalid_gate_state",
            "gate must be READY, DEGRADED, UNAVAILABLE or NOT_APPLICABLE",
        )

    included = {
        (item.rule_key, item.rule_version): item
        for item in gate.executable_items
    }
    if len(included) != len(gate.executable_items):
        raise RuleExecutionBuildError(
            "invalid_snapshot", "duplicate included (rule_key, rule_version)"
        )

    # Budget exclusions are resolution facts, not execution failures.
    gate_excluded = {
        (
            item.rule_key,
            item.rule_version,
            item.reason.value if isinstance(item.reason, Enum) else str(item.reason),
        )
        for item in gate.excluded
    }
    gate_budget = {
        triple
        for triple in gate_excluded
        if RuleExclusionReason(triple[2]) in BUDGET_EXCLUSION_REASONS
    }
    supplied_budget: dict[tuple[str, int, str], None] = {}
    for value in budget_exclusions:
        reason_value = _read(value, "reason")
        raw = (
            _read(value, "rule_key"),
            _read(value, "rule_version"),
            reason_value.value if isinstance(reason_value, Enum) else str(reason_value),
        )
        try:
            reason = RuleExclusionReason(raw[2])
        except ValueError as error:
            raise RuleExecutionBuildError(
                "invalid_reason", f"unknown exclusion reason {raw[2]!r}"
            ) from error
        if reason not in BUDGET_EXCLUSION_REASONS:
            raise RuleExecutionBuildError(
                "invalid_budget_exclusion",
                "only budget reasons may produce BUDGET_EXCLUDED records",
            )
        if raw in supplied_budget:
            raise RuleExecutionBuildError(
                "duplicate_record", f"duplicate budget exclusion {raw}"
            )
        supplied_budget[raw] = None

    missing_budget = gate_budget - set(supplied_budget)
    unknown_budget = set(supplied_budget) - gate_budget
    if missing_budget or unknown_budget:
        raise RuleExecutionBuildError(
            "budget_exclusion_mismatch",
            "budget exclusions must match the validated snapshot exactly",
        )

    budget_records: list[RuleExecutionRecord] = []
    for rule_key, rule_version, reason in sorted(supplied_budget):
        if (rule_key, rule_version) in included:
            raise RuleExecutionBuildError(
                "budget_overlaps_winner",
                "a budget exclusion cannot share a winner rule_key/version",
            )
        budget_records.append(
            RuleExecutionRecord(
                rule_key=rule_key,
                rule_version=rule_version,
                status=RuleExecutionStatus.BUDGET_EXCLUDED,
                reason=RuleExecutionReason(reason),
                finding_count=0,
            )
        )

    records: list[RuleExecutionRecord] = []
    seen: set[tuple[str, int]] = set()
    for value in execution_records:
        record = _coerce_record(value)
        if record.status is RuleExecutionStatus.BUDGET_EXCLUDED:
            raise RuleExecutionBuildError(
                "fabricated_budget_exclusion",
                "BUDGET_EXCLUDED records must come from budget_exclusions",
            )
        identity = (record.rule_key, record.rule_version)
        if identity in seen:
            raise RuleExecutionBuildError(
                "duplicate_record", f"duplicate execution record {identity}"
            )
        if identity not in included:
            raise RuleExecutionBuildError(
                "unknown_record", f"no snapshot winner for {identity}"
            )
        seen.add(identity)
        records.append(record)

    missing = set(included) - seen
    if missing:
        raise RuleExecutionBuildError(
            "missing_execution_records",
            "every included winner needs exactly one real execution record",
        )

    all_records = sorted(
        [*records, *budget_records],
        key=lambda record: (record.rule_key, record.rule_version),
    )
    totals = _totals_from_records(all_records)
    has_failure = bool(totals.failed_count or totals.budget_excluded_count)
    status = (
        RuleExecutionTaskStatus.PARTIAL
        if has_failure
        else RuleExecutionTaskStatus.COMPLETE
    )
    expected_review = (
        DEGRADED
        if has_failure or gate.status is RuleSnapshotStatus.DEGRADED
        else COMPLETED
    )
    _check_review_status(expected_review, review_status)

    if gate.snapshot_id is None:
        raise RuleExecutionBuildError(
            "snapshot_id_required", f"{status.value} requires a snapshot_id"
        )

    try:
        payload = RuleExecutionPayload(
            snapshot_id=gate.snapshot_id,
            status=status,
            totals=totals,
            excluded=_echo_exclusions(gate),
            records=all_records,
        )
    except ValidationError as error:
        raise RuleExecutionBuildError(
            "invalid_execution_payload", str(error)
        ) from error

    return RuleExecutionBuildResult(
        payload=payload,
        expected_review_status=expected_review,
    )


def build_from_execution_context(gate, execution_context, custom_counts=None):
    """Convert a Phase 12.5-B trusted context into the final result payload.

    ``custom_counts`` is keyed by ``(rule_key, rule_version)`` and comes from
    server-side attribution. A rule that was not actually injected (SKIPPED
    or FAILED) cannot carry findings, so its count is forced to zero.
    """
    counts = custom_counts or {}
    records: list[RuleExecutionRecord] = []
    for record in execution_context.records:
        records.append(
            RuleExecutionRecord(
                rule_key=record.rule_key,
                rule_version=record.rule_version,
                status=record.status,
                reason=record.reason,
                finding_count=(
                    counts.get((record.rule_key, record.rule_version), 0)
                    if record.status is RuleExecutionStatus.CHECKED
                    else 0
                ),
            )
        )
    return build_rule_execution(
        gate,
        records,
        execution_context.budget_exclusions,
    )


__all__ = [
    "COMPLETED",
    "DEGRADED",
    "RuleExecutionBuildError",
    "RuleExecutionBuildResult",
    "build_from_execution_context",
    "build_rule_execution",
]
