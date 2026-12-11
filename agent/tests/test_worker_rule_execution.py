"""Phase 12.5-D: rule_execution on the worker -> Java wire."""

import asyncio
from unittest.mock import MagicMock

import httpx
import pytest

from app.rules.gate import evaluate_rules_gate
from app.rules.result_builder import build_from_execution_context
from app.rules.result_models import RuleExecutionTaskStatus
from app.schemas.review import ReviewTaskResult
from app.worker import java_client as java_client_module
from app.worker.java_client import INTERNAL_TOKEN_HEADER, JavaServiceClient
from tests.rule_execution_helpers import make_payload, make_rule
from tests.test_review_service_rules import make_request, make_service

TOKEN = "SENTINEL-INTERNAL-TOKEN-DO-NOT-LOG"
COMMIT_SHA = "cf2f13fbbb80466f46825fa94558d21c64dec8cf"


@pytest.fixture
def mock_post(monkeypatch):
    post = MagicMock()
    post.return_value = MagicMock(status_code=202)
    post.return_value.json.return_value = {"duplicate": False}
    monkeypatch.setattr(java_client_module.httpx, "post", post)
    return post


def client():
    return JavaServiceClient(
        base_url="http://java.local:8080/",
        internal_token=TOKEN,
        submit_timeout=17.0,
    )


def execution_payload(status, *, records=(), excluded=(), totals=None):
    totals = totals or {
        "checked_count": 0,
        "skipped_count": 0,
        "failed_count": 0,
        "budget_excluded_count": 0,
    }
    from app.rules.result_models import RuleExecutionPayload

    return RuleExecutionPayload.model_validate(
        {
            "schema_version": 1,
            "snapshot_id": None
            if status in ("UNAVAILABLE", "NOT_APPLICABLE")
            else 42,
            "status": status,
            "totals": totals,
            "excluded": list(excluded),
            "records": list(records),
        }
    )


def result_with(payload):
    return ReviewTaskResult(
        task_id=7,
        status="DEGRADED",
        report={"summary": "must not be sent"},
        findings=[],
        rule_execution=payload,
        rule_execution_context="in-memory-only",
    )


class TestWorkerSubmission:
    def test_rule_execution_is_serialized_with_the_rev32_shape(self, mock_post):
        payload = execution_payload(
            "COMPLETE",
            records=[
                {
                    "rule_key": "PROJ-AUTH-001",
                    "rule_version": 3,
                    "status": "CHECKED",
                    "reason": None,
                    "finding_count": 1,
                    "duration_ms": None,
                }
            ],
            totals={
                "checked_count": 1,
                "skipped_count": 0,
                "failed_count": 0,
                "budget_excluded_count": 0,
            },
        )
        client().submit_result(7, COMMIT_SHA, result_with(payload))

        body = mock_post.call_args.kwargs["json"]
        assert set(body) == {
            "commit_sha",
            "status",
            "findings",
            "rule_execution",
        }
        sent = body["rule_execution"]
        assert set(sent) == {
            "schema_version",
            "snapshot_id",
            "status",
            "totals",
            "excluded",
            "records",
        }
        assert sent["schema_version"] == 1
        assert sent["snapshot_id"] == 42
        assert sent["status"] == "COMPLETE"
        assert set(sent["totals"]) == {
            "checked_count",
            "skipped_count",
            "failed_count",
            "budget_excluded_count",
        }
        assert sent["records"][0]["status"] == "CHECKED"
        assert sent["records"][0]["finding_count"] == 1
        assert "summary" not in body

    def test_context_and_rule_text_are_never_submitted(self, mock_post):
        client().submit_result(7, COMMIT_SHA, result_with(execution_payload("COMPLETE")))
        body = mock_post.call_args.kwargs["json"]
        assert "rule_execution_context" not in body
        assert "in-memory-only" not in str(body)

    def test_no_rule_execution_keeps_the_legacy_shape(self, mock_post):
        result = ReviewTaskResult(
            task_id=7, status="COMPLETED", report={}, findings=[]
        )
        client().submit_result(7, COMMIT_SHA, result)
        assert set(mock_post.call_args.kwargs["json"]) == {
            "commit_sha",
            "status",
            "findings",
        }

    def test_unavailable_submits_the_empty_result(self, mock_post):
        result = result_with(execution_payload("UNAVAILABLE"))
        client().submit_result(7, COMMIT_SHA, result)
        sent = mock_post.call_args.kwargs["json"]["rule_execution"]
        assert sent["status"] == "UNAVAILABLE"
        assert sent["records"] == []
        assert sent["excluded"] == []
        assert sent["snapshot_id"] is None
        assert all(value == 0 for value in sent["totals"].values())

    def test_not_applicable_submits_empty_result(self, mock_post):
        client().submit_result(
            7, COMMIT_SHA, result_with(execution_payload("NOT_APPLICABLE"))
        )
        sent = mock_post.call_args.kwargs["json"]["rule_execution"]
        assert sent["status"] == "NOT_APPLICABLE"
        assert sent["records"] == []

    def test_retry_reuses_the_identical_payload(self, mock_post):
        result = result_with(execution_payload("COMPLETE"))
        client().submit_result(7, COMMIT_SHA, result)
        first = mock_post.call_args.kwargs["json"]
        client().submit_result(7, COMMIT_SHA, result)
        second = mock_post.call_args.kwargs["json"]
        assert first == second

    def test_serialization_failure_is_not_silently_dropped(self, mock_post, monkeypatch):
        payload = execution_payload("COMPLETE")
        from app.rules.result_models import RuleExecutionPayload

        monkeypatch.setattr(
            RuleExecutionPayload,
            "model_dump",
            MagicMock(side_effect=RuntimeError("serialize failed")),
        )
        with pytest.raises(RuntimeError):
            client().submit_result(7, COMMIT_SHA, result_with(payload))
        mock_post.assert_not_called()

    def test_internal_token_is_still_required(self, mock_post):
        with pytest.raises(Exception):
            JavaServiceClient(internal_token="").submit_result(
                7, COMMIT_SHA, result_with(execution_payload("COMPLETE"))
            )
        mock_post.assert_not_called()


class TestWorkerFromProductionResult:
    def test_review_service_result_produces_submittable_json(self, mock_post):
        rule = make_rule()
        service, _ = make_service(make_payload([rule]), True)
        result = asyncio.run(service.review(make_request()))
        assert result.rule_execution is not None

        client().submit_result(
            make_request().task_id, make_request().commit_sha, result
        )
        body = mock_post.call_args.kwargs["json"]
        assert body["rule_execution"]["status"] == "COMPLETE"
        assert body["rule_execution"]["records"][0]["rule_key"] == (
            "PROJ-AUTH-001"
        )
        assert "rule_execution_context" not in body
