from __future__ import annotations

from enum import Enum
from typing import Any

from pydantic import (
    BaseModel,
    ConfigDict,
    Field,
    model_serializer,
    model_validator,
)

from app.rules.result_models import RuleExecutionPayload


class Category(str, Enum):
    BUG = "BUG"
    SECURITY = "SECURITY"
    PERFORMANCE = "PERFORMANCE"
    QUALITY = "QUALITY"


class Severity(str, Enum):
    CRITICAL = "CRITICAL"
    HIGH = "HIGH"
    MEDIUM = "MEDIUM"
    LOW = "LOW"
    INFO = "INFO"


class ReviewTaskRequest(BaseModel):
    task_id: int
    repository: str
    pr_number: int
    commit_sha: str
    files: list[str] = Field(default_factory=list)


class RuleSource(str, Enum):
    """Where a finding's rule_id came from (REV 3.2 §17.3)."""

    AI = "AI"
    CUSTOM = "CUSTOM"
    STATIC = "STATIC"


class ReviewFinding(BaseModel):
    model_config = ConfigDict(extra="forbid", hide_input_in_errors=True)

    category: Category
    severity: Severity
    confidence: float = Field(ge=0.0, le=1.0)
    rule_id: str
    title: str
    file_path: str
    start_line: int
    end_line: int
    description: str
    reason: str
    suggestion: str
    references: list[str]
    # REV 3.2 §17: additive and optional.  Pre-Phase-12 findings keep
    # source=None and version=None; nothing back-fills historical data.
    rule_source: RuleSource | None = None
    rule_version: int | None = None

    @model_validator(mode="after")
    def _validate_rule_origin(self) -> ReviewFinding:
        if self.rule_source is RuleSource.CUSTOM:
            if self.rule_version is None or self.rule_version < 1:
                raise ValueError("CUSTOM findings require rule_version >= 1")
        elif self.rule_version is not None:
            raise ValueError(
                "only CUSTOM findings may carry a rule_version"
            )
        return self

    @model_serializer(mode="wrap")
    def _serialize_optional_attribution(self, handler):
        """Keep the historical wire shape when no rule was attributed.

        Pre-Phase-12 findings carry neither field; omitting null values
        leaves the Java submission payload byte-compatible without changing
        the worker client or the production review path.
        """

        data = handler(self)
        if self.rule_source is None:
            data.pop("rule_source", None)
        if self.rule_version is None:
            data.pop("rule_version", None)
        return data


class ReviewTaskResult(BaseModel):
    model_config = ConfigDict(extra="forbid", hide_input_in_errors=True)

    task_id: int
    status: str
    report: dict
    findings: list[ReviewFinding]
    # Additive: no-rule tasks keep None and the existing Java submission
    # whitelist does not send this field yet.
    rule_execution: RuleExecutionPayload | None = None
    # Phase 12.5-B only: trusted intermediate state for the next phase.
    # exclude=True keeps the API and worker wire format byte compatible.
    rule_execution_context: Any | None = Field(default=None, exclude=True)

    @model_serializer(mode="wrap")
    def _serialize_optional_rule_execution(self, handler):
        """Old result JSON shape is unchanged when no rule execution exists."""

        data = handler(self)
        if self.rule_execution is None:
            data.pop("rule_execution", None)
        return data
