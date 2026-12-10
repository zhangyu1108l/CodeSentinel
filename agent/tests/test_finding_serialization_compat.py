"""Finding / ReviewTaskResult wire compatibility tests (REV 3.2 §17).

These tests lock the Python -> Java JSON shape: historical findings and
no-rule results must serialize exactly as before, while CUSTOM attribution
is emitted only when it actually exists.
"""

import json

import pytest

from app.schemas.review import ReviewFinding, ReviewTaskResult
from tests.test_review_schemas import make_finding

LEGACY_FINDING_FIELDS = (
    "category",
    "severity",
    "confidence",
    "rule_id",
    "title",
    "file_path",
    "start_line",
    "end_line",
    "description",
    "reason",
    "suggestion",
    "references",
)
LEGACY_RESULT_FIELDS = ("task_id", "status", "report", "findings")


def legacy_finding(data):
    return {name: data[name] for name in LEGACY_FINDING_FIELDS}


def complete_payload():
    return {
        "schema_version": 1,
        "snapshot_id": 42,
        "status": "COMPLETE",
        "totals": {
            "checked_count": 1,
            "skipped_count": 0,
            "failed_count": 0,
            "budget_excluded_count": 0,
        },
        "records": [
            {
                "rule_key": "PROJ-AUTH-001",
                "rule_version": 3,
                "status": "CHECKED",
                "reason": None,
                "finding_count": 0,
            }
        ],
        "excluded": [],
    }


class TestFindingSerialization:
    def test_historical_finding_matches_legacy_json_exactly(self):
        data = make_finding()
        dumped = ReviewFinding(**data).model_dump(mode="json")
        expected = legacy_finding(data)

        assert set(dumped) == set(LEGACY_FINDING_FIELDS)
        assert dumped == expected
        assert json.dumps(dumped) == json.dumps(expected)
        assert "rule_source" not in dumped
        assert "rule_version" not in dumped

        restored = ReviewFinding.model_validate(json.loads(json.dumps(dumped)))
        assert restored.rule_source is None
        assert restored.rule_version is None

    def test_custom_finding_outputs_source_and_version(self):
        dumped = ReviewFinding(
            **make_finding(rule_source="CUSTOM", rule_version=3)
        ).model_dump(mode="json")

        assert dumped["rule_source"] == "CUSTOM"
        assert dumped["rule_version"] == 3
        assert set(dumped) == set(LEGACY_FINDING_FIELDS) | {
            "rule_source",
            "rule_version",
        }
        assert json.loads(json.dumps(dumped)) == dumped

    @pytest.mark.parametrize("source", ["AI", "STATIC"])
    def test_ai_and_static_do_not_output_a_version(self, source):
        dumped = ReviewFinding(
            **make_finding(rule_source=source)
        ).model_dump(mode="json")

        assert dumped["rule_source"] == source
        assert "rule_version" not in dumped
        assert dumped.get("rule_version") is None

    def test_null_source_finding_keeps_legacy_shape(self):
        dumped = ReviewFinding(
            **make_finding(rule_source=None, rule_version=None)
        ).model_dump(mode="json")

        assert set(dumped) == set(LEGACY_FINDING_FIELDS)
        assert dumped == legacy_finding(make_finding())


class TestResultSerialization:
    def test_result_without_rule_execution_keeps_old_json_shape(self):
        finding = ReviewFinding(**make_finding())
        result = ReviewTaskResult(
            task_id=1,
            status="COMPLETED",
            report={},
            findings=[finding],
        )
        dumped = result.model_dump(mode="json")

        assert set(dumped) == set(LEGACY_RESULT_FIELDS)
        assert "rule_execution" not in dumped
        assert dumped["findings"][0] == legacy_finding(make_finding())
        expected = {
            "task_id": 1,
            "status": "COMPLETED",
            "report": {},
            "findings": [legacy_finding(make_finding())],
        }
        assert json.dumps(dumped) == json.dumps(expected)
        assert ReviewTaskResult.model_validate(dumped) == result

    def test_result_with_rule_execution_serializes_correctly(self):
        payload = complete_payload()
        result = ReviewTaskResult(
            task_id=1,
            status="DEGRADED",
            report={},
            findings=[
                ReviewFinding(
                    **make_finding(rule_source="CUSTOM", rule_version=3)
                )
            ],
            rule_execution=payload,
        )
        dumped = result.model_dump(mode="json")

        assert set(dumped) == set(LEGACY_RESULT_FIELDS) | {"rule_execution"}
        echoed = dumped["rule_execution"]
        assert echoed["schema_version"] == 1
        assert echoed["snapshot_id"] == 42
        assert echoed["status"] == "COMPLETE"
        assert set(echoed) == {
            "schema_version",
            "snapshot_id",
            "status",
            "totals",
            "excluded",
            "records",
        }
        assert echoed["totals"]["checked_count"] == 1
        assert echoed["records"][0]["status"] == "CHECKED"
        assert dumped["findings"][0]["rule_source"] == "CUSTOM"
        assert dumped["findings"][0]["rule_version"] == 3
        assert json.loads(json.dumps(dumped)) == dumped
        assert ReviewTaskResult.model_validate(dumped) == result

    def test_worker_submission_payload_remains_whitelisted(self, monkeypatch):
        from unittest.mock import MagicMock

        from app.worker import java_client as java_client_module
        from app.worker.java_client import JavaServiceClient

        post = MagicMock()
        post.return_value = MagicMock(
            status_code=200,
            json=lambda: {"duplicate": False, "publish_status": "PENDING"},
        )
        monkeypatch.setattr(java_client_module.httpx, "post", post)

        result = ReviewTaskResult(
            task_id=1,
            status="COMPLETED",
            report={"summary": "not sent"},
            findings=[ReviewFinding(**make_finding())],
            rule_execution=complete_payload(),
        )
        client = JavaServiceClient(
            base_url="http://java.local:8080",
            internal_token="compat-test-token",
            submit_timeout=5.0,
        )
        client.submit_result(1, "abc123", result)

        payload = post.call_args.kwargs["json"]
        # Phase 12.5-D adds the final rule_execution to the same whitelist;
        # the in-memory context and the local report are still never sent.
        assert set(payload) == {
            "commit_sha",
            "status",
            "findings",
            "rule_execution",
        }
        assert "rule_execution_context" not in payload
        assert payload["rule_execution"]["status"] == "COMPLETE"
        assert set(payload["findings"][0]) == set(LEGACY_FINDING_FIELDS)
