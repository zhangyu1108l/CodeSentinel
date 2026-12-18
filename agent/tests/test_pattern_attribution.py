"""Phase 13.0-D: executed-rule and candidate-overlap attribution guards."""

from __future__ import annotations

import pytest

from app.rules.attribution import attribute_findings
from app.rules.gate import evaluate_rules_gate
from app.rules.pattern import PatternCandidate
from app.schemas.code_context import CodeContext, FileContext, FileDiff
from app.schemas.review import (
    Category,
    ReviewFinding,
    RuleSource,
    Severity,
)
from tests.rule_execution_helpers import make_payload, make_rule

TASK_ID = 123
REPOSITORY = "owner/repo"
PATH = "src/Main.java"


def pattern_rule(**overrides):
    data = {
        "rule_key": "PROJ-PATTERN-001",
        "rule_version": 2,
        "category": Category.SECURITY,
        "severity": Severity.HIGH,
        "detection_type": "PATTERN",
        "pattern": "TODO",
        "title": "TODO marker",
        "instruction": "Flag TODO markers in changed lines.",
    }
    data.update(overrides)
    return make_rule(**data)


def prompt_rule(**overrides):
    data = {
        "rule_key": "PROJ-PROMPT-001",
        "rule_version": 4,
        "category": Category.QUALITY,
        "severity": Severity.MEDIUM,
        "title": "Authorization",
        "instruction": "Flag handlers without authorization.",
    }
    data.update(overrides)
    return make_rule(**data)


def make_gate(items, excluded=()):
    return evaluate_rules_gate(
        True,
        make_payload(
            items,
            excluded=list(excluded),
            task_id=TASK_ID,
            repository=REPOSITORY,
        ),
        task_id=TASK_ID,
        repository=REPOSITORY,
    )


def make_context(paths=(PATH,), lines=30):
    files = []
    for path in paths:
        file_context = FileContext(file_diff=FileDiff(path=path))
        file_context.line_count = lines
        files.append(file_context)
    return CodeContext(repository=REPOSITORY, pr_number=1, files=files)


def finding(rule_id="PROJ-PATTERN-001", **overrides):
    data = {
        "category": Category.BUG,
        "severity": Severity.LOW,
        "confidence": 0.8,
        "rule_id": rule_id,
        "title": "Model title",
        "file_path": PATH,
        "start_line": 10,
        "end_line": 10,
        "description": "description",
        "reason": "reason",
        "suggestion": "suggestion",
        "references": [],
    }
    data.update(overrides)
    return ReviewFinding.model_validate(data)


def candidates(rule, *lines, path=PATH):
    return tuple(
        PatternCandidate(rule.rule_key, rule.rule_version, path, line)
        for line in lines
    )


def accepted(result):
    return [decision.finding for decision in result.accepted]


class TestPatternAttribution:
    def test_overlapping_candidate_is_attributed_with_snapshot_metadata(self):
        rule = pattern_rule()
        result = attribute_findings(
            [finding(rule.rule_key)],
            make_gate([rule]),
            make_context(),
            executed_keys={(rule.rule_key, rule.rule_version)},
            pattern_candidates={
                (rule.rule_key, rule.rule_version): candidates(rule, 10)
            },
        )
        item = accepted(result)[0]
        assert item.rule_source is RuleSource.CUSTOM
        assert item.rule_version == rule.rule_version
        assert item.severity is Severity.HIGH
        assert item.category is Category.SECURITY
        assert item.confidence == 0.8
        assert result.custom_counts == {
            (rule.rule_key, rule.rule_version): 1
        }

    def test_candidate_must_fall_inside_the_finding_range(self):
        rule = pattern_rule()
        result = attribute_findings(
            [finding(rule.rule_key, start_line=1, end_line=9)],
            make_gate([rule]),
            make_context(),
            executed_keys={(rule.rule_key, rule.rule_version)},
            pattern_candidates={
                (rule.rule_key, rule.rule_version): candidates(rule, 10)
            },
        )
        assert result.rejected[0].code == "pattern_candidate_mismatch"
        assert result.custom_counts == {}

    def test_candidate_file_must_match_exactly(self):
        rule = pattern_rule()
        result = attribute_findings(
            [finding(rule.rule_key)],
            make_gate([rule]),
            make_context(paths=(PATH, "src/Other.java")),
            executed_keys={(rule.rule_key, rule.rule_version)},
            pattern_candidates={
                (rule.rule_key, rule.rule_version): candidates(
                    rule, 10, path="src/Other.java"
                )
            },
        )
        assert result.rejected[0].code == "pattern_candidate_mismatch"

    def test_missing_candidate_mapping_fails_closed(self):
        rule = pattern_rule()
        result = attribute_findings(
            [finding(rule.rule_key)],
            make_gate([rule]),
            make_context(),
            executed_keys={(rule.rule_key, rule.rule_version)},
        )
        assert result.rejected[0].code == "pattern_candidate_mismatch"

    def test_candidate_from_another_rule_does_not_match(self):
        rule = pattern_rule()
        other = pattern_rule(
            rule_key="PROJ-OTHER-001", pattern="FIXME"
        )
        result = attribute_findings(
            [finding(rule.rule_key)],
            make_gate([rule, other]),
            make_context(),
            executed_keys={
                (rule.rule_key, rule.rule_version),
                (other.rule_key, other.rule_version),
            },
            pattern_candidates={
                (other.rule_key, other.rule_version): candidates(other, 10)
            },
        )
        assert result.rejected[0].code == "pattern_candidate_mismatch"

    def test_model_category_is_overridden_for_pattern(self):
        rule = pattern_rule(category=Category.SECURITY)
        result = attribute_findings(
            [finding(rule.rule_key, category=Category.PERFORMANCE)],
            make_gate([rule]),
            make_context(),
            executed_keys={(rule.rule_key, rule.rule_version)},
            pattern_candidates={
                (rule.rule_key, rule.rule_version): candidates(rule, 10)
            },
        )
        assert accepted(result)[0].category is Category.SECURITY

    def test_forged_source_and_version_are_overridden(self):
        rule = pattern_rule()
        result = attribute_findings(
            [
                finding(
                    rule.rule_key,
                    rule_source=RuleSource.CUSTOM,
                    rule_version=99,
                    severity=Severity.CRITICAL,
                )
            ],
            make_gate([rule]),
            make_context(),
            executed_keys={(rule.rule_key, rule.rule_version)},
            pattern_candidates={
                (rule.rule_key, rule.rule_version): candidates(rule, 10)
            },
        )
        item = accepted(result)[0]
        assert item.rule_source is RuleSource.CUSTOM
        assert item.rule_version == rule.rule_version
        assert item.severity is Severity.HIGH

    def test_not_executed_pattern_is_rejected_not_downgraded(self):
        rule = pattern_rule()
        result = attribute_findings(
            [finding(rule.rule_key)],
            make_gate([rule]),
            make_context(),
            executed_keys=frozenset(),
            pattern_candidates={
                (rule.rule_key, rule.rule_version): candidates(rule, 10)
            },
        )
        assert result.rejected[0].code == "rule_not_executed"
        assert accepted(result) == []

    def test_duplicate_candidate_evidence_is_still_one_finding(self):
        rule = pattern_rule()
        result = attribute_findings(
            [finding(rule.rule_key), finding(rule.rule_key)],
            make_gate([rule]),
            make_context(),
            executed_keys={(rule.rule_key, rule.rule_version)},
            pattern_candidates={
                (rule.rule_key, rule.rule_version): candidates(rule, 10)
            },
        )
        assert len(accepted(result)) == 1
        assert result.rejected[0].code == "duplicate_finding"


class TestExecutedKeysForPrompt:
    def test_checked_prompt_rule_keeps_phase_12_category(self):
        rule = prompt_rule(category=Category.QUALITY)
        result = attribute_findings(
            [finding(rule.rule_key, category=Category.BUG)],
            make_gate([rule]),
            make_context(),
            executed_keys={(rule.rule_key, rule.rule_version)},
        )
        item = accepted(result)[0]
        assert item.rule_source is RuleSource.CUSTOM
        assert item.severity is Severity.MEDIUM
        assert item.category is Category.BUG

    def test_skipped_prompt_rule_cannot_receive_a_custom_finding(self):
        rule = prompt_rule()
        result = attribute_findings(
            [finding(rule.rule_key)],
            make_gate([rule]),
            make_context(),
            executed_keys=frozenset(),
        )
        assert result.rejected[0].code == "rule_not_executed"
        assert result.rejected[0].finding is None

    def test_legacy_call_without_executed_keys_keeps_old_behaviour(self):
        rule = prompt_rule()
        result = attribute_findings(
            [finding(rule.rule_key)], make_gate([rule]), make_context()
        )
        assert accepted(result)[0].rule_source is RuleSource.CUSTOM


class TestReservedAndUnknown:
    def test_custom_claim_on_excluded_key_is_rejected(self):
        excluded = {
            "rule_key": "PROJ-BAD-006",
            "rule_version": 1,
            "source_rule_set_id": 5,
            "reason": "INVALID_RULE",
        }
        result = attribute_findings(
            [
                finding(
                    "PROJ-BAD-006",
                    rule_source=RuleSource.CUSTOM,
                    rule_version=1,
                )
            ],
            make_gate([], excluded=[excluded]),
            make_context(),
            executed_keys=frozenset(),
        )
        assert result.rejected[0].code == "custom_not_included"

    def test_non_custom_on_excluded_key_is_reserved(self):
        excluded = {
            "rule_key": "PROJ-BAD-006",
            "rule_version": 1,
            "source_rule_set_id": 5,
            "reason": "INVALID_RULE",
        }
        result = attribute_findings(
            [finding("PROJ-BAD-006")],
            make_gate([], excluded=[excluded]),
            make_context(),
            executed_keys=frozenset(),
        )
        assert result.rejected[0].code == "snapshot_key_reserved"

    def test_unknown_custom_claim_is_still_downgraded_to_ai(self):
        result = attribute_findings(
            [
                finding(
                    "CWE-89",
                    rule_source=RuleSource.CUSTOM,
                    rule_version=7,
                )
            ],
            make_gate([]),
            make_context(),
            executed_keys=frozenset(),
        )
        item = accepted(result)[0]
        assert item.rule_source is RuleSource.AI
        assert item.rule_version is None

    def test_ordinary_ai_finding_is_untouched(self):
        result = attribute_findings(
            [finding("AI-UNKNOWN-001", rule_source=RuleSource.AI)],
            make_gate([]),
            make_context(),
            executed_keys=frozenset(),
            pattern_candidates={},
        )
        item = accepted(result)[0]
        assert item.rule_source is RuleSource.AI
        assert item.severity is Severity.LOW


class TestUnknownKeyContract:
    """Phase 13.0-D audit: unknown-key CUSTOM is sanitized, never trusted.

    Phase 12 D6 / §10.5 derive the source from the frozen snapshot: a key
    that hits no snapshot item may only survive as an ordinary AI finding.
    Phase 13 §8.5 rejects CUSTOM claims only for keys that are present in
    the snapshot (included-not-executed, candidate mismatch, excluded).
    """

    def test_unknown_key_custom_claim_is_sanitized_to_ai(self):
        included = prompt_rule()
        result = attribute_findings(
            [
                finding(
                    "CWE-89",
                    rule_source=RuleSource.CUSTOM,
                    rule_version=7,
                    severity=Severity.CRITICAL,
                )
            ],
            make_gate([included]),
            make_context(),
            executed_keys={(included.rule_key, included.rule_version)},
        )
        decision = result.accepted[0]
        assert decision.code == "AI"
        assert decision.finding.rule_source is RuleSource.AI
        assert decision.finding.rule_version is None
        # The model severity belongs to the ordinary AI finding; the
        # included rule's HIGH severity was never borrowed.
        assert decision.finding.severity is Severity.CRITICAL
        assert result.custom_counts == {}

    def test_unknown_key_cannot_borrow_an_executed_rule_by_prefix(self):
        included = pattern_rule()
        result = attribute_findings(
            [
                finding(
                    f"{included.rule_key}-EXTRA",
                    rule_source=RuleSource.CUSTOM,
                    rule_version=included.rule_version,
                )
            ],
            make_gate([included]),
            make_context(),
            executed_keys={(included.rule_key, included.rule_version)},
            pattern_candidates={
                (included.rule_key, included.rule_version): candidates(
                    included, 10
                )
            },
        )
        assert result.accepted[0].code == "AI"
        assert result.accepted[0].finding.rule_source is RuleSource.AI
        assert result.custom_counts == {}

    def test_unexecuted_included_rule_is_rejected_not_downgraded(self):
        rule = prompt_rule()
        result = attribute_findings(
            [
                finding(
                    rule.rule_key,
                    rule_source=RuleSource.CUSTOM,
                    rule_version=rule.rule_version,
                )
            ],
            make_gate([rule]),
            make_context(),
            executed_keys=frozenset(),
        )
        assert result.rejected[0].code == "rule_not_executed"
        assert result.rejected[0].finding is None
        assert result.custom_counts == {}

    def test_forged_version_on_included_rule_is_overwritten(self):
        rule = pattern_rule()
        result = attribute_findings(
            [
                finding(
                    rule.rule_key,
                    rule_source=RuleSource.CUSTOM,
                    rule_version=999,
                )
            ],
            make_gate([rule]),
            make_context(),
            executed_keys={(rule.rule_key, rule.rule_version)},
            pattern_candidates={
                (rule.rule_key, rule.rule_version): candidates(rule, 10)
            },
        )
        item = accepted(result)[0]
        assert item.rule_version == rule.rule_version
        assert result.custom_counts == {
            (rule.rule_key, rule.rule_version): 1
        }

    def test_candidate_non_overlap_is_rejected_not_downgraded(self):
        rule = pattern_rule()
        result = attribute_findings(
            [
                finding(
                    rule.rule_key,
                    rule_source=RuleSource.CUSTOM,
                    rule_version=rule.rule_version,
                    start_line=1,
                    end_line=1,
                )
            ],
            make_gate([rule]),
            make_context(),
            executed_keys={(rule.rule_key, rule.rule_version)},
            pattern_candidates={
                (rule.rule_key, rule.rule_version): candidates(rule, 10)
            },
        )
        assert result.rejected[0].code == "pattern_candidate_mismatch"
        assert result.rejected[0].finding is None
        assert result.custom_counts == {}


@pytest.mark.parametrize(
    "start,end",
    [(10, 10), (9, 10), (10, 11), (1, 30)],
)
def test_candidate_overlap_accepts_any_range_covering_the_line(start, end):
    rule = pattern_rule()
    result = attribute_findings(
        [finding(rule.rule_key, start_line=start, end_line=end)],
        make_gate([rule]),
        make_context(),
        executed_keys={(rule.rule_key, rule.rule_version)},
        pattern_candidates={
            (rule.rule_key, rule.rule_version): candidates(rule, 10)
        },
    )
    assert len(accepted(result)) == 1
