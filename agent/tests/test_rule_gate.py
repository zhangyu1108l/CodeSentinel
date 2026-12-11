"""Tests for the read-only rule snapshot status gate (Phase 12.4-A1)."""

from app.rules.gate import gate_rules
from app.rules.models import RulePayload, RuleSnapshotStatus

ITEM = {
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

SHADOWED = {
    "rule_key": "PROJ-AUTH-001",
    "rule_version": 2,
    "source_rule_set_id": 9,
    "reason": "SHADOWED",
}

BUDGET_EXCLUDED = {
    "rule_key": "PROJ-LONG-005",
    "rule_version": 1,
    "source_rule_set_id": 9,
    "reason": "TOTAL_TEXT_EXCEEDED",
}

PAYLOAD = {
    "schema_version": 1,
    "snapshot_id": 42,
    "task_id": 7,
    "repository": "owner/repo",
    "hash": "9f2c",
    "status": "READY",
    "reason": None,
    "excluded_count": 0,
    "excluded": [],
    "items": [ITEM],
}


def payload(**overrides):
    return RulePayload.model_validate({**PAYLOAD, **overrides})


class TestGateRules:
    def test_disabled_feature_has_no_executable_rules(self):
        result = gate_rules(False, payload())

        assert result.enabled is False
        assert result.status is None
        assert result.executable_items == ()
        assert result.excluded == ()
        assert result.has_executable_rules is False

    def test_null_payload_has_no_executable_rules(self):
        result = gate_rules(True, None)

        assert result.enabled is True
        assert result.status is None
        assert result.executable_items == ()
        assert result.is_unavailable is False

    def test_ready_returns_items(self):
        result = gate_rules(True, payload(status="READY"))

        assert result.enabled is True
        assert result.status is RuleSnapshotStatus.READY
        assert result.unavailable_reason is None
        assert [item.rule_key for item in result.executable_items] == [
            "PROJ-AUTH-001"
        ]
        assert result.has_executable_rules is True

    def test_degraded_returns_items_and_preserves_exclusions(self):
        result = gate_rules(
            True,
            payload(
                status="DEGRADED",
                excluded_count=2,
                excluded=[SHADOWED, BUDGET_EXCLUDED],
            ),
        )

        assert result.status is RuleSnapshotStatus.DEGRADED
        assert result.unavailable_reason is None
        assert len(result.executable_items) == 1
        assert [exclusion.reason for exclusion in result.excluded] == [
            "SHADOWED",
            "TOTAL_TEXT_EXCEEDED",
        ]
        assert "FAILED" not in {
            exclusion.reason for exclusion in result.excluded
        }

    def test_shadowed_and_winner_may_share_a_rule_key(self):
        result = gate_rules(
            True,
            payload(
                status="DEGRADED",
                excluded_count=1,
                excluded=[SHADOWED],
            ),
        )

        assert result.executable_items[0].rule_key == (
            result.excluded[0].rule_key
        )
        assert len(result.executable_items) == 1
        assert len(result.excluded) == 1

    def test_unavailable_never_returns_executable_items(self):
        result = gate_rules(
            True,
            payload(
                status="UNAVAILABLE",
                reason="snapshot_hash_mismatch",
                # Java may retain items on an unavailable payload; the
                # gate must still expose none of them as executable.
                items=[ITEM],
            ),
        )

        assert result.enabled is True
        assert result.status is RuleSnapshotStatus.UNAVAILABLE
        assert result.is_unavailable is True
        assert result.unavailable_reason == "snapshot_hash_mismatch"
        assert result.executable_items == ()
        assert result.has_executable_rules is False

    def test_unavailable_exclusions_are_kept_for_reporting(self):
        result = gate_rules(
            True,
            payload(
                status="UNAVAILABLE",
                reason="invalid_snapshot",
                excluded_count=1,
                excluded=[SHADOWED],
                items=[],
            ),
        )

        assert result.excluded[0].reason == "SHADOWED"

    def test_unknown_status_fails_closed(self):
        # model_copy bypasses validation on purpose: the gate itself must
        # still refuse to expose items for an unexpected future status.
        unusual = payload().model_copy(update={"status": "FUTURE_STATUS"})

        result = gate_rules(True, unusual)

        assert result.status == "FUTURE_STATUS"
        assert result.executable_items == ()
        assert result.has_executable_rules is False
