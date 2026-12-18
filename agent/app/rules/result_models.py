"""Python -> Java rule execution result models (Phase 12.4-B1, REV 3.2).

These DTOs are the *result* side of the cross-language contract.  They are
distinct from the snapshot ingestion models in :mod:`app.rules.models`:
snapshots are Java -> Python and stay forward compatible (``extra="allow"``),
while results are Python -> Java and must fail closed on unknown fields
(``extra="forbid"``).

The finite reason enums mirror REV 3.2 §16.4:

* record/exclusion reasons are upper-case persisted codes;
* snapshot unavailable reasons are lower-case transport codes;
* the two casing families are never mixed in one field.
"""

from __future__ import annotations

from enum import Enum
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, model_validator

RULE_KEY_PATTERN = r"^[A-Z][A-Z0-9_-]{2,63}$"


class RuleExecutionStatus(str, Enum):
    """Per-rule execution status (REV 3.2 §16.3)."""

    CHECKED = "CHECKED"
    SKIPPED = "SKIPPED"
    FAILED = "FAILED"
    BUDGET_EXCLUDED = "BUDGET_EXCLUDED"


class RuleExecutionTaskStatus(str, Enum):
    """Task-level execution status; only these four values exist."""

    COMPLETE = "COMPLETE"
    PARTIAL = "PARTIAL"
    UNAVAILABLE = "UNAVAILABLE"
    NOT_APPLICABLE = "NOT_APPLICABLE"


class RuleExclusionReason(str, Enum):
    """Finite set of resolution exclusion reasons (REV 3.2 §16.4)."""

    SHADOWED = "SHADOWED"
    INVALID_RULE = "INVALID_RULE"
    LIMIT_EXCEEDED = "LIMIT_EXCEEDED"
    RULE_COUNT_EXCEEDED = "RULE_COUNT_EXCEEDED"
    TOTAL_TEXT_EXCEEDED = "TOTAL_TEXT_EXCEEDED"


class RuleExecutionReason(str, Enum):
    """Finite set of per-record reasons (REV 3.2 §16.4)."""

    LANGUAGE_MISMATCH = "LANGUAGE_MISMATCH"
    PATH_MISMATCH = "PATH_MISMATCH"
    DISABLED = "DISABLED"
    LIMIT_EXCEEDED = "LIMIT_EXCEEDED"
    RULE_COUNT_EXCEEDED = "RULE_COUNT_EXCEEDED"
    TOTAL_TEXT_EXCEEDED = "TOTAL_TEXT_EXCEEDED"
    PROMPT_RENDER_ERROR = "PROMPT_RENDER_ERROR"
    INTERNAL_ERROR = "INTERNAL_ERROR"
    NO_MATCH = "NO_MATCH"
    CONTENT_UNAVAILABLE = "CONTENT_UNAVAILABLE"
    PATTERN_COMPILE_ERROR = "PATTERN_COMPILE_ERROR"
    PATTERN_TIMEOUT = "PATTERN_TIMEOUT"
    PATTERN_BUDGET_EXCEEDED = "PATTERN_BUDGET_EXCEEDED"


class RuleUnavailableReason(str, Enum):
    """Finite set of snapshot-unavailable transport reasons (§16.4)."""

    SNAPSHOT_MISSING = "snapshot_missing"
    SNAPSHOT_HASH_MISMATCH = "snapshot_hash_mismatch"
    INVALID_SNAPSHOT = "invalid_snapshot"
    SCHEMA_UNSUPPORTED = "schema_unsupported"
    TASK_MISMATCH = "task_mismatch"
    REPOSITORY_MISMATCH = "repository_mismatch"
    RULE_TYPE_UNSUPPORTED = "rule_type_unsupported"


SKIP_REASONS = frozenset(
    {
        RuleExecutionReason.LANGUAGE_MISMATCH,
        RuleExecutionReason.PATH_MISMATCH,
        RuleExecutionReason.DISABLED,
        RuleExecutionReason.NO_MATCH,
        RuleExecutionReason.CONTENT_UNAVAILABLE,
    }
)
BUDGET_REASONS = frozenset(
    {
        RuleExecutionReason.LIMIT_EXCEEDED,
        RuleExecutionReason.RULE_COUNT_EXCEEDED,
        RuleExecutionReason.TOTAL_TEXT_EXCEEDED,
    }
)
FAILED_REASONS = frozenset(
    {
        RuleExecutionReason.PROMPT_RENDER_ERROR,
        RuleExecutionReason.INTERNAL_ERROR,
        RuleExecutionReason.PATTERN_COMPILE_ERROR,
        RuleExecutionReason.PATTERN_TIMEOUT,
        RuleExecutionReason.PATTERN_BUDGET_EXCEEDED,
    }
)
BUDGET_EXCLUSION_REASONS = frozenset(
    {
        RuleExclusionReason.LIMIT_EXCEEDED,
        RuleExclusionReason.RULE_COUNT_EXCEEDED,
        RuleExclusionReason.TOTAL_TEXT_EXCEEDED,
    }
)


class _StrictResultModel(BaseModel):
    """Common result-side configuration: never silently drop a field."""

    model_config = ConfigDict(extra="forbid", hide_input_in_errors=True)


class RuleExecutionExclusion(_StrictResultModel):
    """One resolution exclusion echoed back to Java (REV 3.2 D3).

    All four fields are preserved from the validated snapshot; this model
    only adds strict typing.  ``source_rule_set_id`` is non-null but is not
    part of the cross-language equality key.
    """

    rule_key: str = Field(pattern=RULE_KEY_PATTERN)
    rule_version: int = Field(ge=1)
    source_rule_set_id: int
    reason: RuleExclusionReason


class RuleExecutionRecord(_StrictResultModel):
    """Execution outcome of one included winner or one budget exclusion."""

    rule_key: str = Field(pattern=RULE_KEY_PATTERN)
    rule_version: int = Field(ge=1)
    status: RuleExecutionStatus
    reason: RuleExecutionReason | None = None
    finding_count: int = Field(default=0, ge=0)
    duration_ms: int | None = Field(default=None, ge=0)

    @model_validator(mode="after")
    def _validate_reason_for_status(self) -> RuleExecutionRecord:
        if self.status is RuleExecutionStatus.CHECKED:
            if self.reason is not None:
                raise ValueError("CHECKED records cannot carry a reason")
        elif self.status is RuleExecutionStatus.SKIPPED:
            if self.reason not in SKIP_REASONS:
                raise ValueError("SKIPPED requires a skip reason")
        elif self.status is RuleExecutionStatus.BUDGET_EXCLUDED:
            if self.reason not in BUDGET_REASONS:
                raise ValueError(
                    "BUDGET_EXCLUDED requires a budget reason, never FAILED"
                )
        elif self.status is RuleExecutionStatus.FAILED:
            if self.reason not in FAILED_REASONS:
                raise ValueError("FAILED requires an execution failure reason")
        return self


class RuleExecutionTotals(_StrictResultModel):
    """Per-status counters; always derived from records, never hand-written."""

    checked_count: int = Field(ge=0)
    skipped_count: int = Field(ge=0)
    failed_count: int = Field(ge=0)
    budget_excluded_count: int = Field(ge=0)

    @property
    def total(self) -> int:
        return (
            self.checked_count
            + self.skipped_count
            + self.failed_count
            + self.budget_excluded_count
        )


class RuleExecutionPayload(_StrictResultModel):
    """Top-level ``rule_execution`` result object (REV 3.2 §10.7)."""

    schema_version: Literal[1] = 1
    snapshot_id: int | None = None
    status: RuleExecutionTaskStatus
    totals: RuleExecutionTotals
    excluded: list[RuleExecutionExclusion] = Field(default_factory=list)
    records: list[RuleExecutionRecord] = Field(default_factory=list)

    @model_validator(mode="after")
    def _validate_status_shape(self) -> RuleExecutionPayload:
        if self.status in (
            RuleExecutionTaskStatus.UNAVAILABLE,
            RuleExecutionTaskStatus.NOT_APPLICABLE,
        ):
            if self.records or self.excluded:
                raise ValueError(
                    f"{self.status.value} requires empty records and excluded"
                )
            if self.totals.total != 0:
                raise ValueError(f"{self.status.value} requires zero totals")
        else:
            if self.snapshot_id is None:
                raise ValueError(
                    f"{self.status.value} requires a non-null snapshot_id"
                )
            if self.totals.total != len(self.records):
                raise ValueError("totals must equal the record count")
            actual = {
                RuleExecutionStatus.CHECKED: self.totals.checked_count,
                RuleExecutionStatus.SKIPPED: self.totals.skipped_count,
                RuleExecutionStatus.FAILED: self.totals.failed_count,
                RuleExecutionStatus.BUDGET_EXCLUDED: (
                    self.totals.budget_excluded_count
                ),
            }
            counted = {
                status: sum(
                    1 for record in self.records if record.status is status
                )
                for status in RuleExecutionStatus
            }
            if counted != actual:
                raise ValueError("totals do not match record statuses")

        has_failure = any(
            record.status
            in (RuleExecutionStatus.FAILED, RuleExecutionStatus.BUDGET_EXCLUDED)
            for record in self.records
        )
        if self.status is RuleExecutionTaskStatus.COMPLETE and has_failure:
            raise ValueError("COMPLETE cannot contain FAILED/BUDGET_EXCLUDED")
        if self.status is RuleExecutionTaskStatus.PARTIAL and not has_failure:
            raise ValueError(
                "PARTIAL requires FAILED or BUDGET_EXCLUDED; SKIPPED alone "
                "never triggers PARTIAL"
            )

        triples = [
            (item.rule_key, item.rule_version, item.reason)
            for item in self.excluded
        ]
        if len(triples) != len(set(triples)):
            raise ValueError("duplicate (rule_key, rule_version, reason)")
        return self
