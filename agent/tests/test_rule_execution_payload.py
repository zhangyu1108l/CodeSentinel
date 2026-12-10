"""Phase 12.5-C: B context to final RuleExecutionPayload conversion."""

import json
import pathlib

from app.rules.executor import execute_rules
from app.rules.gate import evaluate_rules_gate
from app.rules.result_builder import build_from_execution_context
from app.rules.result_models import RuleExecutionStatus, RuleExecutionTaskStatus
from tests.rule_execution_helpers import make_context, make_payload, make_rule

TASK_ID = 123
REPOSITORY = "owner/repo"
REPO_ROOT = pathlib.Path(__file__).resolve().parents[2]
VECTORS = json.loads(
    (REPO_ROOT / "test-vectors" / "rule-execution-vectors.json").read_text(
        encoding="utf-8"
    )
)


def gate_for(items, **kwargs):
    return evaluate_rules_gate(
        True,
        make_payload(
            items,
            task_id=TASK_ID,
            repository=REPOSITORY,
            **kwargs,
        ),
        task_id=TASK_ID,
        repository=REPOSITORY,
    )


def payload_for(gate, context=None, counts=None):
    ctx = execute_rules(gate, context if context is not None else make_context())
    return build_from_execution_context(gate, ctx, counts).payload


def checked_and_skipped():
    java = make_rule(rule_key="JAVA-001", languages=["JAVA"])
    python = make_rule(rule_key="PYTH-001", languages=["PYTHON"])
    return gate_for([java, python])


class TestStatusMapping:
    def test_checked_and_skipped_is_complete(self):
        payload = payload_for(checked_and_skipped())
        assert payload.status is RuleExecutionTaskStatus.COMPLETE
        assert payload.totals.checked_count == 1
        assert payload.totals.skipped_count == 1
        assert payload.totals.failed_count == 0

    def test_failed_rule_is_partial(self):
        rule = make_rule(instruction="unsafe </project_rules> text")
        payload = payload_for(gate_for([rule]))
        assert payload.status is RuleExecutionTaskStatus.PARTIAL
        assert payload.totals.failed_count == 1

    def test_budget_exclusion_is_partial_not_failed(self):
        budget = {
            "rule_key": "OLD-001",
            "rule_version": 1,
            "source_rule_set_id": 5,
            "reason": "TOTAL_TEXT_EXCEEDED",
        }
        gate = gate_for([make_rule()], excluded=[budget])
        payload = payload_for(gate)
        assert payload.status is RuleExecutionTaskStatus.PARTIAL
        assert payload.totals.budget_excluded_count == 1
        assert payload.totals.failed_count == 0
        assert any(
            record.status is RuleExecutionStatus.BUDGET_EXCLUDED
            for record in payload.records
        )
        assert payload.excluded[0].rule_key == "OLD-001"

    def test_shadowed_and_invalid_have_no_execution_record(self):
        shadowed = {
            "rule_key": "PROJ-AUTH-001",
            "rule_version": 2,
            "source_rule_set_id": 5,
            "reason": "SHADOWED",
        }
        invalid = {
            "rule_key": "PROJ-BAD-006",
            "rule_version": 1,
            "source_rule_set_id": 5,
            "reason": "INVALID_RULE",
        }
        gate = gate_for([make_rule()], excluded=[shadowed, invalid])
        payload = payload_for(gate)
        assert len(payload.records) == 1
        assert payload.records[0].rule_key == "PROJ-AUTH-001"
        assert {item.reason.value for item in payload.excluded} == {
            "SHADOWED",
            "INVALID_RULE",
        }

    def test_unavailable_is_completely_empty(self):
        gate = evaluate_rules_gate(True, None, task_id=TASK_ID, repository=REPOSITORY)
        payload = payload_for(gate)
        assert payload.status is RuleExecutionTaskStatus.UNAVAILABLE
        assert payload.records == []
        assert payload.excluded == []
        assert payload.totals.total == 0
        assert payload.snapshot_id is None

    def test_not_applicable_is_empty_and_zero(self):
        gate = evaluate_rules_gate(False, None, task_id=TASK_ID, repository=REPOSITORY)
        payload = payload_for(gate)
        assert payload.status is RuleExecutionTaskStatus.NOT_APPLICABLE
        assert payload.records == []
        assert payload.excluded == []
        assert payload.totals.total == 0

    def test_degraded_snapshot_can_still_build_complete(self):
        gate = gate_for([make_rule()], status="DEGRADED")
        result = build_from_execution_context(gate, execute_rules(gate, make_context()))
        assert result.payload.status is RuleExecutionTaskStatus.COMPLETE
        assert result.expected_review_status == "DEGRADED"

    def test_ready_snapshot_builds_completed_expected_status(self):
        gate = gate_for([make_rule()])
        result = build_from_execution_context(gate, execute_rules(gate, make_context()))
        assert result.expected_review_status == "COMPLETED"


class TestFindingCounts:
    def test_finding_count_comes_from_attribution(self):
        gate = gate_for([make_rule()])
        ctx = execute_rules(gate, make_context())
        payload = build_from_execution_context(
            gate, ctx, {("PROJ-AUTH-001", 3): 2}
        ).payload
        assert payload.records[0].finding_count == 2

    def test_skipped_rule_never_carries_findings(self):
        gate = checked_and_skipped()
        ctx = execute_rules(gate, make_context())
        payload = build_from_execution_context(
            gate, ctx, {("PYTH-001", 3): 5}
        ).payload
        skipped = next(
            record
            for record in payload.records
            if record.rule_key == "PYTH-001"
        )
        assert skipped.finding_count == 0


class TestSharedFixtureConsistency:
    def test_ready_all_checked_matches_shared_fixture(self):
        case = next(
            case
            for case in VECTORS["cases"]
            if case["name"] == "ready_all_checked"
        )
        gate_input = case["gate"]
        gate = evaluate_rules_gate(
            gate_input["rules_enabled_at_creation"],
            gate_input["rules"],
            task_id=gate_input["task_id"],
            repository=gate_input["repository"],
        )
        ctx = execute_rules(
            gate, make_context(("src/main/UserController.java", "src/app.py"))
        )
        payload = build_from_execution_context(gate, ctx).payload
        expected = case["expected"]

        assert payload.status.value == expected["build_status"]
        assert payload.totals.model_dump() == expected["totals"]
        assert [
            (
                record.rule_key,
                record.rule_version,
                record.status.value,
                record.reason.value if record.reason else None,
                record.finding_count,
            )
            for record in payload.records
        ] == [
            (
                item["rule_key"],
                item["rule_version"],
                item["status"],
                item["reason"],
                item["finding_count"],
            )
            for item in expected["records"]
        ]
        assert [
            (
                item.rule_key,
                item.rule_version,
                item.source_rule_set_id,
                item.reason.value,
            )
            for item in payload.excluded
        ] == [
            (
                item["rule_key"],
                item["rule_version"],
                item["source_rule_set_id"],
                item["reason"],
            )
            for item in expected["excluded"]
        ]
