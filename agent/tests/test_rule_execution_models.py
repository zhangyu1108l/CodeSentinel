"""B1 result model contract tests (Phase 12.4-B1, REV 3.2)."""

import pytest
from pydantic import ValidationError

from app.rules.result_models import (
    RuleExecutionExclusion,
    RuleExecutionRecord,
    RuleExecutionStatus,
    RuleExecutionTaskStatus,
    RuleExecutionTotals,
    RuleExecutionReason,
    RuleExclusionReason,
    RuleUnavailableReason,
    RuleExecutionPayload,
)
from app.schemas.review import (
    ReviewFinding,
    ReviewTaskResult,
    RuleSource,
)
from tests.test_review_schemas import make_finding


def record(**overrides):
    data = {
        "rule_key": "PROJ-AUTH-001",
        "rule_version": 3,
        "status": "CHECKED",
        "reason": None,
        "finding_count": 0,
    }
    data.update(overrides)
    return data


def exclusion(**overrides):
    data = {
        "rule_key": "PROJ-AUTH-001",
        "rule_version": 2,
        "source_rule_set_id": 9,
        "reason": "SHADOWED",
    }
    data.update(overrides)
    return data


def totals(**overrides):
    data = {
        "checked_count": 1,
        "skipped_count": 0,
        "failed_count": 0,
        "budget_excluded_count": 0,
    }
    data.update(overrides)
    return data


def payload(**overrides):
    data = {
        "schema_version": 1,
        "snapshot_id": 42,
        "status": "COMPLETE",
        "totals": totals(),
        "excluded": [],
        "records": [record()],
    }
    data.update(overrides)
    return data


class TestFiniteEnums:
    def test_execution_statuses_are_exactly_four(self):
        assert {item.value for item in RuleExecutionStatus} == {
            "CHECKED",
            "SKIPPED",
            "FAILED",
            "BUDGET_EXCLUDED",
        }

    def test_task_statuses_are_exactly_four(self):
        assert {item.value for item in RuleExecutionTaskStatus} == {
            "COMPLETE",
            "PARTIAL",
            "UNAVAILABLE",
            "NOT_APPLICABLE",
        }

    def test_exclusion_reasons_are_finite(self):
        assert {item.value for item in RuleExclusionReason} == {
            "SHADOWED",
            "INVALID_RULE",
            "LIMIT_EXCEEDED",
            "RULE_COUNT_EXCEEDED",
            "TOTAL_TEXT_EXCEEDED",
        }

    def test_unavailable_reasons_are_finite_lowercase(self):
        assert {item.value for item in RuleUnavailableReason} == {
            "snapshot_missing",
            "snapshot_hash_mismatch",
            "invalid_snapshot",
            "schema_unsupported",
            "task_mismatch",
            "repository_mismatch",
            "rule_type_unsupported",
        }
        assert all(
            value == value.lower()
            for value in {item.value for item in RuleUnavailableReason}
        )

    def test_record_reason_subsets_are_disjoint(self):
        skip = {
            "LANGUAGE_MISMATCH",
            "PATH_MISMATCH",
            "DISABLED",
            "NO_MATCH",
            "CONTENT_UNAVAILABLE",
        }
        budget = {
            "LIMIT_EXCEEDED",
            "RULE_COUNT_EXCEEDED",
            "TOTAL_TEXT_EXCEEDED",
        }
        failed = {
            "PROMPT_RENDER_ERROR",
            "INTERNAL_ERROR",
            "PATTERN_COMPILE_ERROR",
            "PATTERN_TIMEOUT",
            "PATTERN_BUDGET_EXCEEDED",
        }
        all_reasons = {item.value for item in RuleExecutionReason}
        assert all_reasons == skip | budget | failed
        assert not (skip & budget)
        assert not (skip & failed)
        assert not (budget & failed)


class TestStrictResultModels:
    def test_record_rejects_unknown_field(self):
        with pytest.raises(ValidationError):
            RuleExecutionRecord.model_validate(
                record(future_field="not-allowed")
            )

    def test_exclusion_rejects_unknown_field(self):
        with pytest.raises(ValidationError):
            RuleExecutionExclusion.model_validate(
                exclusion(future_field="not-allowed")
            )

    def test_payload_rejects_unknown_field(self):
        with pytest.raises(ValidationError):
            RuleExecutionPayload.model_validate(
                payload(future_field="not-allowed")
            )

    def test_totals_reject_unknown_field_and_negative_values(self):
        with pytest.raises(ValidationError):
            RuleExecutionTotals.model_validate(
                {**totals(), "future": 1}
            )
        for field in (
            "checked_count",
            "skipped_count",
            "failed_count",
            "budget_excluded_count",
        ):
            with pytest.raises(ValidationError):
                RuleExecutionTotals.model_validate(totals(**{field: -1}))

    def test_record_rejects_negative_count_and_duration(self):
        with pytest.raises(ValidationError):
            RuleExecutionRecord.model_validate(
                record(finding_count=-1)
            )
        with pytest.raises(ValidationError):
            RuleExecutionRecord.model_validate(
                record(duration_ms=-1)
            )

    def test_checked_cannot_carry_reason(self):
        with pytest.raises(ValidationError):
            RuleExecutionRecord.model_validate(
                record(reason="INTERNAL_ERROR")
            )

    @pytest.mark.parametrize(
        ("status", "reason"),
        [
            ("SKIPPED", "LANGUAGE_MISMATCH"),
            ("SKIPPED", "PATH_MISMATCH"),
            ("SKIPPED", "DISABLED"),
            ("SKIPPED", "NO_MATCH"),
            ("SKIPPED", "CONTENT_UNAVAILABLE"),
            ("BUDGET_EXCLUDED", "LIMIT_EXCEEDED"),
            ("BUDGET_EXCLUDED", "RULE_COUNT_EXCEEDED"),
            ("BUDGET_EXCLUDED", "TOTAL_TEXT_EXCEEDED"),
            ("FAILED", "PROMPT_RENDER_ERROR"),
            ("FAILED", "INTERNAL_ERROR"),
            ("FAILED", "PATTERN_COMPILE_ERROR"),
            ("FAILED", "PATTERN_TIMEOUT"),
            ("FAILED", "PATTERN_BUDGET_EXCEEDED"),
        ],
    )
    def test_valid_status_reason_pairs(self, status, reason):
        item = RuleExecutionRecord.model_validate(
            record(status=status, reason=reason)
        )
        assert item.status.value == status
        assert item.reason.value == reason

    @pytest.mark.parametrize(
        ("status", "reason"),
        [
            ("SKIPPED", "INTERNAL_ERROR"),
            ("SKIPPED", "PATTERN_TIMEOUT"),
            ("BUDGET_EXCLUDED", "INTERNAL_ERROR"),
            ("FAILED", "LANGUAGE_MISMATCH"),
            ("FAILED", "TOTAL_TEXT_EXCEEDED"),
            ("FAILED", "NO_MATCH"),
            ("CHECKED", None),
        ],
    )
    def test_invalid_status_reason_pairs(self, status, reason):
        if status == "CHECKED":
            valid = RuleExecutionRecord.model_validate(record())
            assert valid.reason is None
            return
        with pytest.raises(ValidationError):
            RuleExecutionRecord.model_validate(
                record(status=status, reason=reason)
            )

    def test_unknown_exclusion_reason_rejected(self):
        with pytest.raises(ValidationError):
            RuleExecutionExclusion.model_validate(
                exclusion(reason="FAILED")
            )

    def test_schema_version_must_be_exactly_one(self):
        with pytest.raises(ValidationError):
            RuleExecutionPayload.model_validate(payload(schema_version=2))
        data = payload()
        del data["schema_version"]
        assert (
            RuleExecutionPayload.model_validate(data).schema_version == 1
        )


class TestPayloadStateShape:
    def test_unavailable_requires_empty_and_zero_totals(self):
        item = RuleExecutionPayload.model_validate(
            payload(
                status="UNAVAILABLE",
                snapshot_id=None,
                totals=totals(
                    checked_count=0,
                    skipped_count=0,
                    failed_count=0,
                    budget_excluded_count=0,
                ),
                records=[],
                excluded=[],
            )
        )
        assert item.status is RuleExecutionTaskStatus.UNAVAILABLE
        assert item.totals.total == 0

        with pytest.raises(ValidationError):
            RuleExecutionPayload.model_validate(
                payload(
                    status="UNAVAILABLE",
                    snapshot_id=None,
                    totals=totals(
                        checked_count=0,
                        skipped_count=0,
                        failed_count=0,
                        budget_excluded_count=0,
                    ),
                    records=[record()],
                )
            )

    def test_not_applicable_requires_empty_and_zero_totals(self):
        item = RuleExecutionPayload.model_validate(
            payload(
                status="NOT_APPLICABLE",
                snapshot_id=None,
                totals=totals(
                    checked_count=0,
                    skipped_count=0,
                    failed_count=0,
                    budget_excluded_count=0,
                ),
                records=[],
                excluded=[],
            )
        )
        assert item.status is RuleExecutionTaskStatus.NOT_APPLICABLE

    def test_complete_requires_snapshot_id(self):
        with pytest.raises(ValidationError):
            RuleExecutionPayload.model_validate(
                payload(status="COMPLETE", snapshot_id=None)
            )

    def test_totals_must_match_records(self):
        with pytest.raises(ValidationError):
            RuleExecutionPayload.model_validate(
                payload(
                    totals=totals(
                        checked_count=2,
                        skipped_count=0,
                        failed_count=0,
                        budget_excluded_count=0,
                    )
                )
            )

    def test_complete_cannot_contain_failed(self):
        with pytest.raises(ValidationError):
            RuleExecutionPayload.model_validate(
                payload(
                    records=[
                        record(status="FAILED", reason="INTERNAL_ERROR")
                    ],
                    totals=totals(
                        checked_count=0,
                        skipped_count=0,
                        failed_count=1,
                        budget_excluded_count=0,
                    ),
                )
            )

    def test_partial_requires_failure_or_budget_exclusion(self):
        with pytest.raises(ValidationError):
            RuleExecutionPayload.model_validate(
                payload(status="PARTIAL")
            )
        item = RuleExecutionPayload.model_validate(
            payload(
                status="PARTIAL",
                records=[
                    record(
                        status="BUDGET_EXCLUDED",
                        reason="TOTAL_TEXT_EXCEEDED",
                        rule_key="PROJ-LONG-005",
                    )
                ],
                totals=totals(
                    checked_count=0,
                    skipped_count=0,
                    failed_count=0,
                    budget_excluded_count=1,
                ),
            )
        )
        assert item.totals.budget_excluded_count == 1

    def test_duplicate_excluded_triple_rejected(self):
        with pytest.raises(ValidationError):
            RuleExecutionPayload.model_validate(
                payload(excluded=[exclusion(), exclusion()])
            )

    def test_zero_rule_complete_is_allowed(self):
        item = RuleExecutionPayload.model_validate(
            payload(
                records=[],
                excluded=[],
                totals=totals(
                    checked_count=0,
                    skipped_count=0,
                    failed_count=0,
                    budget_excluded_count=0,
                ),
            )
        )
        assert item.status is RuleExecutionTaskStatus.COMPLETE
        assert item.records == []


class TestFindingCompatibility:
    def test_historical_finding_has_null_source_and_version(self):
        finding = ReviewFinding(**make_finding())
        assert finding.rule_source is None
        assert finding.rule_version is None

    def test_ai_and_static_findings_require_null_version(self):
        for source in ("AI", "STATIC"):
            finding = ReviewFinding(
                **make_finding(rule_source=source, rule_version=None)
            )
            assert finding.rule_source is RuleSource(source)
        with pytest.raises(ValidationError):
            ReviewFinding(**make_finding(rule_source="AI", rule_version=3))

    def test_custom_finding_requires_positive_version(self):
        finding = ReviewFinding(
            **make_finding(rule_source="CUSTOM", rule_version=1)
        )
        assert finding.rule_source is RuleSource.CUSTOM
        with pytest.raises(ValidationError):
            ReviewFinding(**make_finding(rule_source="CUSTOM"))
        with pytest.raises(ValidationError):
            ReviewFinding(
                **make_finding(rule_source="CUSTOM", rule_version=0)
            )

    def test_unknown_source_rejected(self):
        with pytest.raises(ValidationError):
            ReviewFinding(**make_finding(rule_source="LEGACY"))

    def test_result_dtos_reject_unknown_fields(self):
        with pytest.raises(ValidationError):
            ReviewFinding(**make_finding(future_field="not-allowed"))
        with pytest.raises(ValidationError):
            ReviewTaskResult(
                task_id=1,
                status="COMPLETED",
                report={},
                findings=[],
                future_field="not-allowed",
            )

    def test_result_rule_execution_is_optional(self):
        result = ReviewTaskResult(
            task_id=1,
            status="COMPLETED",
            report={},
            findings=[ReviewFinding(**make_finding())],
        )
        assert result.rule_execution is None

    def test_result_accepts_fully_formed_rule_execution(self):
        result = ReviewTaskResult(
            task_id=1,
            status="DEGRADED",
            report={},
            findings=[],
            rule_execution=payload(
                status="UNAVAILABLE",
                snapshot_id=None,
                records=[],
                totals=totals(
                    checked_count=0,
                    skipped_count=0,
                    failed_count=0,
                    budget_excluded_count=0,
                ),
            ),
        )
        assert result.rule_execution.status is (
            RuleExecutionTaskStatus.UNAVAILABLE
        )
