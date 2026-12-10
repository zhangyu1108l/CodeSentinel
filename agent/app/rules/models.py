"""Read-only DTOs for the frozen custom-rule snapshot (Phase 12.4-A1).

The Java service returns ``PrContext.rules`` with snake_case fields because
``RulePayload`` is the cross-language execution contract (REV 3 §8.5).
Only the outer PrContext envelope (``rulesEnabled``) uses camelCase.

These models intentionally do not validate snapshot semantics such as the
canonical hash, applicability, or the PROMPT-only rule type.  Phase 12.4-A1
only ingests the payload; Phase 12.4-A2 adds the cross-language canonical
check.  Unknown fields are retained (``extra="allow"``) so a newer Java
producer cannot be silently stripped by this older consumer.
"""

from collections.abc import Sequence
from enum import Enum

from pydantic import BaseModel, ConfigDict, Field

from app.schemas.review import Category, Severity

RULE_KEY_PATTERN = r"^[A-Z][A-Z0-9_-]{2,63}$"

#: Valid language values for a frozen rule (REV 3.2 §10.2).
ALLOWED_RULE_LANGUAGES = frozenset({"JAVA", "PYTHON", "ANY"})


def validate_rule_languages(languages: Sequence[str]) -> bool:
    """DTO-level language validation, reused by the hardened gate.

    A non-empty, duplicate-free subset of ``ALLOWED_RULE_LANGUAGES`` is
    valid.  ``ANY`` is a standalone wildcard and must not be mixed with
    ``JAVA`` / ``PYTHON``; ``JAVA`` + ``PYTHON`` is a legal combination.
    """

    if not languages:
        return False
    if any(language not in ALLOWED_RULE_LANGUAGES for language in languages):
        return False
    if len(set(languages)) != len(languages):
        return False
    if "ANY" in languages and len(languages) > 1:
        return False
    return True


class RuleSnapshotStatus(str, Enum):
    """Snapshot state produced by the Java rule resolver."""

    READY = "READY"
    DEGRADED = "DEGRADED"
    UNAVAILABLE = "UNAVAILABLE"


class RuleDetectionType(str, Enum):
    """Detection type carried by a frozen rule item.

    ``PATTERN`` is modelled because it exists in the Java enum, but this
    phase never executes either type.
    """

    PROMPT = "PROMPT"
    PATTERN = "PATTERN"


class RuleExclusion(BaseModel):
    """One rule excluded during resolution (REV 3 §6.2 / §8.5).

    ``reason`` is kept as the Java reason code.  It is informational and
    must never be translated into an execution ``FAILED`` status.
    """

    model_config = ConfigDict(extra="allow", hide_input_in_errors=True)

    rule_key: str = Field(pattern=RULE_KEY_PATTERN)
    rule_version: int = Field(ge=1)
    source_rule_set_id: int
    reason: str


class RuleSpec(BaseModel):
    """One executable rule item frozen in the task snapshot."""

    model_config = ConfigDict(extra="allow", hide_input_in_errors=True)

    rule_key: str = Field(pattern=RULE_KEY_PATTERN)
    rule_version: int = Field(ge=1)
    category: Category
    severity: Severity
    languages: list[str] = Field(default_factory=list)
    path_globs: list[str] = Field(default_factory=list)
    detection_type: RuleDetectionType
    title: str
    description: str
    instruction: str | None = None
    pattern: str | None = None
    references: list[str] = Field(default_factory=list)


class RulePayload(BaseModel):
    """Frozen snapshot payload returned by Java and consumed read-only here.

    ``status`` is an enum so an unknown state fails closed at validation
    time.  ``reason`` is retained verbatim for ``UNAVAILABLE`` snapshots;
    the Java side uses a finite reason-code set, but this model does not
    invent or rename those codes.
    """

    model_config = ConfigDict(extra="allow", hide_input_in_errors=True)

    schema_version: int
    snapshot_id: int
    task_id: int
    repository: str
    hash: str
    status: RuleSnapshotStatus
    reason: str | None = None
    excluded_count: int = Field(default=0, ge=0)
    excluded: list[RuleExclusion] = Field(default_factory=list)
    items: list[RuleSpec] = Field(default_factory=list)
