"""Deterministic custom-rule execution orchestration (Phase 12.5-B / 13.0-C).

The executor consumes a gate result that has already been validated by
Phase 12.4 (schema, task/repository binding, languages, uniqueness,
limits and canonical hash). It produces a trusted *intermediate* context:

* one record per included winner (CHECKED / SKIPPED / FAILED);
* budget exclusions from the validated snapshot (no records yet);
* the exact, bounded PROMPT text block that may be appended to the user
  message;
* submitted PATTERN candidates and checked rule keys;
* a degraded flag derived from real outcomes.

It deliberately does NOT build a final RuleExecutionPayload and does NOT
create CUSTOM findings. Those belong to Phase 12.5-C / 13.0-D. No rule is
executed as code: PROMPT execution turns trusted rule text into a bounded
review task, while PATTERN execution only matches a validated pattern
against already-assembled changed head-side lines.
"""

from __future__ import annotations

import logging
from collections.abc import Mapping
from dataclasses import dataclass, field

from app.rules.applicability import decide
from app.rules.gate import RuleGateResult
from app.rules.models import RuleDetectionType, RuleSpec
from app.rules.pattern import PatternCandidate, PatternScanOutcome, PatternScanResult
from app.rules.pattern_renderer import (
    MAX_PATTERN_BLOCK_CHARS,
    PatternRenderableRule,
    render_pattern_candidates_block,
)
from app.rules.renderer import (
    RenderableRule,
    RulePromptBudgetError,
    RuleRenderError,
    UnsafeRuleTextError,
    render_rules_block,
    validate_renderable_rule,
)
from app.rules.result_models import (
    BUDGET_EXCLUSION_REASONS,
    RuleExecutionExclusion,
    RuleExecutionReason,
    RuleExecutionStatus,
    RuleExclusionReason,
)
from app.schemas.code_context import CodeContext

logger = logging.getLogger("codesentinel-ai.rule_executor")


@dataclass(frozen=True)
class RuleRecordDraft:
    """One real, traceable execution outcome for an included winner."""

    rule_key: str
    rule_version: int
    status: RuleExecutionStatus
    reason: RuleExecutionReason | None = None
    matched_paths: tuple[str, ...] = ()


@dataclass(frozen=True)
class RuleExecutionContext:
    """Trusted intermediate state passed to the prompt builder and result."""

    gate: RuleGateResult
    records: tuple[RuleRecordDraft, ...] = ()
    budget_exclusions: tuple[RuleExecutionExclusion, ...] = ()
    rendered_rules: str | None = None
    degraded: bool = False
    failure_reason: str | None = None
    # Phase 13.0-C: real submitted PATTERN candidates and the keys that were
    # actually checked.  Phase 13.0-D adds the rendered block; the mapping
    # only contains candidates that really reached the prompt.
    pattern_candidates: Mapping[
        tuple[str, int], tuple[PatternCandidate, ...]
    ] = field(default_factory=dict)
    rendered_pattern_candidates: str | None = None
    checked_keys: frozenset[tuple[str, int]] = frozenset()

    @property
    def checked_count(self) -> int:
        return sum(
            record.status is RuleExecutionStatus.CHECKED for record in self.records
        )

    @property
    def skipped_count(self) -> int:
        return sum(
            record.status is RuleExecutionStatus.SKIPPED for record in self.records
        )

    @property
    def failed_count(self) -> int:
        return sum(
            record.status is RuleExecutionStatus.FAILED for record in self.records
        )


def _budget_exclusions(gate: RuleGateResult) -> tuple[RuleExecutionExclusion, ...]:
    """Carry resolution-time budget facts forward without re-judging them."""
    result: list[RuleExecutionExclusion] = []
    for exclusion in gate.excluded:
        try:
            reason = RuleExclusionReason(exclusion.reason)
        except ValueError:
            # The hardened gate already rejects unknown reasons; this is
            # defence in depth and never turns a budget fact into FAILED.
            continue
        if reason not in BUDGET_EXCLUSION_REASONS:
            continue
        result.append(
            RuleExecutionExclusion(
                rule_key=exclusion.rule_key,
                rule_version=exclusion.rule_version,
                source_rule_set_id=exclusion.source_rule_set_id,
                reason=reason,
            )
        )
    return tuple(
        sorted(
            result,
            key=lambda item: (item.rule_key, item.rule_version, item.reason.value),
        )
    )


def _pattern_record(
    rule: RuleSpec,
    context: CodeContext | None,
    pattern_scan: PatternScanResult | None,
    pattern_enabled: bool,
) -> tuple[RuleRecordDraft, tuple[PatternCandidate, ...]]:
    """Map one PATTERN winner to a real record and its submitted candidates."""
    identity = (rule.rule_key, rule.rule_version)
    if not pattern_enabled:
        # The switch is checked before applicability so a disabled feature
        # never leaks rule details through PATH/LANGUAGE outcomes.
        return (
            RuleRecordDraft(
                rule.rule_key,
                rule.rule_version,
                RuleExecutionStatus.SKIPPED,
                RuleExecutionReason.DISABLED,
            ),
            (),
        )

    decision = decide(rule, context)
    if decision.failure:
        return (
            RuleRecordDraft(
                rule.rule_key,
                rule.rule_version,
                RuleExecutionStatus.FAILED,
                RuleExecutionReason.INTERNAL_ERROR,
            ),
            (),
        )
    if not decision.applies:
        return (
            RuleRecordDraft(
                rule.rule_key,
                rule.rule_version,
                RuleExecutionStatus.SKIPPED,
                decision.reason,
            ),
            (),
        )

    if pattern_scan is None:
        logger.error("PATTERN execution enabled without a scan for %s", identity)
        return (
            RuleRecordDraft(
                rule.rule_key,
                rule.rule_version,
                RuleExecutionStatus.FAILED,
                RuleExecutionReason.INTERNAL_ERROR,
            ),
            (),
        )
    scan = pattern_scan.rules.get(identity)
    if scan is None:
        logger.error("PATTERN scan is missing an applicable rule %s", identity)
        return (
            RuleRecordDraft(
                rule.rule_key,
                rule.rule_version,
                RuleExecutionStatus.FAILED,
                RuleExecutionReason.INTERNAL_ERROR,
            ),
            (),
        )

    if scan.outcome is PatternScanOutcome.CANDIDATES:
        return (
            RuleRecordDraft(
                rule.rule_key,
                rule.rule_version,
                RuleExecutionStatus.CHECKED,
            ),
            scan.candidates,
        )
    if scan.outcome is PatternScanOutcome.NO_MATCH:
        reason = RuleExecutionReason.NO_MATCH
    elif scan.outcome is PatternScanOutcome.CONTENT_UNAVAILABLE:
        reason = RuleExecutionReason.CONTENT_UNAVAILABLE
    elif scan.outcome is PatternScanOutcome.FAILED:
        reason = scan.reason or RuleExecutionReason.INTERNAL_ERROR
    else:  # pragma: no cover - enum is closed, defence in depth
        reason = RuleExecutionReason.INTERNAL_ERROR
    status = (
        RuleExecutionStatus.FAILED
        if reason
        in {
            RuleExecutionReason.PATTERN_COMPILE_ERROR,
            RuleExecutionReason.PATTERN_TIMEOUT,
            RuleExecutionReason.PATTERN_BUDGET_EXCEEDED,
            RuleExecutionReason.INTERNAL_ERROR,
        }
        else RuleExecutionStatus.SKIPPED
    )
    return (
        RuleRecordDraft(
            rule.rule_key,
            rule.rule_version,
            status,
            reason,
        ),
        (),
    )


def _replace_record(
    records: list[RuleRecordDraft],
    identity: tuple[str, int],
    status: RuleExecutionStatus,
    reason: RuleExecutionReason | None,
) -> None:
    """Replace the single real outcome for one rule, never duplicate it."""
    replacement = RuleRecordDraft(identity[0], identity[1], status, reason)
    for index, record in enumerate(records):
        if (record.rule_key, record.rule_version) == identity:
            records[index] = replacement
            return
    records.append(replacement)


def _render_pattern_candidates(
    gate: RuleGateResult,
    pattern_scan: PatternScanResult | None,
    submitted: dict[tuple[str, int], tuple[PatternCandidate, ...]],
    max_chars: int,
    records: list[RuleRecordDraft],
) -> tuple[str | None, dict[tuple[str, int], tuple[PatternCandidate, ...]]]:
    """Render submitted candidates and reconcile the PATTERN records.

    The renderer owns block safety and candidate soft truncation.  A rule
    that becomes unsafe or loses every candidate gets an explicit FAILED
    record; candidates that were not written to the prompt are removed from
    the mapping so attribution can only accept submitted evidence.
    """
    if not submitted:
        return None, {}

    rules = {
        (item.rule_key, item.rule_version): item
        for item in gate.executable_items
    }
    items: list[PatternRenderableRule] = []
    for identity, candidates in submitted.items():
        rule = rules.get(identity)
        if rule is None:  # pragma: no cover - submitted comes from the gate
            continue
        count = len(candidates)
        if pattern_scan is not None:
            scan = pattern_scan.rules.get(identity)
            if scan is not None:
                count = max(scan.candidate_count, count)
        items.append(
            PatternRenderableRule(
                rule=rule,
                candidates=candidates,
                candidate_count=count,
            )
        )

    try:
        rendered = render_pattern_candidates_block(items, max_chars=max_chars)
    except Exception as error:  # noqa: BLE001 - surfaced as a rule failure
        logger.warning(
            "PATTERN candidate rendering failed: %s", type(error).__name__
        )
        for identity in submitted:
            _replace_record(
                records,
                identity,
                RuleExecutionStatus.FAILED,
                RuleExecutionReason.INTERNAL_ERROR,
            )
        return None, {}

    for identity in rendered.unsafe:
        _replace_record(
            records,
            identity,
            RuleExecutionStatus.FAILED,
            RuleExecutionReason.PROMPT_RENDER_ERROR,
        )
    for identity in rendered.dropped:
        _replace_record(
            records,
            identity,
            RuleExecutionStatus.FAILED,
            RuleExecutionReason.PATTERN_BUDGET_EXCEEDED,
        )
    for identity in submitted:
        if (
            identity not in rendered.submitted
            and identity not in rendered.unsafe
            and identity not in rendered.dropped
        ):  # pragma: no cover - renderer contract defence
            logger.error(
                "PATTERN renderer lost rule %s v%d", identity[0], identity[1]
            )
            _replace_record(
                records,
                identity,
                RuleExecutionStatus.FAILED,
                RuleExecutionReason.INTERNAL_ERROR,
            )
    return rendered.block, dict(rendered.submitted)


def execute_rules(
    gate: RuleGateResult,
    context: CodeContext | None,
    *,
    pattern_scan: PatternScanResult | None = None,
    pattern_enabled: bool = False,
    pattern_block_max_chars: int = MAX_PATTERN_BLOCK_CHARS,
) -> RuleExecutionContext:
    """Turn one validated gate result into a bounded, inspectable context.

    ``pattern_enabled`` defaults to ``False`` on purpose: old call sites must
    never execute a PATTERN snapshot by accident.  The production path passes
    the configured switch explicitly together with a completed scan.
    """
    if gate.is_not_applicable:
        return RuleExecutionContext(gate=gate)

    if gate.is_unavailable:
        return RuleExecutionContext(
            gate=gate,
            degraded=True,
            failure_reason=gate.unavailable_reason,
        )

    records: list[RuleRecordDraft] = []
    applicable: list[RenderableRule] = []
    submitted_pattern_candidates: dict[
        tuple[str, int], tuple[PatternCandidate, ...]
    ] = {}

    for rule in sorted(
        gate.executable_items,
        key=lambda item: (item.rule_key, item.rule_version),
    ):
        if rule.detection_type is RuleDetectionType.PATTERN:
            try:
                record, candidates = _pattern_record(
                    rule, context, pattern_scan, pattern_enabled
                )
            except Exception as error:  # noqa: BLE001 - report, never swallow silently
                logger.warning(
                    "PATTERN rule %s failed: %s",
                    rule.rule_key,
                    type(error).__name__,
                )
                record = RuleRecordDraft(
                    rule.rule_key,
                    rule.rule_version,
                    RuleExecutionStatus.FAILED,
                    RuleExecutionReason.INTERNAL_ERROR,
                )
                candidates = ()
            records.append(record)
            if candidates:
                submitted_pattern_candidates[
                    (rule.rule_key, rule.rule_version)
                ] = candidates
            continue

        try:
            decision = decide(rule, context)
            if decision.failure:
                records.append(
                    RuleRecordDraft(
                        rule.rule_key,
                        rule.rule_version,
                        RuleExecutionStatus.FAILED,
                        RuleExecutionReason.PROMPT_RENDER_ERROR,
                    )
                )
                continue
            if not decision.applies:
                records.append(
                    RuleRecordDraft(
                        rule.rule_key,
                        rule.rule_version,
                        RuleExecutionStatus.SKIPPED,
                        decision.reason,
                    )
                )
                continue
            candidate = RenderableRule(rule, decision.matched_paths)
            validate_renderable_rule(candidate)
            applicable.append(candidate)
        except UnsafeRuleTextError as error:
            logger.warning(
                "Custom rule rejected for unsafe text: %s", type(error).__name__
            )
            records.append(
                RuleRecordDraft(
                    rule.rule_key,
                    rule.rule_version,
                    RuleExecutionStatus.FAILED,
                    RuleExecutionReason.PROMPT_RENDER_ERROR,
                )
            )
        except Exception as error:  # noqa: BLE001 - report, never swallow silently
            logger.warning(
                "Custom rule %s failed: %s", rule.rule_key, type(error).__name__
            )
            records.append(
                RuleRecordDraft(
                    rule.rule_key,
                    rule.rule_version,
                    RuleExecutionStatus.FAILED,
                    RuleExecutionReason.INTERNAL_ERROR,
                )
            )

    rendered: str | None = None
    if applicable:
        try:
            rendered = render_rules_block(applicable)
            # CHECKED means the trusted rule was actually submitted to the
            # model, not that the model confirmed compliance.
            for item in applicable:
                records.append(
                    RuleRecordDraft(
                        item.rule.rule_key,
                        item.rule.rule_version,
                        RuleExecutionStatus.CHECKED,
                    )
                )
        except (RulePromptBudgetError, RuleRenderError) as error:
            logger.warning("Custom rules could not be rendered: %s", type(error).__name__)
            rendered = None
            # No truncation: the whole applicable set failed as one unit.
            for item in applicable:
                records.append(
                    RuleRecordDraft(
                        item.rule.rule_key,
                        item.rule.rule_version,
                        RuleExecutionStatus.FAILED,
                        RuleExecutionReason.PROMPT_RENDER_ERROR,
                    )
                )

    # Phase 13.0-D: candidates only become CHECKED after they really reached
    # the prompt.  Unsafe rules and zero-submission rules are explicit
    # failures, never silent omissions.
    (
        rendered_pattern_candidates,
        submitted_pattern_candidates,
    ) = _render_pattern_candidates(
        gate,
        pattern_scan,
        submitted_pattern_candidates,
        pattern_block_max_chars,
        records,
    )

    expected = len(gate.executable_items)
    seen: set[tuple[str, int]] = set()
    for record in records:
        identity = (record.rule_key, record.rule_version)
        if identity in seen:
            logger.error("Rule execution produced a duplicate record for %s", identity)
        seen.add(identity)
    if seen != {
        (rule.rule_key, rule.rule_version) for rule in gate.executable_items
    }:
        # Every winner must have exactly one outcome. A mismatch is an
        # internal defect and is surfaced as an explicit degraded failure.
        logger.error("Rule execution coverage defect: expected=%d got=%d", expected, len(seen))
        for rule in gate.executable_items:
            identity = (rule.rule_key, rule.rule_version)
            if identity not in seen:
                records.append(
                    RuleRecordDraft(
                        rule.rule_key,
                        rule.rule_version,
                        RuleExecutionStatus.FAILED,
                        RuleExecutionReason.INTERNAL_ERROR,
                    )
                )

    ordered = tuple(
        sorted(records, key=lambda record: (record.rule_key, record.rule_version))
    )
    failed = any(record.status is RuleExecutionStatus.FAILED for record in ordered)
    degraded = failed or (
        gate.status is not None and gate.status.value == "DEGRADED"
    )
    checked_keys = frozenset(
        (record.rule_key, record.rule_version)
        for record in ordered
        if record.status is RuleExecutionStatus.CHECKED
    )

    return RuleExecutionContext(
        gate=gate,
        records=ordered,
        budget_exclusions=_budget_exclusions(gate),
        rendered_rules=rendered,
        degraded=degraded,
        failure_reason="rule_execution_failed" if failed else None,
        pattern_candidates=submitted_pattern_candidates,
        rendered_pattern_candidates=rendered_pattern_candidates,
        checked_keys=checked_keys,
    )


__all__ = ["RuleExecutionContext", "RuleRecordDraft", "execute_rules"]
