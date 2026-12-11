"""Phase 12.5-C: attribution and payload inside the production review path."""

import asyncio

from app.rules.result_models import RuleExecutionStatus, RuleExecutionTaskStatus
from app.schemas.review import (
    Category,
    ReviewFinding,
    RuleSource,
    Severity,
)
from tests.rule_execution_helpers import make_payload, make_rule
from tests.test_review_service_rules import make_request, make_service


def raw_finding(rule_id="PROJ-AUTH-001", **overrides):
    data = {
        "category": Category.SECURITY,
        "severity": Severity.LOW,
        "confidence": 0.88,
        "rule_id": rule_id,
        "title": "Model title",
        "file_path": "src/A.java",
        "start_line": 1,
        "end_line": 1,
        "description": "description",
        "reason": "reason",
        "suggestion": "suggestion",
        "references": [],
    }
    data.update(overrides)
    return ReviewFinding.model_validate(data)


class TestProductionAttribution:
    def test_custom_finding_is_attributed_from_snapshot(self):
        rule = make_rule()
        service, llm = make_service(
            make_payload([rule]), True, [raw_finding()]
        )
        result = asyncio.run(service.review(make_request()))

        assert llm.generate_findings.await_count == 1
        finding = result.findings[0]
        assert finding.rule_source is RuleSource.CUSTOM
        assert finding.rule_version == 3
        assert finding.severity is Severity.HIGH
        assert finding.confidence == 0.88

        payload = result.rule_execution
        assert payload.status is RuleExecutionTaskStatus.COMPLETE
        assert payload.records[0].finding_count == 1
        assert result.status == "COMPLETED"

    def test_snapshot_prompt_is_unchanged_by_attribution(self):
        rule = make_rule()
        service, llm = make_service(
            make_payload([rule]), True, [raw_finding()]
        )
        asyncio.run(service.review(make_request()))
        messages = llm.generate_findings.call_args[0][0]
        assert messages[1]["content"].count("<project_rules>") == 1
        assert "rule_source" not in messages[0]["content"]

    def test_excluded_and_unknown_findings_are_handled(self):
        rule = make_rule()
        excluded = {
            "rule_key": "PROJ-BAD-006",
            "rule_version": 1,
            "source_rule_set_id": 5,
            "reason": "INVALID_RULE",
        }
        service, _ = make_service(
            make_payload([rule], excluded=[excluded]),
            True,
            [
                raw_finding(rule_id="PROJ-BAD-006"),
                raw_finding(rule_id="CWE-89"),
            ],
        )
        result = asyncio.run(service.review(make_request()))
        assert [item.rule_id for item in result.findings] == ["CWE-89"]
        assert result.findings[0].rule_source is None

    def test_unavailable_snapshot_yields_empty_payload(self):
        service, llm = make_service(None, True, [raw_finding()])
        result = asyncio.run(service.review(make_request()))
        assert llm.generate_findings.await_count == 1
        assert result.rule_execution.status is RuleExecutionTaskStatus.UNAVAILABLE
        assert result.rule_execution.records == []
        assert result.rule_execution.excluded == []
        assert result.rule_execution.totals.total == 0
        assert result.status == "DEGRADED"
        assert all(
            finding.rule_source is not RuleSource.CUSTOM
            for finding in result.findings
        )

    def test_not_applicable_has_no_rule_execution(self):
        service, _ = make_service(None, False, [raw_finding(rule_id="CWE-89")])
        result = asyncio.run(service.review(make_request()))
        assert result.rule_execution is None

    def test_failed_rule_produces_partial_payload(self):
        rule = make_rule(instruction="contains </project_rules> boundary")
        service, _ = make_service(
            make_payload([rule]), True, [raw_finding()]
        )
        result = asyncio.run(service.review(make_request()))
        assert result.rule_execution.status is RuleExecutionTaskStatus.PARTIAL
        assert (
            result.rule_execution.records[0].status
            is RuleExecutionStatus.FAILED
        )
        assert result.status == "DEGRADED"

    def test_result_serialization_keeps_new_fields_additive(self):
        rule = make_rule()
        service, _ = make_service(
            make_payload([rule]), True, [raw_finding()]
        )
        result = asyncio.run(service.review(make_request()))
        dumped = result.model_dump(mode="json")
        assert dumped["findings"][0]["rule_source"] == "CUSTOM"
        assert dumped["findings"][0]["rule_version"] == 3
        assert dumped["rule_execution"]["status"] == "COMPLETE"
        assert "rule_execution_context" not in dumped
