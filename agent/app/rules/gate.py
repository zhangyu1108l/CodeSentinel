"""Snapshot status gate for frozen custom rules (Phase 12.4-A1 + B1).

``gate_rules`` is the original read-only A1 gate and keeps its exact
behaviour so the A1 regression suite stays green.  ``evaluate_rules_gate``
is the REV 3.2 hardened gate used by the B2 result builder: it reuses the
A1 decision as a base, then validates schema, task binding, content limits,
excluded invariants and the A2 canonical hash.  There is a single gate
module and a single result type; the canonical hash is never reimplemented.
"""

from __future__ import annotations

from collections.abc import Mapping
from dataclasses import dataclass
from typing import Any

from pydantic import ValidationError

from app.rules.canonical import verify_payload_hash
from app.rules.models import (
    ALLOWED_RULE_LANGUAGES,
    RuleDetectionType,
    RuleExclusion,
    RulePayload,
    RuleSnapshotStatus,
    RuleSpec,
    validate_rule_languages,
)
from app.rules.result_models import RuleExclusionReason, RuleUnavailableReason

# Alias kept for callers/tests that referenced the old gate constant.
ALLOWED_LANGUAGES = ALLOWED_RULE_LANGUAGES
MAX_PATH_GLOBS = 10
MAX_TITLE_CHARS = 200
MAX_DESCRIPTION_CHARS = 2000
MAX_INSTRUCTION_CHARS = 500


@dataclass(frozen=True)
class RuleGateResult:
    """Outcome of applying the snapshot status gate."""

    enabled: bool
    status: RuleSnapshotStatus | None
    unavailable_reason: str | None
    executable_items: tuple[RuleSpec, ...] = ()
    excluded: tuple[RuleExclusion, ...] = ()
    # REV 3.2 additions; defaults keep every A1 construction/assertion valid.
    not_applicable: bool = False
    snapshot_id: int | None = None

    @property
    def has_executable_rules(self) -> bool:
        return bool(self.executable_items)

    @property
    def is_unavailable(self) -> bool:
        return self.status is RuleSnapshotStatus.UNAVAILABLE

    @property
    def is_not_applicable(self) -> bool:
        return self.not_applicable


def gate_rules(
    rules_enabled: bool, rules: RulePayload | None
) -> RuleGateResult:
    """A1 read-only gate (unchanged).

    Rules:

    * disabled or ``rules is None`` -> no executable items;
    * ``READY`` -> snapshot items;
    * ``DEGRADED`` -> snapshot items, with the exclusion list preserved;
    * ``UNAVAILABLE`` -> never any executable item; status and reason are
      preserved so callers can report the degraded input instead of
      silently treating it as an empty rule set;
    * any other state -> fail closed with no executable items.
    """

    if not rules_enabled:
        return RuleGateResult(
            enabled=False,
            status=None,
            unavailable_reason=None,
        )
    if rules is None:
        return RuleGateResult(
            enabled=True,
            status=None,
            unavailable_reason=None,
        )

    excluded = tuple(rules.excluded)
    if rules.status is RuleSnapshotStatus.UNAVAILABLE:
        return RuleGateResult(
            enabled=True,
            status=rules.status,
            unavailable_reason=rules.reason,
            excluded=excluded,
        )
    if rules.status in (
        RuleSnapshotStatus.READY,
        RuleSnapshotStatus.DEGRADED,
    ):
        return RuleGateResult(
            enabled=True,
            status=rules.status,
            unavailable_reason=None,
            executable_items=tuple(rules.items),
            excluded=excluded,
        )

    # Defensive fallback.  RulePayload normally rejects unknown statuses,
    # but a constructed/incompatible object must still fail closed.
    return RuleGateResult(
        enabled=True,
        status=rules.status,
        unavailable_reason=rules.reason,
        excluded=excluded,
    )


def _unavailable(
    reason: RuleUnavailableReason | str,
    *,
    enabled: bool = True,
) -> RuleGateResult:
    """Build the one legal UNAVAILABLE view: no items, no excluded echo."""

    value = reason.value if isinstance(reason, RuleUnavailableReason) else reason
    if value not in {item.value for item in RuleUnavailableReason}:
        value = RuleUnavailableReason.INVALID_SNAPSHOT.value
    return RuleGateResult(
        enabled=enabled,
        status=RuleSnapshotStatus.UNAVAILABLE,
        unavailable_reason=value,
    )


def _validate_excluded(payload: RulePayload) -> bool:
    """D1/§10.2 excluded invariants; ``False`` means invalid_snapshot."""

    if payload.excluded_count != len(payload.excluded):
        return False

    included_keys = {item.rule_key for item in payload.items}
    triples: set[tuple[str, int, str]] = set()
    for exclusion in payload.excluded:
        try:
            reason = RuleExclusionReason(exclusion.reason)
        except ValueError:
            return False
        triple = (exclusion.rule_key, exclusion.rule_version, reason.value)
        if triple in triples:
            return False
        triples.add(triple)

    for exclusion in payload.excluded:
        reason = RuleExclusionReason(exclusion.reason)
        if exclusion.rule_key in included_keys:
            # SHADOWED is the only exclusion allowed to overlap a winner,
            # and it never produces an execution record.
            if reason is not RuleExclusionReason.SHADOWED:
                return False
        elif reason is RuleExclusionReason.SHADOWED:
            # A shadowed definition without a winner must still have a
            # non-SHADOWED exclusion for the same key (REV 3.2 §10.2).
            if not any(
                other.rule_key == exclusion.rule_key
                and RuleExclusionReason(other.reason)
                is not RuleExclusionReason.SHADOWED
                for other in payload.excluded
            ):
                return False
    return True


def _validate_items(
    payload: RulePayload, *, compile_patterns: bool = True
) -> bool | str:
    """Return ``True``, or a reason string when the snapshot is unusable."""

    seen_keys: set[str] = set()
    for item in payload.items:
        if item.rule_key in seen_keys:
            # Two winners sharing one key breaks a resolver invariant.
            return RuleUnavailableReason.INVALID_SNAPSHOT.value
        seen_keys.add(item.rule_key)

        if not validate_rule_languages(item.languages):
            return RuleUnavailableReason.INVALID_SNAPSHOT.value

        if len(item.path_globs) > MAX_PATH_GLOBS:
            return RuleUnavailableReason.INVALID_SNAPSHOT.value
        if any(not glob.strip() for glob in item.path_globs):
            return RuleUnavailableReason.INVALID_SNAPSHOT.value

        if not item.title.strip() or len(item.title) > MAX_TITLE_CHARS:
            return RuleUnavailableReason.INVALID_SNAPSHOT.value
        if not item.description.strip() or len(item.description) > (
            MAX_DESCRIPTION_CHARS
        ):
            return RuleUnavailableReason.INVALID_SNAPSHOT.value

        if item.detection_type is RuleDetectionType.PROMPT:
            if item.pattern is not None:
                # A PROMPT rule never carries a pattern; the Java write path
                # stores null.  Keep the historical reason code for this
                # snapshot-shape violation.
                return RuleUnavailableReason.RULE_TYPE_UNSUPPORTED.value
        elif item.detection_type is RuleDetectionType.PATTERN:
            # The gate reuses the exact shared Java/Python dialect check but
            # does not execute the pattern.  A malformed item makes the whole
            # snapshot unusable; per-rule execution failures are reported by
            # the scanner instead.
            from app.rules.pattern import validate_pattern

            if not validate_pattern(
                item.pattern, compile_syntax=compile_patterns
            ).valid:
                return RuleUnavailableReason.INVALID_SNAPSHOT.value
        else:
            return RuleUnavailableReason.RULE_TYPE_UNSUPPORTED.value
        if item.instruction is None or not item.instruction.strip():
            return RuleUnavailableReason.INVALID_SNAPSHOT.value
        if len(item.instruction) > MAX_INSTRUCTION_CHARS:
            return RuleUnavailableReason.INVALID_SNAPSHOT.value
    return True


def evaluate_rules_gate(
    rules_enabled: bool,
    rules: RulePayload | Mapping[str, Any] | None,
    *,
    task_id: int | None = None,
    repository: str | None = None,
    compile_patterns: bool = True,
) -> RuleGateResult:
    """REV 3.2 hardened, fail-closed snapshot gate.

    * ``rules_enabled=False`` with ``rules=None`` -> ``NOT_APPLICABLE``;
    * ``rules_enabled=True`` with ``rules=None`` -> ``UNAVAILABLE`` +
      ``snapshot_missing``;
    * a non-null snapshot is always processed first, even when the flag is
      false, so an existing frozen snapshot is never silently hidden;
    * ``READY`` / ``DEGRADED`` require a valid schema, binding, content and
      canonical hash; every other outcome is ``UNAVAILABLE`` with empty
      ``items`` / ``excluded`` and a finite lower-case reason.

    ``compile_patterns=False`` (used by ``ReviewService`` while the Python
    PATTERN switch is off) keeps all structural PATTERN validation but never
    calls ``regex.compile``; with the switch off no PATTERN execution or
    candidate scanning happens anyway.
    """

    payload: RulePayload | None
    if rules is None:
        payload = None
    elif isinstance(rules, RulePayload):
        payload = rules
    else:
        try:
            payload = RulePayload.model_validate(rules)
        except (ValidationError, TypeError, ValueError):
            return _unavailable(RuleUnavailableReason.INVALID_SNAPSHOT)

    if payload is None:
        if not rules_enabled:
            return RuleGateResult(
                enabled=False,
                status=None,
                unavailable_reason=None,
                not_applicable=True,
            )
        return _unavailable(RuleUnavailableReason.SNAPSHOT_MISSING)

    # A snapshot is authoritative regardless of a later global switch.
    if payload.schema_version != 1:
        return _unavailable(RuleUnavailableReason.SCHEMA_UNSUPPORTED)

    if task_id is not None and payload.task_id != task_id:
        return _unavailable(RuleUnavailableReason.TASK_MISMATCH)
    if repository is not None and payload.repository != repository:
        return _unavailable(RuleUnavailableReason.REPOSITORY_MISMATCH)

    # The snapshot view UNAVAILABLE is computed by Java; preserve its
    # finite reason but never echo items or excluded from an untrusted view.
    if payload.status is RuleSnapshotStatus.UNAVAILABLE:
        try:
            reason = RuleUnavailableReason(payload.reason)
        except ValueError:
            reason = RuleUnavailableReason.INVALID_SNAPSHOT
        return _unavailable(reason)

    if payload.status not in (
        RuleSnapshotStatus.READY,
        RuleSnapshotStatus.DEGRADED,
    ):
        return _unavailable(RuleUnavailableReason.INVALID_SNAPSHOT)

    item_result = _validate_items(
        payload, compile_patterns=compile_patterns
    )
    if item_result is not True:
        return _unavailable(str(item_result))
    if not _validate_excluded(payload):
        return _unavailable(RuleUnavailableReason.INVALID_SNAPSHOT)

    if verify_payload_hash(payload) is not True:
        return _unavailable(RuleUnavailableReason.SNAPSHOT_HASH_MISMATCH)

    # Reuse the A1 gate for the final READY/DEGRADED decision.
    base = gate_rules(True, payload)
    return RuleGateResult(
        enabled=True,
        status=payload.status,
        unavailable_reason=None,
        executable_items=base.executable_items,
        excluded=base.excluded,
        snapshot_id=payload.snapshot_id,
    )


__all__ = [
    "ALLOWED_LANGUAGES",
    "MAX_DESCRIPTION_CHARS",
    "MAX_INSTRUCTION_CHARS",
    "MAX_PATH_GLOBS",
    "RuleGateResult",
    "evaluate_rules_gate",
    "gate_rules",
]
