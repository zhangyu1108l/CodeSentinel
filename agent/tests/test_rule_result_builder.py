"""B2 result builder tests (Phase 12.4-B2, REV 3.2)."""

import pytest

from app.rules.result_builder import (
    COMPLETED,
    DEGRADED,
    RuleExecutionBuildError,
    build_rule_execution,
)
from app.rules.result_models import RuleExecutionStatus, RuleExecutionTaskStatus
from tests.test_rule_gate_hardening import BUDGET, ITEM, SHADOWED, gate, payload

SECOND = {
    "rule_key": "PROJ-LOG-002",
    "rule_version": 1,
    "category": "QUALITY",
    "severity": "LOW",
    "languages": ["PYTHON"],
    "path_globs": [],
    "detection_type": "PROMPT",
    "title": "Log rule",
    "description": "Explain logging.",
    "instruction": "Flag bad logging.",
    "pattern": None,
    "references": [],
}


def checked(item=ITEM, **overrides):
    return {
        "rule_key": item["rule_key"],
        "rule_version": item["rule_version"],
        "status": "CHECKED",
        "reason": None,
        "finding_count": 0,
        **overrides,
    }


def skipped(item=ITEM, **overrides):
    return {
        "rule_key": item["rule_key"],
        "rule_version": item["rule_version"],
        "status": "SKIPPED",
        "reason": "LANGUAGE_MISMATCH",
        "finding_count": 0,
        **overrides,
    }


def failed(item=ITEM, **overrides):
    return {
        "rule_key": item["rule_key"],
        "rule_version": item["rule_version"],
        "status": "FAILED",
        "reason": "INTERNAL_ERROR",
        "finding_count": 0,
        **overrides,
    }


def build(source, records=(), budgets=(), **kwargs):
    return build_rule_execution(source, records, budgets, **kwargs)


class TestStatusDerivation:
    def test_ready_all_checked_is_complete(self):
        result = build(gate(True, payload()), [checked()])
        assert result.payload.status is RuleExecutionTaskStatus.COMPLETE
        assert result.expected_review_status == COMPLETED
        assert result.payload.totals.checked_count == 1
        assert result.payload.totals.total == 1

    def test_checked_plus_skipped_is_complete(self):
        source = gate(True, payload(items=[ITEM, SECOND]))
        result = build(
            source,
            [checked(SECOND), skipped(ITEM)],
        )
        assert result.payload.status is RuleExecutionTaskStatus.COMPLETE
        assert result.expected_review_status == COMPLETED
        assert result.payload.totals.checked_count == 1
        assert result.payload.totals.skipped_count == 1

    def test_skipped_alone_never_triggers_partial(self):
        result = build(gate(True, payload()), [skipped()])
        assert result.payload.status is RuleExecutionTaskStatus.COMPLETE
        assert result.expected_review_status == COMPLETED
        assert result.payload.totals.skipped_count == 1

    @pytest.mark.parametrize("reason", ["NO_MATCH", "CONTENT_UNAVAILABLE"])
    def test_pattern_skip_reasons_never_trigger_partial(self, reason):
        result = build(
            gate(True, payload()), [skipped(reason=reason)]
        )
        assert result.payload.status is RuleExecutionTaskStatus.COMPLETE
        assert result.expected_review_status == COMPLETED
        assert result.payload.records[0].reason.value == reason

    @pytest.mark.parametrize(
        "reason",
        [
            "PATTERN_COMPILE_ERROR",
            "PATTERN_TIMEOUT",
            "PATTERN_BUDGET_EXCEEDED",
        ],
    )
    def test_pattern_failure_reasons_force_partial(self, reason):
        result = build(
            gate(True, payload()), [failed(reason=reason)]
        )
        assert result.payload.status is RuleExecutionTaskStatus.PARTIAL
        assert result.expected_review_status == DEGRADED
        assert result.payload.records[0].reason.value == reason

    def test_failed_forces_partial_and_degraded_review(self):
        result = build(gate(True, payload()), [failed()])
        assert result.payload.status is RuleExecutionTaskStatus.PARTIAL
        assert result.expected_review_status == DEGRADED
        assert result.payload.totals.failed_count == 1

    def test_budget_exclusion_forces_partial_not_failed(self):
        source = gate(True, payload(excluded=[BUDGET]))
        result = build(source, [checked()], [BUDGET])
        assert result.payload.status is RuleExecutionTaskStatus.PARTIAL
        assert result.expected_review_status == DEGRADED
        assert result.payload.totals.budget_excluded_count == 1
        assert result.payload.totals.failed_count == 0
        budget_record = next(
            record
            for record in result.payload.records
            if record.status is RuleExecutionStatus.BUDGET_EXCLUDED
        )
        assert budget_record.reason.value == "TOTAL_TEXT_EXCEEDED"
        assert budget_record.finding_count == 0

    def test_degraded_snapshot_all_success_is_complete_but_review_degraded(self):
        source = gate(True, payload(status="DEGRADED", excluded=[SHADOWED]))
        result = build(source, [checked()])
        assert result.payload.status is RuleExecutionTaskStatus.COMPLETE
        assert result.expected_review_status == DEGRADED

    def test_degraded_snapshot_with_failure_is_partial(self):
        source = gate(True, payload(status="DEGRADED"))
        result = build(source, [failed()])
        assert result.payload.status is RuleExecutionTaskStatus.PARTIAL
        assert result.expected_review_status == DEGRADED

    def test_zero_rule_snapshot_is_complete_with_empty_records(self):
        source = gate(True, payload(items=[]))
        result = build(source, [])
        assert result.payload.status is RuleExecutionTaskStatus.COMPLETE
        assert result.payload.records == []
        assert result.expected_review_status == COMPLETED

    def test_unavailable_has_zeros_and_empty_echo(self):
        source = gate(True, None)
        result = build(source)
        assert result.payload.status is RuleExecutionTaskStatus.UNAVAILABLE
        assert result.payload.records == []
        assert result.payload.excluded == []
        assert result.payload.totals.total == 0
        assert result.expected_review_status == DEGRADED
        assert result.unavailable_reason == "snapshot_missing"

    def test_not_applicable_has_zeros_and_empty_echo(self):
        source = gate(False, None)
        result = build(source)
        assert result.payload.status is RuleExecutionTaskStatus.NOT_APPLICABLE
        assert result.payload.records == []
        assert result.payload.excluded == []
        assert result.payload.totals.total == 0
        assert result.expected_review_status == COMPLETED


class TestExcludedEcho:
    def test_excluded_is_stably_sorted_and_semantics_preserved(self):
        first = {
            "rule_key": "Z-RULE",
            "rule_version": 2,
            "source_rule_set_id": 9,
            "reason": "TOTAL_TEXT_EXCEEDED",
        }
        second = {
            "rule_key": "A-RULE",
            "rule_version": 1,
            "source_rule_set_id": 3,
            "reason": "SHADOWED",
        }
        # A lone SHADOWED needs a non-SHADOWED sibling for the same key.
        shadow_winner = {**second, "reason": "INVALID_RULE"}
        source = gate(
            True, payload(items=[], excluded=[first, second, shadow_winner])
        )
        assert source.is_unavailable is False
        result = build(source, [], [first])
        keys = [
            (item.rule_key, item.reason.value) for item in result.payload.excluded
        ]
        assert keys == [
            ("A-RULE", "INVALID_RULE"),
            ("A-RULE", "SHADOWED"),
            ("Z-RULE", "TOTAL_TEXT_EXCEEDED"),
        ]

    def test_shadowed_and_invalid_rule_do_not_produce_records(self):
        invalid = {
            "rule_key": "PROJ-OTHER-001",
            "rule_version": 1,
            "source_rule_set_id": 9,
            "reason": "INVALID_RULE",
        }
        source = gate(
            True, payload(status="DEGRADED", excluded=[SHADOWED, invalid])
        )
        result = build(source, [checked()])
        assert len(result.payload.records) == 1
        assert result.payload.records[0].rule_key == ITEM["rule_key"]

    def test_excluded_source_rule_set_id_preserved(self):
        source = gate(True, payload(excluded=[SHADOWED]))
        result = build(source, [checked()])
        assert result.payload.excluded[0].source_rule_set_id == 9


class TestReviewStatusValidation:
    def test_matching_review_status_accepted(self):
        result = build(
            gate(True, payload()), [checked()], review_status=COMPLETED
        )
        assert result.expected_review_status == COMPLETED

    def test_mismatched_review_status_rejected(self):
        with pytest.raises(RuleExecutionBuildError) as error:
            build(
                gate(True, payload()), [checked()], review_status=DEGRADED
            )
        assert error.value.code == "review_status_mismatch"

    def test_unavailable_cannot_be_completed(self):
        with pytest.raises(RuleExecutionBuildError):
            build(gate(True, None), review_status=COMPLETED)

    def test_unknown_review_status_rejected(self):
        with pytest.raises(RuleExecutionBuildError) as error:
            build(gate(True, payload()), [checked()], review_status="MAYBE")
        assert error.value.code == "invalid_review_status"


class TestRejectedCombinations:
    def test_missing_execution_record_rejected(self):
        source = gate(True, payload(items=[ITEM, SECOND]))
        with pytest.raises(RuleExecutionBuildError) as error:
            build(source, [checked()])
        assert error.value.code == "missing_execution_records"

    def test_empty_records_with_rules_rejected(self):
        with pytest.raises(RuleExecutionBuildError) as error:
            build(gate(True, payload()), [])
        assert error.value.code == "missing_execution_records"

    def test_duplicate_record_rejected(self):
        with pytest.raises(RuleExecutionBuildError) as error:
            build(gate(True, payload()), [checked(), checked()])
        assert error.value.code == "duplicate_record"

    def test_unknown_record_key_rejected(self):
        with pytest.raises(RuleExecutionBuildError) as error:
            build(
                gate(True, payload()),
                [checked(**{"rule_key": "NOT-IN-SNAPSHOT"})],
            )
        assert error.value.code == "unknown_record"

    def test_fabricated_budget_record_rejected(self):
        record = {
            "rule_key": "PROJ-LONG-005",
            "rule_version": 1,
            "status": "BUDGET_EXCLUDED",
            "reason": "TOTAL_TEXT_EXCEEDED",
        }
        with pytest.raises(RuleExecutionBuildError) as error:
            build(gate(True, payload()), [record])
        assert error.value.code == "fabricated_budget_exclusion"

    def test_budget_record_without_snapshot_budget_rejected(self):
        with pytest.raises(RuleExecutionBuildError) as error:
            build(gate(True, payload()), [checked()], [BUDGET])
        assert error.value.code == "budget_exclusion_mismatch"

    def test_missing_budget_record_rejected(self):
        source = gate(True, payload(excluded=[BUDGET]))
        with pytest.raises(RuleExecutionBuildError) as error:
            build(source, [checked()])
        assert error.value.code == "budget_exclusion_mismatch"

    def test_budget_exclusion_overlapping_winner_rejected(self):
        overlapping = {
            "rule_key": ITEM["rule_key"],
            "rule_version": ITEM["rule_version"],
            "source_rule_set_id": 9,
            "reason": "LIMIT_EXCEEDED",
        }
        # The gate itself rejects a non-SHADOWED overlap, so this case is
        # caught before the builder is reached.
        source = gate(True, payload(excluded=[overlapping]))
        assert source.is_unavailable is True

    def test_shadowed_exclusion_cannot_be_used_as_budget_record(self):
        with pytest.raises(RuleExecutionBuildError) as error:
            build(gate(True, payload()), [checked()], [SHADOWED])
        assert error.value.code == "invalid_budget_exclusion"

    def test_invalid_gate_state_rejected(self):
        source = gate(True, payload())
        altered = source.__class__(
            enabled=True,
            status=None,
            unavailable_reason=None,
        )
        with pytest.raises(RuleExecutionBuildError) as error:
            build(altered)
        assert error.value.code == "invalid_gate_state"

    def test_invalid_record_input_rejected(self):
        with pytest.raises(RuleExecutionBuildError) as error:
            build(gate(True, payload()), [{"rule_key": "X"}])
        assert error.value.code == "invalid_execution_input"
