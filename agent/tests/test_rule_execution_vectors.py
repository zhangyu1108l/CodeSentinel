"""Shared rule execution fixture tests (Phase 12.4-B2 / REV 3.2 §19.3.1).

These tests read the real shared JSON file; no case is duplicated as a
hard-coded Python fixture.  The same file is intended to be consumed by the
Java side in C4.
"""

import json
import pathlib

import pytest

from app.rules.attribution import validate_finding_sources
from app.rules.gate import evaluate_rules_gate
from app.rules.result_builder import RuleExecutionBuildError, build_rule_execution
from app.rules.result_models import RuleExecutionTaskStatus

REPO_ROOT = pathlib.Path(__file__).resolve().parents[2]
VECTORS_PATH = REPO_ROOT / "test-vectors" / "rule-execution-vectors.json"

DESIGN_PATTERN_14 = (
    "ready_pattern_valid",
    "unavailable_pattern_invalid",
    "pattern_checked_with_candidates",
    "pattern_no_match_skipped",
    "pattern_content_unavailable_skipped",
    "pattern_compile_error_partial",
    "pattern_timeout_partial",
    "pattern_budget_exceeded_partial",
    "pattern_skipped_with_prompt_checked",
    "pattern_failed_with_prompt_checked",
    "pattern_checked_zero_findings",
    "pattern_language_mismatch",
    "pattern_path_mismatch",
    "pattern_disabled",
)

DESIGN_25 = (
    "ready_all_checked",
    "ready_with_failed",
    "ready_with_budget_excluded",
    "ready_checked_and_skipped",
    "degraded_all_checked",
    "degraded_with_failed",
    "unavailable_hash_mismatch_parseable",
    "unavailable_invalid_payload",
    "unavailable_schema",
    "unavailable_pattern",
    "unavailable_task_mismatch",
    "unavailable_repository_mismatch",
    "creation_off_no_snapshot",
    "creation_on_snapshot_missing",
    "winner_shadowed_same_key",
    "duplicate_shadowed_same_triple",
    "excluded_reason_tampered",
    "excluded_reason_unknown",
    "excluded_order_shuffled",
    "ready_zero_rules",
    "ai_hits_included_key",
    "ai_hits_shadowed_with_winner",
    "ai_hits_invalid_or_budget_key",
    "null_source_hits_any_key",
    "ai_no_snapshot_key_hit",
)


@pytest.fixture(scope="module")
def vector_file():
    assert VECTORS_PATH.is_file(), f"shared fixture is missing: {VECTORS_PATH}"
    return json.loads(VECTORS_PATH.read_text(encoding="utf-8"))


def record_projection(item):
    return (
        item.rule_key,
        item.rule_version,
        item.status.value,
        item.reason.value if item.reason is not None else None,
        item.finding_count,
    )


def expected_projection(item):
    return (
        item["rule_key"],
        item["rule_version"],
        item["status"],
        item["reason"],
        item["finding_count"],
    )


def exclusion_projection(item):
    return (
        item.rule_key,
        item.rule_version,
        item.source_rule_set_id,
        item.reason.value,
    )


def expected_exclusion_projection(item):
    return (
        item["rule_key"],
        item["rule_version"],
        item["source_rule_set_id"],
        item["reason"],
    )


def totals_projection(item):
    return {
        "checked_count": item.checked_count,
        "skipped_count": item.skipped_count,
        "failed_count": item.failed_count,
        "budget_excluded_count": item.budget_excluded_count,
    }


class TestFixtureShape:
    def test_schema_and_case_count(self, vector_file):
        assert vector_file["schema_version"] == 1
        assert len(vector_file["cases"]) >= 25

    def test_every_design_case_is_present(self, vector_file):
        names = {case["name"] for case in vector_file["cases"]}
        missing = set(DESIGN_25) - names
        assert not missing, f"missing design cases: {sorted(missing)}"

    def test_every_shared_pattern_case_is_present(self, vector_file):
        names = {case["name"] for case in vector_file["cases"]}
        missing = set(DESIGN_PATTERN_14) - names
        assert not missing, f"missing PATTERN cases: {sorted(missing)}"

    def test_case_names_are_unique(self, vector_file):
        names = [case["name"] for case in vector_file["cases"]]
        assert len(names) == len(set(names))

    def test_expected_errors_use_a_finite_code_set(self, vector_file):
        allowed = {
            "invalid_snapshot",
            "rule_execution_required",
            "excluded_mismatch",
            "invalid_reason",
            "snapshot_key_reserved",
            "unavailable_cannot_complete",
            "missing_execution_records",
            "budget_exclusion_mismatch",
        }
        for case in vector_file["cases"]:
            error = case.get("expected_error")
            if error is not None:
                assert error in allowed, case["name"]


class TestSharedVectors:
    @pytest.mark.parametrize(
        "case",
        [
            case
            for case in json.loads(
                VECTORS_PATH.read_text(encoding="utf-8")
            )["cases"]
        ],
        ids=lambda case: case["name"],
    )
    def test_case(self, case):
        gate_input = case["gate"]
        gate = evaluate_rules_gate(
            gate_input["rules_enabled_at_creation"],
            gate_input["rules"],
            task_id=gate_input["task_id"],
            repository=gate_input["repository"],
        )
        expected = case["expected"]

        # Gate status and unavailable view.
        if expected["gate_status"] == "NOT_APPLICABLE":
            assert gate.is_not_applicable is True
            assert gate.status is None
        else:
            assert gate.status is not None
            assert gate.status.value == expected["gate_status"]
        assert gate.unavailable_reason == expected["gate_reason"]
        if gate.is_unavailable or gate.is_not_applicable:
            assert gate.executable_items == ()
            assert gate.excluded == ()

        execution = case["execution"]
        if "expected_error" in case:
            with pytest.raises(RuleExecutionBuildError) as error:
                build_rule_execution(
                    gate,
                    execution["records"],
                    execution["budget_exclusions"],
                )
            assert error.value.code == case["expected_error"]
            return

        result = build_rule_execution(
            gate,
            execution["records"],
            execution["budget_exclusions"],
            review_status=expected["review_status"],
        )
        payload = result.payload
        assert payload.schema_version == 1
        assert payload.status is RuleExecutionTaskStatus(
            expected["build_status"]
        )
        assert result.expected_review_status == expected["review_status"]
        assert totals_projection(payload.totals) == expected["totals"]
        assert [
            record_projection(item) for item in payload.records
        ] == [expected_projection(item) for item in expected["records"]]
        assert [
            exclusion_projection(item) for item in payload.excluded
        ] == [
            expected_exclusion_projection(item)
            for item in expected["excluded"]
        ]

        if case.get("findings"):
            attribution = validate_finding_sources(case["findings"], gate)
            actual = [
                ("ACCEPT" if decision.accepted else "REJECT")
                + ":"
                + decision.code
                for decision in attribution.decisions
            ]
            assert actual == expected["finding_decisions"], case["name"]
