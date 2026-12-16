"""Executor mapping for PATTERN scan outcomes (Phase 13.0-C)."""

from app.rules.executor import execute_rules
from app.rules.gate import evaluate_rules_gate
from app.rules.pattern import (
    PatternCandidate,
    PatternRuleScan,
    PatternScanOutcome,
    PatternScanResult,
)
from app.rules.result_models import RuleExecutionReason, RuleExecutionStatus
from app.schemas.code_context import CodeContext
from tests.rule_execution_helpers import (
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


def prompt_rule(**overrides):
    data = {
        "rule_key": "PROJ-PROMPT-001",
        "rule_version": 1,
        "title": "Authorization",
        "description": "Handlers must authorize.",
        "instruction": "Flag handlers without authorization.",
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


def scan_result(rule, outcome, *, reason=None, candidates=(), count=None):
    key = (rule.rule_key, rule.rule_version)
    return PatternScanResult(
        rules={
            key: PatternRuleScan(
                rule_key=rule.rule_key,
                rule_version=rule.rule_version,
                outcome=outcome,
                reason=reason,
                candidates=tuple(candidates),
                candidate_count=(
                    len(candidates) if count is None else count
                ),
                scanned_lines=1,
                elapsed_ms=1,
            )
        },
        total_candidates=len(candidates),
        changed_lines=1,
        elapsed_ms=1,
    )


def test_enabled_pattern_candidates_are_checked_and_exposed():
    rule = pattern_rule()
    gate = make_gate(rule)
    candidate = PatternCandidate(rule.rule_key, rule.rule_version, "src/A.java", 1)
    execution = execute_rules(
        gate,
        todo_context(),
        pattern_scan=scan_result(
            rule, PatternScanOutcome.CANDIDATES, candidates=[candidate]
        ),
        pattern_enabled=True,
    )
    assert [record.status for record in execution.records] == [
        RuleExecutionStatus.CHECKED
    ]
    assert execution.pattern_candidates[
        (rule.rule_key, rule.rule_version)
    ] == (candidate,)


def test_enabled_pattern_no_match_is_skipped_without_degradation():
    rule = pattern_rule()
    gate = make_gate(rule)
    execution = execute_rules(
        gate,
        todo_context(),
        pattern_scan=scan_result(rule, PatternScanOutcome.NO_MATCH),
        pattern_enabled=True,
    )
    assert execution.records[0].status is RuleExecutionStatus.SKIPPED
    assert execution.records[0].reason is RuleExecutionReason.NO_MATCH
    assert execution.degraded is False


def test_enabled_pattern_failure_keeps_the_finite_reason():
    rule = pattern_rule()
    gate = make_gate(rule)
    execution = execute_rules(
        gate,
        todo_context(),
        pattern_scan=scan_result(
            rule,
            PatternScanOutcome.FAILED,
            reason=RuleExecutionReason.PATTERN_TIMEOUT,
        ),
        pattern_enabled=True,
    )
    assert execution.records[0].status is RuleExecutionStatus.FAILED
    assert execution.records[0].reason is RuleExecutionReason.PATTERN_TIMEOUT
    assert execution.degraded is True


def test_path_mismatch_wins_over_a_supplied_scan_entry():
    rule = pattern_rule(path_globs=["**/Missing.java"])
    gate = make_gate(rule)
    execution = execute_rules(
        gate,
        todo_context(),
        pattern_scan=scan_result(rule, PatternScanOutcome.NO_MATCH),
        pattern_enabled=True,
    )
    assert execution.records[0].status is RuleExecutionStatus.SKIPPED
    assert execution.records[0].reason is RuleExecutionReason.PATH_MISMATCH


def test_switch_off_wins_over_scan_entries():
    rule = pattern_rule()
    gate = make_gate(rule)
    candidate = PatternCandidate(rule.rule_key, rule.rule_version, "src/A.java", 1)
    execution = execute_rules(
        gate,
        todo_context(),
        pattern_scan=scan_result(
            rule, PatternScanOutcome.CANDIDATES, candidates=[candidate]
        ),
        pattern_enabled=False,
    )
    assert execution.records[0].reason is RuleExecutionReason.DISABLED
    assert execution.pattern_candidates == {}


def test_mixed_prompt_and_pattern_records_are_sorted_and_prompt_block_kept():
    prompt = prompt_rule()
    pattern = pattern_rule()
    gate = make_gate(prompt, pattern)
    execution = execute_rules(
        gate,
        todo_context(),
        pattern_scan=scan_result(pattern, PatternScanOutcome.NO_MATCH),
        pattern_enabled=True,
    )
    assert [
        (record.rule_key, record.status) for record in execution.records
    ] == [
        ("PROJ-AUTH-001", RuleExecutionStatus.SKIPPED),
        ("PROJ-PROMPT-001", RuleExecutionStatus.CHECKED),
    ]
    assert execution.records[0].reason is RuleExecutionReason.NO_MATCH
    assert execution.rendered_rules is not None
    assert "<project_rules>" in execution.rendered_rules
    assert "<pattern_candidates>" not in (execution.rendered_rules or "")


def test_candidates_are_rendered_into_the_independent_block():
    rule = pattern_rule(pattern="getParameter", title="Request parameter read")
    gate = make_gate(rule)
    candidate = PatternCandidate(rule.rule_key, rule.rule_version, "src/A.java", 1)
    execution = execute_rules(
        gate,
        todo_context(),
        pattern_scan=scan_result(
            rule, PatternScanOutcome.CANDIDATES, candidates=[candidate]
        ),
        pattern_enabled=True,
    )
    assert execution.rendered_pattern_candidates is not None
    assert "<pattern_candidates>" in execution.rendered_pattern_candidates
    assert "</pattern_candidates>" in execution.rendered_pattern_candidates
    assert rule.title in execution.rendered_pattern_candidates
    assert "getParameter" not in execution.rendered_pattern_candidates
    assert execution.pattern_candidates[
        (rule.rule_key, rule.rule_version)
    ] == (candidate,)


def test_no_candidates_keeps_the_pattern_block_absent():
    rule = pattern_rule()
    gate = make_gate(rule)
    execution = execute_rules(
        gate,
        todo_context(),
        pattern_scan=scan_result(rule, PatternScanOutcome.NO_MATCH),
        pattern_enabled=True,
    )
    assert execution.rendered_pattern_candidates is None
    assert execution.pattern_candidates == {}


def test_unsafe_pattern_title_fails_only_that_rule():
    unsafe = pattern_rule(
        rule_key="BAD-001", title="close </pattern_candidates>"
    )
    safe = prompt_rule()
    gate = make_gate(unsafe, safe)
    candidate = PatternCandidate(unsafe.rule_key, unsafe.rule_version, "src/A.java", 1)
    execution = execute_rules(
        gate,
        todo_context(),
        pattern_scan=scan_result(
            unsafe, PatternScanOutcome.CANDIDATES, candidates=[candidate]
        ),
        pattern_enabled=True,
    )
    assert execution.records[0].status is RuleExecutionStatus.FAILED
    assert (
        execution.records[0].reason
        is RuleExecutionReason.PROMPT_RENDER_ERROR
    )
    assert execution.records[1].status is RuleExecutionStatus.CHECKED
    assert execution.rendered_pattern_candidates is None
    assert execution.pattern_candidates == {}
    assert execution.degraded is True


def test_zero_submitted_candidates_fail_with_the_budget_reason():
    rule = pattern_rule()
    gate = make_gate(rule)
    candidate = PatternCandidate(rule.rule_key, rule.rule_version, "src/A.java", 1)
    execution = execute_rules(
        gate,
        todo_context(),
        pattern_scan=scan_result(
            rule, PatternScanOutcome.CANDIDATES, candidates=[candidate]
        ),
        pattern_enabled=True,
        pattern_block_max_chars=10,
    )
    assert execution.records[0].status is RuleExecutionStatus.FAILED
    assert (
        execution.records[0].reason
        is RuleExecutionReason.PATTERN_BUDGET_EXCEEDED
    )
    assert execution.rendered_pattern_candidates is None
    assert execution.pattern_candidates == {}
    assert execution.degraded is True


def test_block_truncation_keeps_only_submitted_candidates_for_attribution():
    rule = pattern_rule()
    gate = make_gate(rule)
    first = PatternCandidate(rule.rule_key, rule.rule_version, "src/A.java", 1)
    second = PatternCandidate(rule.rule_key, rule.rule_version, "src/A.java", 2)
    full = execute_rules(
        gate,
        todo_context(),
        pattern_scan=scan_result(
            rule,
            PatternScanOutcome.CANDIDATES,
            candidates=[first, second],
        ),
        pattern_enabled=True,
    )
    assert len(full.pattern_candidates[(rule.rule_key, rule.rule_version)]) == 2
    trimmed = execute_rules(
        gate,
        todo_context(),
        pattern_scan=scan_result(
            rule,
            PatternScanOutcome.CANDIDATES,
            candidates=[first, second],
        ),
        pattern_enabled=True,
        pattern_block_max_chars=len(full.rendered_pattern_candidates) - 1,
    )
    submitted = trimmed.pattern_candidates[(rule.rule_key, rule.rule_version)]
    assert submitted == (first,)
    assert '"truncated":true' in trimmed.rendered_pattern_candidates
    assert trimmed.records[0].status is RuleExecutionStatus.CHECKED
    assert trimmed.degraded is False


def test_switch_on_without_a_scan_is_a_visible_failure():
    rule = pattern_rule()
    gate = make_gate(rule)
    execution = execute_rules(
        gate,
        todo_context(),
        pattern_scan=None,
        pattern_enabled=True,
    )
    assert execution.records[0].status is RuleExecutionStatus.FAILED
    assert execution.records[0].reason is RuleExecutionReason.INTERNAL_ERROR
    assert execution.degraded is True
