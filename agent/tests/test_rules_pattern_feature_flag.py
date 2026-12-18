"""PATTERN switch, configuration and fail-safe defaults (Phase 13.0-C)."""

import pytest
from pydantic import ValidationError

from app.config.settings import Settings
from app.rules.executor import execute_rules
from app.rules.gate import evaluate_rules_gate
from app.rules.pattern import (
    DEFAULT_PATTERN_SCAN_LIMITS,
    PatternScanLimits,
    PatternScanOutcome,
    scan_pattern_candidates,
)
from app.rules.result_builder import build_from_execution_context
from app.rules.result_models import (
    RuleExecutionReason,
    RuleExecutionStatus,
    RuleExecutionTaskStatus,
)
from app.schemas.code_context import CodeContext
from tests.rule_execution_helpers import (
    make_context,
    make_file_context,
    make_payload,
    make_rule,
)


def pattern_rule(**overrides):
    data = {
        "detection_type": "PATTERN",
        "pattern": "TODO",
        "title": "Find TODO markers",
        "description": "Changed lines must not keep TODO markers.",
        "instruction": "Flag TODO markers in changed lines.",
    }
    data.update(overrides)
    return make_rule(**data)


def make_gate(*rules):
    return evaluate_rules_gate(
        True,
        make_payload(list(rules)),
        task_id=1,
        repository="owner/repo",
    )


def todo_context():
    return CodeContext(
        repository="owner/repo",
        pr_number=42,
        files=[
            make_file_context(
                "src/A.java",
                content="TODO\nclean\n",
                changed_ranges=[(1, 1)],
            )
        ],
    )


def test_pattern_switch_defaults_to_off():
    settings = Settings(JAVA_SERVICE_INTERNAL_TOKEN="synthetic-token")
    assert settings.RULES_PATTERN_ENABLED is False


def test_pattern_budgets_default_to_the_scanner_contract():
    settings = Settings(JAVA_SERVICE_INTERNAL_TOKEN="synthetic-token")
    assert settings.RULES_PATTERN_LINE_TIMEOUT_MS == 50
    assert settings.RULES_PATTERN_TASK_BUDGET_MS == 2000
    assert settings.RULES_PATTERN_MAX_CANDIDATES_PER_RULE == 20
    assert settings.RULES_PATTERN_MAX_CANDIDATES_PER_TASK == 50
    assert settings.RULES_PATTERN_MAX_CHANGED_LINES == 5000
    assert settings.RULES_PATTERN_MAX_CONCURRENCY == 2
    assert settings.RULES_PATTERN_BLOCK_MAX_CHARS == 8000
    assert DEFAULT_PATTERN_SCAN_LIMITS.line_timeout_seconds == 0.05
    assert DEFAULT_PATTERN_SCAN_LIMITS.task_budget_seconds == 2.0


def test_pattern_switch_and_concurrency_can_be_overridden(monkeypatch):
    monkeypatch.setenv("RULES_PATTERN_ENABLED", "true")
    monkeypatch.setenv("RULES_PATTERN_MAX_CONCURRENCY", "1")
    settings = Settings(
        _env_file=None, JAVA_SERVICE_INTERNAL_TOKEN="synthetic-token"
    )
    assert settings.RULES_PATTERN_ENABLED is True
    assert settings.RULES_PATTERN_MAX_CONCURRENCY == 1


@pytest.mark.parametrize("value", [0, 3, 9])
def test_pattern_concurrency_is_bounded(value):
    with pytest.raises(ValidationError, match="RULES_PATTERN_MAX_CONCURRENCY"):
        Settings(
            JAVA_SERVICE_INTERNAL_TOKEN="synthetic-token",
            RULES_PATTERN_MAX_CONCURRENCY=value,
        )


def test_switch_off_records_disabled_without_scanning():
    rule = pattern_rule()
    gate = make_gate(rule)
    execution = execute_rules(gate, make_context(), pattern_enabled=False)
    assert execution.records[0].status is RuleExecutionStatus.SKIPPED
    assert execution.records[0].reason is RuleExecutionReason.DISABLED
    assert execution.pattern_candidates == {}
    assert execution.checked_keys == frozenset()
    assert execution.degraded is False


def test_historical_pattern_snapshot_is_readable_even_when_switch_is_off():
    gate = make_gate(pattern_rule())
    assert gate.status is not None
    assert gate.status.value == "READY"
    execution = execute_rules(gate, make_context(), pattern_enabled=False)
    assert execution.records[0].reason is RuleExecutionReason.DISABLED


def test_gate_does_not_compile_patterns_when_disabled(monkeypatch):
    from app.rules import pattern as pattern_module

    def fail(_pattern):
        raise AssertionError("gate must not compile while the switch is off")

    monkeypatch.setattr(pattern_module.regex, "compile", fail)
    gate = evaluate_rules_gate(
        True,
        make_payload([pattern_rule()]),
        task_id=1,
        repository="owner/repo",
        compile_patterns=False,
    )
    assert gate.status is not None
    assert gate.status.value == "READY"
    execution = execute_rules(gate, make_context(), pattern_enabled=False)
    assert execution.records[0].status is RuleExecutionStatus.SKIPPED
    assert execution.records[0].reason is RuleExecutionReason.DISABLED


def test_switch_on_with_candidates_checks_and_submits_them():
    gate = make_gate(pattern_rule())
    context = todo_context()
    scan = scan_pattern_candidates(gate, context)
    assert next(iter(scan.rules.values())).outcome is (
        PatternScanOutcome.CANDIDATES
    )
    execution = execute_rules(
        gate,
        context,
        pattern_scan=scan,
        pattern_enabled=True,
    )
    assert execution.records[0].status is RuleExecutionStatus.CHECKED
    assert execution.records[0].reason is None
    assert execution.checked_keys == frozenset({("PROJ-AUTH-001", 3)})
    assert execution.pattern_candidates[
        ("PROJ-AUTH-001", 3)
    ][0].file_path == "src/A.java"
    built = build_from_execution_context(gate, execution)
    assert built.payload.status is RuleExecutionTaskStatus.COMPLETE
    assert built.expected_review_status == "COMPLETED"


def test_no_match_is_complete_and_submits_no_candidates():
    gate = make_gate(pattern_rule())
    context = CodeContext(
        repository="owner/repo",
        pr_number=42,
        files=[
            make_file_context(
                "src/A.java",
                content="clean\n",
                changed_ranges=[(1, 1)],
            )
        ],
    )
    execution = execute_rules(
        gate,
        context,
        pattern_scan=scan_pattern_candidates(gate, context),
        pattern_enabled=True,
    )
    assert execution.records[0].status is RuleExecutionStatus.SKIPPED
    assert execution.records[0].reason is RuleExecutionReason.NO_MATCH
    assert execution.pattern_candidates == {}
    assert execution.degraded is False
    built = build_from_execution_context(gate, execution)
    assert built.payload.status is RuleExecutionTaskStatus.COMPLETE


def test_content_unavailable_is_complete_not_partial():
    gate = make_gate(pattern_rule())
    context = make_context()
    execution = execute_rules(
        gate,
        context,
        pattern_scan=scan_pattern_candidates(gate, context),
        pattern_enabled=True,
    )
    assert execution.records[0].status is RuleExecutionStatus.SKIPPED
    assert execution.records[0].reason is RuleExecutionReason.CONTENT_UNAVAILABLE
    built = build_from_execution_context(gate, execution)
    assert built.payload.status is RuleExecutionTaskStatus.COMPLETE


def test_pattern_budget_failure_makes_the_task_partial():
    gate = make_gate(pattern_rule())
    context = todo_context()
    scan = scan_pattern_candidates(
        gate,
        context,
        PatternScanLimits(task_budget_seconds=0),
    )
    execution = execute_rules(
        gate,
        context,
        pattern_scan=scan,
        pattern_enabled=True,
    )
    assert execution.records[0].status is RuleExecutionStatus.FAILED
    assert (
        execution.records[0].reason
        is RuleExecutionReason.PATTERN_BUDGET_EXCEEDED
    )
    assert execution.degraded is True
    built = build_from_execution_context(gate, execution)
    assert built.payload.status is RuleExecutionTaskStatus.PARTIAL
    assert built.expected_review_status == "DEGRADED"


def test_missing_scan_with_switch_on_is_an_internal_failure():
    gate = make_gate(pattern_rule())
    execution = execute_rules(gate, make_context(), pattern_enabled=True)
    assert execution.records[0].status is RuleExecutionStatus.FAILED
    assert execution.records[0].reason is RuleExecutionReason.INTERNAL_ERROR
    assert execution.degraded is True
