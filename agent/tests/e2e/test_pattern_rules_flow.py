"""Phase 13.0-D Fake-LLM end-to-end PATTERN scenarios.

Only the Java PrContext source and the LLM are fake. The production
ReviewService, gate, executor, pattern scanner, renderer, prompt builder,
attribution and result builder all run for real.
"""

from __future__ import annotations

import asyncio

import pytest

from app.context.code_context_builder import CodeContextBuilder
from app.rules.pattern import (
    PatternScanLimits,
    PatternScanOutcome,
    PatternRuleScan,
    PatternScanResult,
)
from app.rules.result_models import (
    RuleExecutionReason,
    RuleExecutionStatus,
    RuleExecutionTaskStatus,
)
from app.schemas.review import (
    Category,
    ReviewFinding,
    ReviewTaskRequest,
    RuleSource,
    Severity,
)
from app.services import review_service as review_service_module
from app.services.review_service import ReviewService
from tests.e2e.conftest import (
    JAVA_PATCH,
    JAVA_SOURCE,
    make_pr_context,
    make_pr_file,
)
from tests.rule_execution_helpers import make_payload, make_rule

pytestmark = pytest.mark.e2e

PATH = "src/main/java/demo/A.java"
LINE = 5


def make_request() -> ReviewTaskRequest:
    return ReviewTaskRequest(
        task_id=1,
        repository="owner/repo",
        pr_number=42,
        commit_sha="abc123",
        files=[],
    )


def pattern_rule(**overrides):
    data = {
        "rule_key": "PROJ-PATTERN-001",
        "rule_version": 2,
        "detection_type": "PATTERN",
        "pattern": "getParameter",
        "title": "Request parameter read",
        "description": "Raw request data must be validated.",
        "instruction": "Flag unvalidated request parameter reads.",
        "category": Category.SECURITY,
        "severity": Severity.HIGH,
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
        "category": Category.QUALITY,
        "severity": Severity.MEDIUM,
    }
    data.update(overrides)
    return make_rule(**data)


def finding(rule_id="PROJ-PATTERN-001", **overrides):
    data = {
        "category": Category.BUG,
        "severity": Severity.LOW,
        "confidence": 0.9,
        "rule_id": rule_id,
        "title": "Model title",
        "file_path": PATH,
        "start_line": LINE,
        "end_line": LINE,
        "description": "description",
        "reason": "reason",
        "suggestion": "suggestion",
        "references": [],
    }
    data.update(overrides)
    return ReviewFinding.model_validate(data)


def run_review(
    fake_java,
    fake_llm,
    *,
    rules,
    findings=None,
    pattern_enabled=True,
    limits=None,
    block_max_chars=None,
    files=None,
):
    llm = fake_llm(findings)
    context = make_pr_context(
        rules=rules, rules_enabled=True, files=files
    )
    service = ReviewService(
        llm_service=llm,
        pr_context_client=fake_java(context),
        context_builder=CodeContextBuilder(),
        pattern_enabled=pattern_enabled,
        pattern_scan_limits=limits,
        pattern_block_max_chars=block_max_chars,
    )
    result = asyncio.run(service.review(make_request()))
    return result, llm


def user_message(llm):
    return llm.calls[0][1]["content"]


def pattern_block(message):
    start = message.index("<pattern_candidates>")
    end = message.index("</pattern_candidates>") + len(
        "</pattern_candidates>"
    )
    return message[start:end]


def record_by_key(execution, rule_key):
    return next(
        record
        for record in execution.records
        if record.rule_key == rule_key
    )


def test_switch_off_disables_pattern_without_a_candidate_block(
    fake_java, fake_llm
):
    rule = pattern_rule()
    result, llm = run_review(
        fake_java,
        fake_llm,
        rules=make_payload([rule]),
        pattern_enabled=False,
    )

    message = user_message(llm)
    assert "<pattern_candidates>" not in message
    assert result.status == "COMPLETED"
    record = record_by_key(result.rule_execution, rule.rule_key)
    assert record.status is RuleExecutionStatus.SKIPPED
    assert record.reason.value == "DISABLED"
    assert result.rule_execution.status is RuleExecutionTaskStatus.COMPLETE


def test_switch_on_no_match_is_complete_without_a_block(fake_java, fake_llm):
    rule = pattern_rule(pattern="NOT_PRESENT_ANYWHERE")
    result, llm = run_review(
        fake_java, fake_llm, rules=make_payload([rule])
    )

    message = user_message(llm)
    assert "<pattern_candidates>" not in message
    assert result.status == "COMPLETED"
    record = record_by_key(result.rule_execution, rule.rule_key)
    assert record.status is RuleExecutionStatus.SKIPPED
    assert record.reason.value == "NO_MATCH"
    assert result.rule_execution.status is RuleExecutionTaskStatus.COMPLETE


def test_confirmed_candidate_becomes_a_custom_finding(fake_java, fake_llm):
    rule = pattern_rule()
    result, llm = run_review(
        fake_java,
        fake_llm,
        rules=make_payload([rule]),
        findings=[
            finding(
                rule.rule_key,
                category=Category.BUG,
                severity=Severity.LOW,
                rule_source=RuleSource.CUSTOM,
                rule_version=99,
            )
        ],
    )

    message = user_message(llm)
    block = pattern_block(message)
    assert f'"file_path":"{PATH}"' in block
    assert f'"line":{LINE}' in block
    assert rule.pattern not in block
    assert rule.description not in block
    assert 'request.getParameter("name")' not in block

    assert result.status == "COMPLETED"
    item = result.findings[0]
    assert item.rule_source is RuleSource.CUSTOM
    assert item.rule_version == rule.rule_version
    assert item.severity is Severity.HIGH
    assert item.category is Category.SECURITY
    record = record_by_key(result.rule_execution, rule.rule_key)
    assert record.status is RuleExecutionStatus.CHECKED
    assert record.finding_count == 1
    assert result.rule_execution.status is RuleExecutionTaskStatus.COMPLETE


def test_candidate_without_llm_confirmation_is_still_checked(
    fake_java, fake_llm
):
    rule = pattern_rule()
    result, _ = run_review(
        fake_java, fake_llm, rules=make_payload([rule]), findings=[]
    )
    record = record_by_key(result.rule_execution, rule.rule_key)
    assert record.status is RuleExecutionStatus.CHECKED
    assert record.finding_count == 0
    assert result.findings == []
    assert result.status == "COMPLETED"


def test_finding_outside_the_candidate_line_is_rejected(
    fake_java, fake_llm
):
    rule = pattern_rule()
    result, _ = run_review(
        fake_java,
        fake_llm,
        rules=make_payload([rule]),
        findings=[finding(rule.rule_key, start_line=1, end_line=1)],
    )
    assert result.findings == []
    record = record_by_key(result.rule_execution, rule.rule_key)
    assert record.status is RuleExecutionStatus.CHECKED
    assert record.finding_count == 0
    assert result.status == "COMPLETED"


def test_unexecuted_prompt_rule_cannot_receive_a_custom_finding(
    fake_java, fake_llm
):
    matched = prompt_rule(rule_key="PROJ-MATCH-001")
    skipped = prompt_rule(
        rule_key="PROJ-SKIPPED-001", path_globs=["**/Missing.java"]
    )
    result, _ = run_review(
        fake_java,
        fake_llm,
        rules=make_payload([matched, skipped]),
        findings=[
            finding(skipped.rule_key),
            finding("AI-UNKNOWN-001", file_path=PATH, start_line=4, end_line=4),
        ],
    )

    assert [item.rule_id for item in result.findings] == ["AI-UNKNOWN-001"]
    assert (
        record_by_key(result.rule_execution, skipped.rule_key).status
        is RuleExecutionStatus.SKIPPED
    )
    assert (
        record_by_key(result.rule_execution, skipped.rule_key).finding_count
        == 0
    )
    assert (
        record_by_key(result.rule_execution, matched.rule_key).finding_count
        == 0
    )
    assert result.rule_execution.status is RuleExecutionTaskStatus.COMPLETE


def test_mixed_prompt_and_pattern_blocks_and_records(fake_java, fake_llm):
    pattern = pattern_rule()
    prompt = prompt_rule()
    result, llm = run_review(
        fake_java,
        fake_llm,
        rules=make_payload([pattern, prompt]),
        findings=[
            finding(pattern.rule_key),
            finding(
                prompt.rule_key,
                file_path=PATH,
                start_line=4,
                end_line=4,
                category=Category.BUG,
            ),
        ],
    )

    message = user_message(llm)
    assert message.index("<project_rules>") < message.index(
        "<pattern_candidates>"
    )
    assert message.count("<project_rules>") == 1
    assert message.count("<pattern_candidates>") == 1
    assert result.status == "COMPLETED"
    by_rule = {item.rule_id: item for item in result.findings}
    assert by_rule[pattern.rule_key].category is Category.SECURITY
    assert by_rule[prompt.rule_key].category is Category.BUG
    assert (
        record_by_key(result.rule_execution, pattern.rule_key).status
        is RuleExecutionStatus.CHECKED
    )
    assert (
        record_by_key(result.rule_execution, prompt.rule_key).status
        is RuleExecutionStatus.CHECKED
    )
    assert (
        result.rule_execution.status is RuleExecutionTaskStatus.COMPLETE
    )


def test_real_scan_budget_failure_is_partial_and_degraded(
    fake_java, fake_llm
):
    rule = pattern_rule()
    limits = PatternScanLimits(task_budget_seconds=0)
    result, llm = run_review(
        fake_java,
        fake_llm,
        rules=make_payload([rule]),
        limits=limits,
    )

    assert "<pattern_candidates>" not in user_message(llm)
    record = record_by_key(result.rule_execution, rule.rule_key)
    assert record.status is RuleExecutionStatus.FAILED
    assert record.reason.value == "PATTERN_BUDGET_EXCEEDED"
    assert (
        result.rule_execution.status is RuleExecutionTaskStatus.PARTIAL
    )
    assert result.status == "DEGRADED"
    assert result.report["rules"]["failed"] == 1


def test_candidate_truncation_is_disclosed_without_partial(
    fake_java, fake_llm
):
    rule = pattern_rule()
    source = (
        "package demo;\n"
        "\n"
        "class A {\n"
        "    void read() {\n"
        '        request.getParameter("a");\n'
        '        request.getParameter("b");\n'
        "    }\n"
        "}\n"
    )
    patch = (
        "@@ -1,6 +1,8 @@\n"
        " package demo;\n"
        " \n"
        " class A {\n"
        "     void read() {\n"
        '+        request.getParameter("a");\n'
        '+        request.getParameter("b");\n'
        "     }\n"
        " }\n"
    )
    files = [make_pr_file(content=source, patch=patch)]
    limits = PatternScanLimits(max_candidates_per_rule=1)
    result, llm = run_review(
        fake_java,
        fake_llm,
        rules=make_payload([rule]),
        limits=limits,
        files=files,
    )

    message = user_message(llm)
    assert '"candidate_count":2' in message
    assert '"truncated":true' in message
    record = record_by_key(result.rule_execution, rule.rule_key)
    assert record.status is RuleExecutionStatus.CHECKED
    assert (
        result.rule_execution.status is RuleExecutionTaskStatus.COMPLETE
    )
    assert result.status == "COMPLETED"


def test_all_candidates_dropped_by_block_budget_is_partial(
    fake_java, fake_llm
):
    rule = pattern_rule()
    result, llm = run_review(
        fake_java,
        fake_llm,
        rules=make_payload([rule]),
        block_max_chars=10,
    )

    assert "<pattern_candidates>" not in user_message(llm)
    record = record_by_key(result.rule_execution, rule.rule_key)
    assert record.status is RuleExecutionStatus.FAILED
    assert record.reason.value == "PATTERN_BUDGET_EXCEEDED"
    assert (
        result.rule_execution.status is RuleExecutionTaskStatus.PARTIAL
    )
    assert result.status == "DEGRADED"


def test_no_candidate_message_is_byte_identical_to_the_phase_12_prompt(
    fake_java, fake_llm
):
    pattern = pattern_rule(pattern="NOT_PRESENT_ANYWHERE")
    prompt = prompt_rule()
    payload = make_payload([pattern, prompt])

    _, off_llm = run_review(
        fake_java,
        fake_llm,
        rules=payload,
        pattern_enabled=False,
    )
    _, on_llm = run_review(
        fake_java,
        fake_llm,
        rules=payload,
        pattern_enabled=True,
    )
    assert user_message(off_llm) == user_message(on_llm)


def test_scan_exception_reaches_the_result_as_partial(
    fake_java, fake_llm, monkeypatch
):
    async def broken_scan(gate, context, limits):
        raise RuntimeError("scanner exploded")

    monkeypatch.setattr(
        review_service_module,
        "scan_pattern_candidates_async",
        broken_scan,
    )
    rule = pattern_rule()
    result, llm = run_review(
        fake_java, fake_llm, rules=make_payload([rule])
    )

    assert "<pattern_candidates>" not in user_message(llm)
    record = record_by_key(result.rule_execution, rule.rule_key)
    assert record.status is RuleExecutionStatus.FAILED
    assert record.reason.value == "INTERNAL_ERROR"
    assert (
        result.rule_execution.status is RuleExecutionTaskStatus.PARTIAL
    )
    assert result.status == "DEGRADED"


def test_scanner_failure_reason_is_preserved_through_the_service(
    fake_java, fake_llm, monkeypatch
):
    rule = pattern_rule()
    failed = PatternScanResult(
        rules={
            (rule.rule_key, rule.rule_version): PatternRuleScan(
                rule_key=rule.rule_key,
                rule_version=rule.rule_version,
                outcome=PatternScanOutcome.FAILED,
                reason=RuleExecutionReason.PATTERN_TIMEOUT,
                candidates=(),
                candidate_count=0,
                scanned_lines=0,
                elapsed_ms=1,
            )
        },
        total_candidates=0,
        changed_lines=0,
        elapsed_ms=1,
    )

    async def fake_scan(gate, context, limits):
        return failed

    monkeypatch.setattr(
        review_service_module,
        "scan_pattern_candidates_async",
        fake_scan,
    )
    result, _ = run_review(
        fake_java, fake_llm, rules=make_payload([rule])
    )
    record = record_by_key(result.rule_execution, rule.rule_key)
    assert record.status is RuleExecutionStatus.FAILED
    assert record.reason.value == "PATTERN_TIMEOUT"
    assert (
        result.rule_execution.status is RuleExecutionTaskStatus.PARTIAL
    )


def test_source_file_and_pattern_are_not_in_the_candidate_block(
    fake_java, fake_llm
):
    rule = pattern_rule(pattern="getParameter")
    _, llm = run_review(
        fake_java,
        fake_llm,
        rules=make_payload([rule]),
        findings=[finding(rule.rule_key)],
    )
    block = pattern_block(user_message(llm))
    assert JAVA_SOURCE not in block
    assert JAVA_PATCH not in block
    assert rule.pattern not in block
    assert 'request.getParameter("name")' not in block
