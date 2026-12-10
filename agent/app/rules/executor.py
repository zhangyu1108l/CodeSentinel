"""Deterministic PROMPT-rule execution orchestration (Phase 12.5-B).

The executor consumes a gate result that has already been validated by
Phase 12.4 (schema, task/repository binding, languages, uniqueness,
limits and canonical hash). It produces a trusted *intermediate* context:

* one record per included winner (CHECKED / SKIPPED / FAILED);
* budget exclusions from the validated snapshot (no records yet);
* the exact, bounded text block that may be appended to the user message;
* a degraded flag derived from real outcomes.

It deliberately does NOT build a final RuleExecutionPayload and does NOT
create CUSTOM findings. Those belong to Phase 12.5-C. No rule is executed
as code: PROMPT execution means turning trusted rule text into a bounded
review task for the model.
"""

from __future__ import annotations

import logging
from collections.abc import Sequence
from dataclasses import dataclass

from app.rules.applicability import decide
from app.rules.gate import RuleGateResult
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


def execute_rules(
    gate: RuleGateResult,
    context: CodeContext | None,
) -> RuleExecutionContext:
    """Turn one validated gate result into a bounded, inspectable context."""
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

    for rule in sorted(gate.executable_items, key=lambda item: item.rule_key):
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

    return RuleExecutionContext(
        gate=gate,
        records=ordered,
        budget_exclusions=_budget_exclusions(gate),
        rendered_rules=rendered,
        degraded=degraded,
        failure_reason="rule_execution_failed" if failed else None,
    )


__all__ = ["RuleExecutionContext", "RuleRecordDraft", "execute_rules"]
