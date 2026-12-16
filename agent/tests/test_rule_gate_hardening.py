"""B1 snapshot gate hardening tests (Phase 12.4-B1, REV 3.2)."""

import pytest
from pydantic import ValidationError

from app.rules.canonical import hash_items
from app.rules.gate import evaluate_rules_gate
from app.rules.models import RuleDetectionType, RulePayload, RuleSpec
from app.rules.result_models import RuleUnavailableReason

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
BUDGET = {
    "rule_key": "PROJ-LONG-005",
    "rule_version": 1,
    "source_rule_set_id": 9,
    "reason": "TOTAL_TEXT_EXCEEDED",
}

TASK_ID = 123
REPOSITORY = "owner/repo"


def payload(*, items=None, excluded=None, **overrides):
    resolved_items = [ITEM] if items is None else items
    resolved_excluded = [] if excluded is None else excluded
    data = {
        "schema_version": 1,
        "snapshot_id": 42,
        "task_id": TASK_ID,
        "repository": REPOSITORY,
        "hash": hash_items(
            [RuleSpec.model_validate(item) for item in resolved_items]
        ),
        "status": "READY",
        "reason": None,
        "excluded_count": len(resolved_excluded),
        "excluded": resolved_excluded,
        "items": resolved_items,
    }
    data.update(overrides)
    return RulePayload.model_validate(data)


def gate(enabled, rules, **context):
    return evaluate_rules_gate(
        enabled,
        rules,
        task_id=context.get("task_id", TASK_ID),
        repository=context.get("repository", REPOSITORY),
    )


class TestFlagAndNullSemantics:
    def test_disabled_and_null_is_not_applicable(self):
        result = gate(False, None)
        assert result.is_not_applicable is True
        assert result.status is None
        assert result.executable_items == ()
        assert result.excluded == ()
        assert result.unavailable_reason is None

    def test_enabled_and_null_is_unavailable_snapshot_missing(self):
        result = gate(True, None)
        assert result.is_unavailable is True
        assert result.unavailable_reason == (
            RuleUnavailableReason.SNAPSHOT_MISSING.value
        )
        assert result.executable_items == ()
        assert result.excluded == ()

    def test_snapshot_wins_over_disabled_flag(self):
        result = gate(False, payload())
        assert result.status is not None
        assert result.status.value == "READY"
        assert [item.rule_key for item in result.executable_items] == [
            "PROJ-AUTH-001"
        ]

    def test_disabled_flag_with_untrusted_snapshot_still_fails_closed(self):
        result = gate(False, payload(hash="0" * 64))
        assert result.is_unavailable is True
        assert result.unavailable_reason == (
            RuleUnavailableReason.SNAPSHOT_HASH_MISMATCH.value
        )
        assert result.executable_items == ()


class TestSchemaAndBinding:
    def test_unsupported_schema_version(self):
        result = gate(True, payload(schema_version=2))
        assert result.unavailable_reason == (
            RuleUnavailableReason.SCHEMA_UNSUPPORTED.value
        )
        assert result.executable_items == ()
        assert result.excluded == ()

    def test_task_mismatch(self):
        result = gate(True, payload(task_id=999))
        assert result.unavailable_reason == (
            RuleUnavailableReason.TASK_MISMATCH.value
        )
        assert result.excluded == ()

    def test_repository_mismatch(self):
        result = gate(True, payload(repository="other/repo"))
        assert result.unavailable_reason == (
            RuleUnavailableReason.REPOSITORY_MISMATCH.value
        )
        assert result.excluded == ()

    def test_missing_context_does_not_fail_binding(self):
        result = evaluate_rules_gate(True, payload())
        assert result.status.value == "READY"

    def test_unparseable_payload_is_invalid_snapshot(self):
        broken = payload()
        raw = broken.model_dump()
        raw["items"] = "not-a-list"
        result = evaluate_rules_gate(
            True, raw, task_id=TASK_ID, repository=REPOSITORY
        )
        assert result.unavailable_reason == (
            RuleUnavailableReason.INVALID_SNAPSHOT.value
        )
        assert result.excluded == ()

    def test_unknown_payload_status_fails_closed(self):
        unusual = payload().model_copy(update={"status": "FUTURE_STATUS"})
        result = gate(True, unusual)
        assert result.is_unavailable is True
        assert result.unavailable_reason == (
            RuleUnavailableReason.INVALID_SNAPSHOT.value
        )
        assert result.executable_items == ()


class TestContentValidation:
    @pytest.mark.parametrize(
        "languages",
        [
            [],
            ["JAVA", "ANY"],
            ["PYTHON", "ANY"],
            ["ANY", "JAVA"],
            ["JAVA", "JAVA"],
            ["ANY", "ANY"],
            ["RUST"],
            ["JAVA", "RUST"],
        ],
    )
    def test_invalid_language_combinations_fail_closed(self, languages):
        result = gate(True, payload(items=[{**ITEM, "languages": languages}]))
        assert result.is_unavailable is True
        assert result.unavailable_reason == (
            RuleUnavailableReason.INVALID_SNAPSHOT.value
        )
        assert result.executable_items == ()

    @pytest.mark.parametrize(
        "languages",
        [["JAVA"], ["PYTHON"], ["ANY"], ["JAVA", "PYTHON"]],
    )
    def test_valid_language_combinations(self, languages):
        result = gate(True, payload(items=[{**ITEM, "languages": languages}]))
        assert result.status.value == "READY"
        assert result.unavailable_reason is None
        assert [item.languages for item in result.executable_items] == [
            languages
        ]

    def test_duplicate_languages_rejected(self):
        result = gate(
            True, payload(items=[{**ITEM, "languages": ["JAVA", "JAVA"]}])
        )
        assert result.is_unavailable is True

    def test_both_java_and_python_allowed(self):
        result = gate(
            True,
            payload(items=[{**ITEM, "languages": ["JAVA", "PYTHON"]}]),
        )
        assert result.status.value == "READY"

    def test_any_is_a_standalone_wildcard(self):
        from app.rules.models import validate_rule_languages

        assert validate_rule_languages(["ANY"]) is True
        assert validate_rule_languages(["ANY", "JAVA"]) is False
        assert validate_rule_languages(["ANY", "PYTHON"]) is False
        assert validate_rule_languages(["JAVA", "PYTHON"]) is True
        assert validate_rule_languages([]) is False

    def test_title_description_instruction_limits(self):
        cases = [
            {"title": ""},
            {"title": "x" * 201},
            {"description": ""},
            {"description": "x" * 2001},
            {"instruction": ""},
            {"instruction": None},
            {"instruction": "x" * 501},
        ]
        for change in cases:
            result = gate(
                True, payload(items=[{**ITEM, **change}])
            )
            assert result.is_unavailable is True, change

    def test_path_globs_limit_and_blank_entries(self):
        too_many = ["**/*.java"] * 11
        result = gate(
            True, payload(items=[{**ITEM, "path_globs": too_many}])
        )
        assert result.is_unavailable is True
        result = gate(
            True, payload(items=[{**ITEM, "path_globs": ["  "]}] )
        )
        assert result.is_unavailable is True

    def test_duplicate_winner_key_rejected(self):
        second = {**ITEM, "rule_key": "PROJ-AUTH-001", "rule_version": 4}
        result = gate(True, payload(items=[ITEM, second]))
        assert result.unavailable_reason == (
            RuleUnavailableReason.INVALID_SNAPSHOT.value
        )

    def test_prompt_with_pattern_is_unsupported(self):
        with_pattern = gate(
            True, payload(items=[{**ITEM, "pattern": "regex"}])
        )
        assert with_pattern.unavailable_reason == (
            RuleUnavailableReason.RULE_TYPE_UNSUPPORTED.value
        )

    def test_valid_pattern_rule_is_accepted(self):
        result = gate(
            True,
            payload(
                items=[
                    {
                        **ITEM,
                        "detection_type": RuleDetectionType.PATTERN.value,
                        "pattern": "execute",
                    }
                ]
            ),
        )
        assert result.status.value == "READY"
        assert result.unavailable_reason is None
        assert len(result.executable_items) == 1
        assert (
            result.executable_items[0].detection_type
            is RuleDetectionType.PATTERN
        )

    @pytest.mark.parametrize(
        "pattern",
        [None, "", "   ", "foo(?=bar)", "a*", "[z-a]"],
    )
    def test_missing_or_invalid_pattern_makes_snapshot_unusable(
        self, pattern
    ):
        result = gate(
            True,
            payload(
                items=[
                    {
                        **ITEM,
                        "detection_type": RuleDetectionType.PATTERN.value,
                        "pattern": pattern,
                    }
                ]
            ),
        )
        assert result.unavailable_reason == (
            RuleUnavailableReason.INVALID_SNAPSHOT.value
        )
        assert result.executable_items == ()
        assert result.excluded == ()


class TestExcludedInvariants:
    def test_shadowed_may_overlap_winner_and_is_preserved(self):
        result = gate(True, payload(excluded=[SHADOWED]))
        assert result.status.value == "READY"
        assert result.executable_items[0].rule_key == (
            result.excluded[0].rule_key
        )
        assert result.excluded[0].reason == "SHADOWED"

    def test_budget_exclusion_does_not_overlap_winner(self):
        result = gate(True, payload(excluded=[BUDGET]))
        assert result.status.value == "READY"
        assert result.excluded[0].reason == "TOTAL_TEXT_EXCEEDED"

    def test_non_shadowed_overlap_with_winner_rejected(self):
        overlapping = {
            "rule_key": "PROJ-AUTH-001",
            "rule_version": 1,
            "source_rule_set_id": 9,
            "reason": "INVALID_RULE",
        }
        result = gate(True, payload(excluded=[overlapping]))
        assert result.unavailable_reason == (
            RuleUnavailableReason.INVALID_SNAPSHOT.value
        )

    def test_duplicate_triple_rejected(self):
        result = gate(True, payload(excluded=[SHADOWED, SHADOWED]))
        assert result.unavailable_reason == (
            RuleUnavailableReason.INVALID_SNAPSHOT.value
        )

    def test_unknown_exclusion_reason_rejected(self):
        result = gate(
            True,
            payload(excluded=[{**SHADOWED, "reason": "FAILED"}]),
        )
        assert result.unavailable_reason == (
            RuleUnavailableReason.INVALID_SNAPSHOT.value
        )

    def test_shadowed_without_winner_and_without_other_exclusion_rejected(self):
        lone = {
            "rule_key": "GLOBAL-SEC-001",
            "rule_version": 1,
            "source_rule_set_id": 5,
            "reason": "SHADOWED",
        }
        result = gate(True, payload(excluded=[lone]))
        assert result.is_unavailable is True

    def test_excluded_count_mismatch_rejected(self):
        result = gate(True, payload(excluded=[SHADOWED], excluded_count=2))
        assert result.unavailable_reason == (
            RuleUnavailableReason.INVALID_SNAPSHOT.value
        )

    def test_degraded_preserves_excluded_semantics(self):
        result = gate(
            True,
            payload(
                status="DEGRADED",
                excluded=[BUDGET, SHADOWED],
            ),
        )
        assert result.status.value == "DEGRADED"
        assert {item.reason for item in result.excluded} == {
            "TOTAL_TEXT_EXCEEDED",
            "SHADOWED",
        }


class TestHashAndUnavailableView:
    def test_hash_mismatch_with_parseable_payload_clears_excluded(self):
        result = gate(True, payload(hash="0" * 64, excluded=[SHADOWED]))
        assert result.is_unavailable is True
        assert result.unavailable_reason == (
            RuleUnavailableReason.SNAPSHOT_HASH_MISMATCH.value
        )
        assert result.executable_items == ()
        assert result.excluded == ()

    def test_unavailable_payload_keeps_finite_reason_but_clears_excluded(self):
        result = gate(
            True,
            payload(
                status="UNAVAILABLE",
                reason="task_mismatch",
                excluded=[SHADOWED],
                items=[ITEM],
            ),
        )
        assert result.is_unavailable is True
        assert result.unavailable_reason == "task_mismatch"
        assert result.executable_items == ()
        assert result.excluded == ()

    def test_unavailable_with_unknown_reason_falls_back(self):
        result = gate(
            True, payload(status="UNAVAILABLE", reason="anything")
        )
        assert result.unavailable_reason == (
            RuleUnavailableReason.INVALID_SNAPSHOT.value
        )

    @pytest.mark.parametrize(
        "reason",
        [item.value for item in RuleUnavailableReason],
    )
    def test_every_unavailable_reason_has_empty_view(self, reason):
        result = gate(
            True,
            payload(status="UNAVAILABLE", reason=reason, excluded=[SHADOWED]),
        )
        assert result.is_unavailable is True
        assert result.unavailable_reason == reason
        assert result.executable_items == ()
        assert result.excluded == ()

    def test_valid_hash_uses_shared_canonicalizer(self):
        result = gate(True, payload())
        assert result.status.value == "READY"
        assert result.unavailable_reason is None
        assert result.snapshot_id == 42

    def test_invalid_item_type_raises_at_model_validation(self):
        with pytest.raises(ValidationError):
            payload(items=[{"rule_key": "bad key"}])

    def test_degraded_hash_mismatch_is_unavailable(self):
        result = gate(
            True, payload(status="DEGRADED", hash="f" * 64)
        )
        assert result.is_unavailable is True
        assert result.executable_items == ()
