"""Python finding attribution contract tests (Phase 12.4-C4 / REV 3.2 D6).

Pure guard tests: no rules are executed, no prompt is built and no
production service is touched. The Java side applies the same key rules.
"""

import pytest

from app.rules.attribution import validate_finding_sources
from app.rules.canonical import hash_items
from app.rules.gate import RuleGateResult, evaluate_rules_gate
from app.rules.models import RulePayload
from app.schemas.review import ReviewFinding
from tests.test_review_schemas import make_finding

TASK_ID = 123
REPOSITORY = "owner/repo"

ITEM = {
    "rule_key": "PROJ-AUTH-001",
    "rule_version": 3,
    "category": "SECURITY",
    "severity": "HIGH",
    "languages": ["JAVA"],
    "path_globs": [],
    "detection_type": "PROMPT",
    "title": "Authorization required",
    "description": "Controllers must authorize.",
    "instruction": "Flag unauthorized handlers.",
    "pattern": None,
    "references": [],
}
SHADOWED = {
    "rule_key": "PROJ-AUTH-001",
    "rule_version": 2,
    "source_rule_set_id": 5,
    "reason": "SHADOWED",
}
INVALID = {
    "rule_key": "PROJ-BAD-006",
    "rule_version": 1,
    "source_rule_set_id": 5,
    "reason": "INVALID_RULE",
}
BUDGET = {
    "rule_key": "PROJ-LONG-005",
    "rule_version": 1,
    "source_rule_set_id": 5,
    "reason": "TOTAL_TEXT_EXCEEDED",
}


def gate(items=(ITEM,), excluded=()):
    from app.rules.models import RuleSpec

    specs = [RuleSpec.model_validate(item) for item in items]
    payload = RulePayload.model_validate(
        {
            "schema_version": 1,
            "snapshot_id": 42,
            "task_id": TASK_ID,
            "repository": REPOSITORY,
            "hash": hash_items(specs),
            "status": "DEGRADED" if excluded else "READY",
            "reason": None,
            "excluded_count": len(excluded),
            "excluded": list(excluded),
            "items": list(items),
        }
    )
    result = evaluate_rules_gate(True, payload, task_id=TASK_ID,
                                 repository=REPOSITORY)
    assert result.status is not None
    return result


def finding(rule_id, source=None, version=None):
    return ReviewFinding(**make_finding(rule_source=source,
                                        rule_version=version,
                                        rule_id=rule_id))


class TestFindingAttribution:
    def test_custom_matches_included_key_and_version(self):
        result = validate_finding_sources(
            [finding("PROJ-AUTH-001", "CUSTOM", 3)], gate())
        assert len(result.accepted) == 1
        assert result.accepted[0].code == "CUSTOM"

    def test_custom_with_wrong_version_is_rejected(self):
        result = validate_finding_sources(
            [finding("PROJ-AUTH-001", "CUSTOM", 2)], gate())
        assert len(result.rejected) == 1
        assert result.rejected[0].code == "custom_not_included"

    def test_custom_on_excluded_only_key_is_rejected(self):
        result = validate_finding_sources(
            [finding("PROJ-BAD-006", "CUSTOM", 1)],
            gate(items=(), excluded=(INVALID,)))
        assert len(result.rejected) == 1
        assert result.rejected[0].code == "custom_not_included"

    @pytest.mark.parametrize("source", ["AI", "STATIC"])
    @pytest.mark.parametrize("excluded", [SHADOWED, INVALID, BUDGET])
    def test_non_custom_on_any_snapshot_key_is_rejected(self, source,
                                                        excluded):
        result = validate_finding_sources(
            [finding("PROJ-AUTH-001", source)],
            gate(excluded=(excluded,)))
        assert len(result.rejected) == 1
        assert result.rejected[0].code == "snapshot_key_reserved"

    def test_null_source_on_included_key_is_rejected(self):
        result = validate_finding_sources(
            [finding("PROJ-AUTH-001", None, None)], gate())
        assert len(result.rejected) == 1
        assert result.rejected[0].code == "snapshot_key_reserved"

    def test_null_source_on_excluded_key_is_rejected(self):
        result = validate_finding_sources(
            [finding("PROJ-LONG-005", None, None)],
            gate(items=(), excluded=(BUDGET,)))
        assert len(result.rejected) == 1

    def test_historical_finding_with_unknown_key_is_accepted(self):
        result = validate_finding_sources(
            [finding("CWE-89", None, None)], gate())
        assert len(result.accepted) == 1
        assert result.accepted[0].code == "AI"

    def test_custom_on_unknown_key_is_rejected_by_the_wire_guard(self):
        # The production attributor sanitizes such a claim to AI (Phase 12
        # §10.5). The Java-equivalent wire guard never accepts an
        # unsanitized CUSTOM claim for a key absent from the snapshot.
        result = validate_finding_sources(
            [finding("CWE-89", "CUSTOM", 1)], gate())
        assert len(result.rejected) == 1
        assert result.rejected[0].code == "custom_not_included"

    def test_ai_finding_with_unknown_key_is_accepted(self):
        result = validate_finding_sources(
            [finding("CWE-89", "AI", None)], gate())
        assert len(result.accepted) == 1
        assert result.accepted[0].code == "AI"

    def test_unavailable_snapshot_rejects_custom_but_allows_unknown_ai(self):
        unavailable = RuleGateResult(
            enabled=True,
            status=None,
            unavailable_reason="snapshot_hash_mismatch",
        )
        result = validate_finding_sources(
            [finding("PROJ-AUTH-001", "CUSTOM", 3),
             finding("CWE-89", "AI", None)], unavailable)
        assert len(result.rejected) == 1
        assert len(result.accepted) == 1
