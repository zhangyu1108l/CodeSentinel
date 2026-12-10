"""Tests for the frozen custom-rule snapshot DTOs (Phase 12.4-A1)."""

import pytest
from pydantic import ValidationError

from app.rules.models import (
    RuleDetectionType,
    RuleExclusion,
    RulePayload,
    RuleSnapshotStatus,
    RuleSpec,
)
from app.schemas.review import Category, Severity

JAVA_RULE_ITEM = {
    "rule_key": "PROJ-AUTH-001",
    "rule_version": 3,
    "category": "SECURITY",
    "severity": "HIGH",
    "languages": ["JAVA"],
    "path_globs": ["**/*Controller.java"],
    "detection_type": "PROMPT",
    "title": "Controllers must authorize",
    "description": "Every handler must check.",
    "instruction": "Flag handlers without a check.",
    "pattern": None,
    "references": ["PROJECT-SEC-3"],
}

JAVA_RULE_EXCLUSION = {
    "rule_key": "PROJ-AUTH-001",
    "rule_version": 2,
    "source_rule_set_id": 9,
    "reason": "SHADOWED",
}

JAVA_RULE_PAYLOAD = {
    "schema_version": 1,
    "snapshot_id": 42,
    "task_id": 7,
    "repository": "owner/repo",
    "hash": "9f2c",
    "status": "READY",
    "reason": None,
    "excluded_count": 0,
    "excluded": [],
    "items": [JAVA_RULE_ITEM],
}


def java_payload(**overrides):
    return {**JAVA_RULE_PAYLOAD, **overrides}


class TestRuleSpec:
    def test_parses_java_item(self):
        item = RuleSpec.model_validate(JAVA_RULE_ITEM)

        assert item.rule_key == "PROJ-AUTH-001"
        assert item.rule_version == 3
        assert item.category is Category.SECURITY
        assert item.severity is Severity.HIGH
        assert item.languages == ["JAVA"]
        assert item.path_globs == ["**/*Controller.java"]
        assert item.detection_type is RuleDetectionType.PROMPT
        assert item.title == "Controllers must authorize"
        assert item.description == "Every handler must check."
        assert item.instruction == "Flag handlers without a check."
        assert item.pattern is None
        assert item.references == ["PROJECT-SEC-3"]

    def test_nullable_prompt_fields_are_allowed(self):
        item = RuleSpec.model_validate(
            {**JAVA_RULE_ITEM, "instruction": None, "pattern": None}
        )
        assert item.instruction is None
        assert item.pattern is None

    def test_unknown_item_fields_are_retained(self):
        item = RuleSpec.model_validate(
            {**JAVA_RULE_ITEM, "future_item_field": "kept"}
        )
        assert item.model_extra["future_item_field"] == "kept"

    def test_invalid_rule_key_is_rejected(self):
        with pytest.raises(ValidationError):
            RuleSpec.model_validate({**JAVA_RULE_ITEM, "rule_key": "bad key"})

    def test_invalid_category_and_detection_type_are_rejected(self):
        with pytest.raises(ValidationError):
            RuleSpec.model_validate(
                {**JAVA_RULE_ITEM, "category": "NOT_A_CATEGORY"}
            )
        with pytest.raises(ValidationError):
            RuleSpec.model_validate(
                {**JAVA_RULE_ITEM, "detection_type": "REGEX"}
            )


class TestRuleExclusion:
    def test_parses_java_exclusion_without_converting_reason(self):
        exclusion = RuleExclusion.model_validate(JAVA_RULE_EXCLUSION)

        assert exclusion.rule_key == "PROJ-AUTH-001"
        assert exclusion.rule_version == 2
        assert exclusion.source_rule_set_id == 9
        assert exclusion.reason == "SHADOWED"

    def test_shadowed_exclusion_may_share_key_with_winner(self):
        payload = RulePayload.model_validate(
            java_payload(
                status="DEGRADED",
                excluded_count=1,
                excluded=[JAVA_RULE_EXCLUSION],
            )
        )

        assert payload.items[0].rule_key == payload.excluded[0].rule_key
        assert payload.items[0].rule_version == 3
        assert payload.excluded[0].rule_version == 2


class TestRulePayload:
    def test_parses_java_payload(self):
        payload = RulePayload.model_validate(JAVA_RULE_PAYLOAD)

        assert payload.schema_version == 1
        assert payload.snapshot_id == 42
        assert payload.task_id == 7
        assert payload.repository == "owner/repo"
        assert payload.hash == "9f2c"
        assert payload.status is RuleSnapshotStatus.READY
        assert payload.reason is None
        assert payload.excluded_count == 0
        assert payload.items[0].rule_key == "PROJ-AUTH-001"

    def test_unavailable_reason_is_preserved(self):
        payload = RulePayload.model_validate(
            java_payload(
                status="UNAVAILABLE",
                reason="snapshot_hash_mismatch",
                items=[],
            )
        )

        assert payload.status is RuleSnapshotStatus.UNAVAILABLE
        assert payload.reason == "snapshot_hash_mismatch"

    def test_unknown_status_is_rejected(self):
        with pytest.raises(ValidationError):
            RulePayload.model_validate(java_payload(status="BROKEN"))

    def test_missing_identity_is_rejected(self):
        broken = java_payload()
        del broken["schema_version"]
        with pytest.raises(ValidationError):
            RulePayload.model_validate(broken)

    def test_invalid_collection_type_is_rejected(self):
        with pytest.raises(ValidationError):
            RulePayload.model_validate(
                java_payload(items={"not": "a list"})
            )

    def test_unknown_payload_fields_are_retained(self):
        payload = RulePayload.model_validate(
            java_payload(future_payload_field={"nested": True})
        )
        assert payload.model_extra["future_payload_field"] == {
            "nested": True
        }
