"""Phase 13.0-D: production ReviewService PATTERN wiring."""

from __future__ import annotations

import asyncio
from unittest.mock import AsyncMock, MagicMock

import pytest

from app.config.settings import settings
from app.context.code_context_builder import CodeContextBuilder
from app.llm.llm_service import LLMService
from app.rules.pattern import (
    PatternCandidate,
    PatternRuleScan,
    PatternScanLimits,
    PatternScanOutcome,
    PatternScanResult,
)
from app.rules.result_models import (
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
from tests.e2e.conftest import make_pr_context, make_pr_file
from tests.rule_execution_helpers import make_payload, make_rule

PATH = "src/main/java/demo/A.java"
LINE = 5


def pattern_rule(**overrides):
    data = {
        "rule_key": "PROJ-PATTERN-001",
        "rule_version": 2,
        "detection_type": "PATTERN",
        "pattern": "getParameter",
        "title": "Request parameter read",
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
        "instruction": "Flag handlers without authorization.",
    }
    data.update(overrides)
    return make_rule(**data)


def make_request():
    return ReviewTaskRequest(
        task_id=1,
        repository="owner/repo",
        pr_number=42,
        commit_sha="abc123",
        files=[],
    )


def make_service(
    *,
    rules=None,
    rules_enabled=True,
    findings=None,
    pattern_enabled=False,
    limits=None,
):
    llm = MagicMock(spec=LLMService)
    llm.generate_findings = AsyncMock(return_value=findings or [])
    client = MagicMock()
    client.fetch = AsyncMock(
        return_value=make_pr_context(
            rules=rules, rules_enabled=rules_enabled
        )
    )
    service = ReviewService(
        llm_service=llm,
        pr_context_client=client,
        context_builder=CodeContextBuilder(),
        pattern_enabled=pattern_enabled,
        pattern_scan_limits=limits,
    )
    return service, llm


def scan_result(rule, *lines):
    candidates = tuple(
        PatternCandidate(
            rule.rule_key, rule.rule_version, PATH, line
        )
        for line in lines
    )
    identity = (rule.rule_key, rule.rule_version)
    return PatternScanResult(
        rules={
            identity: PatternRuleScan(
                rule_key=rule.rule_key,
                rule_version=rule.rule_version,
                outcome=PatternScanOutcome.CANDIDATES,
                reason=None,
                candidates=candidates,
                candidate_count=len(candidates),
                scanned_lines=len(candidates),
                elapsed_ms=1,
            )
        },
        total_candidates=len(candidates),
        changed_lines=len(candidates),
        elapsed_ms=1,
    )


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


class TestSwitchOff:
    def test_switch_off_never_calls_the_scanner(self, monkeypatch):
        called = AsyncMock(side_effect=AssertionError("scanner must not run"))
        monkeypatch.setattr(
            review_service_module,
            "scan_pattern_candidates_async",
            called,
        )
        rule = pattern_rule()
        service, llm = make_service(
            rules=make_payload([rule]), pattern_enabled=False
        )
        result = asyncio.run(service.review(make_request()))

        called.assert_not_awaited()
        assert result.status == "COMPLETED"
        assert "<pattern_candidates>" not in llm.generate_findings.call_args[0][0][1]["content"]
        record = result.rule_execution.records[0]
        assert record.status is RuleExecutionStatus.SKIPPED
        assert record.reason.value == "DISABLED"

    def test_switch_off_never_compiles_a_regex(self, monkeypatch):
        from app.rules import pattern as pattern_module

        def fail(_pattern):
            raise AssertionError(
                "regex.compile must not run when the switch is off"
            )

        monkeypatch.setattr(pattern_module.regex, "compile", fail)
        rule = pattern_rule()
        service, _ = make_service(
            rules=make_payload([rule]), pattern_enabled=False
        )
        result = asyncio.run(service.review(make_request()))

        assert result.status == "COMPLETED"
        record = result.rule_execution.records[0]
        assert record.status is RuleExecutionStatus.SKIPPED
        assert record.reason.value == "DISABLED"

    def test_prompt_only_task_never_calls_the_scanner(self, monkeypatch):
        called = AsyncMock(side_effect=AssertionError("no pattern rules"))
        monkeypatch.setattr(
            review_service_module,
            "scan_pattern_candidates_async",
            called,
        )
        service, _ = make_service(
            rules=make_payload([prompt_rule()]), pattern_enabled=True
        )
        result = asyncio.run(service.review(make_request()))
        called.assert_not_awaited()
        assert result.status == "COMPLETED"

    def test_unavailable_snapshot_short_circuits_the_scanner(
        self, monkeypatch
    ):
        called = AsyncMock(side_effect=AssertionError("not ready"))
        monkeypatch.setattr(
            review_service_module,
            "scan_pattern_candidates_async",
            called,
        )
        payload = make_payload([pattern_rule()])
        payload["hash"] = "f" * 64
        service, _ = make_service(
            rules=payload, pattern_enabled=True
        )
        result = asyncio.run(service.review(make_request()))
        called.assert_not_awaited()
        assert result.status == "DEGRADED"


class TestSwitchOn:
    def test_scan_candidates_become_custom_findings(self, monkeypatch):
        rule = pattern_rule()
        calls = []

        async def fake_scan(gate, context, limits):
            calls.append((gate, context, limits))
            return scan_result(rule, LINE)

        monkeypatch.setattr(
            review_service_module,
            "scan_pattern_candidates_async",
            fake_scan,
        )
        limits = PatternScanLimits(
            line_timeout_seconds=0.01,
            task_budget_seconds=0.5,
            max_candidates_per_rule=5,
            max_candidates_per_task=10,
            max_changed_lines=100,
            max_concurrency=1,
        )
        service, llm = make_service(
            rules=make_payload([rule]),
            findings=[finding(rule.rule_key)],
            pattern_enabled=True,
            limits=limits,
        )
        result = asyncio.run(service.review(make_request()))

        assert len(calls) == 1
        assert calls[0][2] is limits
        user = llm.generate_findings.call_args[0][0][1]["content"]
        assert "<pattern_candidates>" in user
        assert f'"file_path":"{PATH}"' in user
        assert '"line":5' in user
        assert "<project_rules>" not in user

        assert result.status == "COMPLETED"
        assert result.findings[0].rule_source is RuleSource.CUSTOM
        assert result.findings[0].rule_version == rule.rule_version
        assert result.findings[0].severity is Severity.HIGH
        assert result.findings[0].category is Category.SECURITY
        record = result.rule_execution.records[0]
        assert record.status is RuleExecutionStatus.CHECKED
        assert record.finding_count == 1
        assert result.rule_execution.status is RuleExecutionTaskStatus.COMPLETE

    def test_scan_exception_is_visible_as_partial(self, monkeypatch):
        async def broken_scan(gate, context, limits):
            raise RuntimeError("scanner exploded")

        monkeypatch.setattr(
            review_service_module,
            "scan_pattern_candidates_async",
            broken_scan,
        )
        service, llm = make_service(
            rules=make_payload([pattern_rule()]),
            pattern_enabled=True,
        )
        result = asyncio.run(service.review(make_request()))

        user = llm.generate_findings.call_args[0][0][1]["content"]
        assert "<pattern_candidates>" not in user
        record = result.rule_execution.records[0]
        assert record.status is RuleExecutionStatus.FAILED
        assert record.reason.value == "INTERNAL_ERROR"
        assert result.rule_execution.status is RuleExecutionTaskStatus.PARTIAL
        assert result.status == "DEGRADED"
        assert result.report["rules"]["failed"] == 1

    def test_settings_are_converted_to_seconds_once_at_construction(
        self, monkeypatch
    ):
        monkeypatch.setattr(settings, "RULES_PATTERN_LINE_TIMEOUT_MS", 25)
        monkeypatch.setattr(settings, "RULES_PATTERN_TASK_BUDGET_MS", 1500)
        monkeypatch.setattr(settings, "RULES_PATTERN_MAX_CANDIDATES_PER_RULE", 7)
        monkeypatch.setattr(settings, "RULES_PATTERN_MAX_CANDIDATES_PER_TASK", 9)
        monkeypatch.setattr(settings, "RULES_PATTERN_MAX_CHANGED_LINES", 111)
        monkeypatch.setattr(settings, "RULES_PATTERN_MAX_CONCURRENCY", 1)
        service = ReviewService(
            llm_service=MagicMock(spec=LLMService),
            pr_context_client=None,
        )
        limits = service.pattern_scan_limits
        assert limits.line_timeout_seconds == pytest.approx(0.025)
        assert limits.task_budget_seconds == pytest.approx(1.5)
        assert limits.max_candidates_per_rule == 7
        assert limits.max_candidates_per_task == 9
        assert limits.max_changed_lines == 111
        assert limits.max_concurrency == 1

    def test_merged_prompt_and_pattern_blocks_are_ordered(self, monkeypatch):
        pattern = pattern_rule()
        prompt = prompt_rule()

        async def fake_scan(gate, context, limits):
            return scan_result(pattern, LINE)

        monkeypatch.setattr(
            review_service_module,
            "scan_pattern_candidates_async",
            fake_scan,
        )
        service, llm = make_service(
            rules=make_payload([pattern, prompt]),
            pattern_enabled=True,
        )
        result = asyncio.run(service.review(make_request()))
        user = llm.generate_findings.call_args[0][0][1]["content"]
        assert user.index("<project_rules>") < user.index(
            "<pattern_candidates>"
        )
        assert result.rule_execution.status is RuleExecutionTaskStatus.COMPLETE
        assert result.report["rules"]["checked"] == 2
