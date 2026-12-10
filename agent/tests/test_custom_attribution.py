"""Phase 12.5-C: server-side CUSTOM attribution and finding guard."""

import pytest

from app.rules.attribution import attribute_findings
from app.rules.gate import evaluate_rules_gate
from app.schemas.code_context import CodeContext, FileContext, FileDiff
from app.schemas.review import Category, ReviewFinding, RuleSource, Severity
from tests.rule_execution_helpers import make_payload, make_rule

TASK_ID = 123
REPOSITORY = "owner/repo"
PATH = "src/Main.java"

EXCLUDED = (
    {
        "rule_key": "PROJ-AUTH-001",
        "rule_version": 2,
        "source_rule_set_id": 5,
        "reason": "SHADOWED",
    },
    {
        "rule_key": "PROJ-BAD-006",
        "rule_version": 1,
        "source_rule_set_id": 5,
        "reason": "INVALID_RULE",
    },
    {
        "rule_key": "PROJ-LONG-005",
        "rule_version": 1,
        "source_rule_set_id": 5,
        "reason": "TOTAL_TEXT_EXCEEDED",
    },
)


def make_gate(items=None, excluded=(), status="READY"):
    items = items if items is not None else [make_rule()]
    return evaluate_rules_gate(
        True,
        make_payload(
            items,
            excluded=list(excluded),
            status=status,
            task_id=TASK_ID,
            repository=REPOSITORY,
        ),
        task_id=TASK_ID,
        repository=REPOSITORY,
    )


def make_context(paths=(PATH,), lines=20):
    files = []
    for path in paths:
        file_context = FileContext(file_diff=FileDiff(path=path))
        file_context.line_count = lines
        files.append(file_context)
    return CodeContext(
        repository=REPOSITORY, pr_number=1, files=files
    )


def finding(rule_id="PROJ-AUTH-001", **overrides):
    data = {
        "category": Category.SECURITY,
        "severity": Severity.LOW,
        "confidence": 0.73,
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


def accepted(result):
    return [decision.finding for decision in result.accepted]


class TestIncludedAttribution:
    def test_included_rule_becomes_custom_with_snapshot_values(self):
        result = attribute_findings([finding()], make_gate(), make_context())
        item = accepted(result)[0]
        assert item.rule_source is RuleSource.CUSTOM
        assert item.rule_version == 3
        assert item.severity is Severity.HIGH
        assert item.confidence == 0.73
        assert item.title == "Model title"
        assert result.custom_counts == {("PROJ-AUTH-001", 3): 1}

    def test_model_severity_is_overridden(self):
        result = attribute_findings(
            [finding(severity=Severity.CRITICAL)], make_gate(), make_context()
        )
        assert accepted(result)[0].severity is Severity.HIGH

    def test_model_version_is_overridden(self):
        result = attribute_findings(
            [
                finding(
                    rule_source=RuleSource.CUSTOM,
                    rule_version=99,
                )
            ],
            make_gate(),
            make_context(),
        )
        assert accepted(result)[0].rule_version == 3

    def test_forged_source_on_unknown_key_is_downgraded(self):
        result = attribute_findings(
            [
                finding(
                    rule_id="CWE-89",
                    rule_source=RuleSource.CUSTOM,
                    rule_version=99,
                )
            ],
            make_gate(),
            make_context(),
        )
        item = accepted(result)[0]
        assert item.rule_source is RuleSource.AI
        assert item.rule_version is None

    def test_multiple_rules_and_finding_counts(self):
        second = make_rule(
            rule_key="PROJ-LOG-002",
            severity=Severity.LOW,
        )
        gate = make_gate([make_rule(), second])
        result = attribute_findings(
            [
                finding(),
                finding(start_line=11, end_line=11),
                finding(rule_id="PROJ-LOG-002", start_line=12, end_line=12),
            ],
            gate,
            make_context(),
        )
        assert result.custom_counts == {
            ("PROJ-AUTH-001", 3): 2,
            ("PROJ-LOG-002", 3): 1,
        }

    def test_rule_order_does_not_change_attribution(self):
        first = make_rule(rule_key="AAA-001")
        second = make_rule(rule_key="ZZZ-001")
        findings = [
            finding(rule_id="AAA-001"),
            finding(rule_id="ZZZ-001", start_line=11, end_line=11),
        ]
        one = attribute_findings(findings, make_gate([first, second]), make_context())
        two = attribute_findings(findings, make_gate([second, first]), make_context())
        assert one.custom_counts == two.custom_counts
        assert [item.rule_id for item in accepted(one)] == [
            item.rule_id for item in accepted(two)
        ]


class TestExcludedAndUnknown:
    @pytest.mark.parametrize(
        "rule_id", ["PROJ-BAD-006", "PROJ-LONG-005"]
    )
    def test_excluded_key_is_discarded(self, rule_id):
        result = attribute_findings(
            [finding(rule_id=rule_id)],
            make_gate(items=[], excluded=EXCLUDED[1:]),
            make_context(),
        )
        assert len(result.rejected) == 1
        assert result.rejected[0].code == "snapshot_key_reserved"
        assert result.custom_counts == {}

    def test_shadowed_key_with_winner_is_a_legitimate_custom_rule(self):
        result = attribute_findings(
            [finding(rule_id="PROJ-AUTH-001")],
            make_gate(excluded=EXCLUDED),
            make_context(),
        )
        assert len(result.accepted) == 1
        assert accepted(result)[0].rule_source is RuleSource.CUSTOM

    def test_unknown_key_is_kept_as_ordinary_ai_finding(self):
        result = attribute_findings(
            [finding(rule_id="CWE-89")], make_gate(), make_context()
        )
        item = accepted(result)[0]
        assert item.rule_id == "CWE-89"
        assert item.rule_source is None
        assert item.rule_version is None
        assert result.custom_counts == {}

    @pytest.mark.parametrize(
        "source", [RuleSource.AI, RuleSource.STATIC]
    )
    def test_historical_sources_are_preserved(self, source):
        result = attribute_findings(
            [finding(rule_id="CWE-89", rule_source=source)],
            make_gate(),
            make_context(),
        )
        assert accepted(result)[0].rule_source is source


class TestGuardAndCompatibility:
    def test_path_outside_pr_context_is_rejected(self):
        result = attribute_findings(
            [finding(file_path="/etc/passwd")], make_gate(), make_context()
        )
        assert result.rejected[0].code == "finding_guard_rejected"

    def test_path_not_in_changed_files_is_rejected(self):
        result = attribute_findings(
            [finding(file_path="src/Other.java")], make_gate(), make_context()
        )
        assert result.rejected[0].code == "finding_guard_rejected"

    def test_line_out_of_range_is_rejected(self):
        result = attribute_findings(
            [finding(start_line=21, end_line=21)], make_gate(), make_context()
        )
        assert result.rejected[0].code == "finding_guard_rejected"

    def test_duplicate_finding_is_dropped(self):
        result = attribute_findings(
            [finding(), finding()], make_gate(), make_context()
        )
        assert len(result.accepted) == 1
        assert result.rejected[0].code == "duplicate_finding"

    def test_no_context_preserves_historical_findings(self):
        result = attribute_findings([finding()], make_gate(), None)
        assert len(result.accepted) == 1

    def test_historical_json_omits_null_attribution(self):
        item = accepted(
            attribute_findings(
                [finding(rule_id="CWE-89")], make_gate(), make_context()
            )
        )[0]
        dumped = item.model_dump(mode="json")
        assert "rule_source" not in dumped
        assert "rule_version" not in dumped

    def test_unavailable_snapshot_produces_no_custom_finding(self):
        from app.rules.gate import evaluate_rules_gate

        gate = evaluate_rules_gate(True, None, task_id=TASK_ID, repository=REPOSITORY)
        result = attribute_findings(
            [finding(), finding(rule_id="CWE-89")], gate, make_context()
        )
        assert len(result.accepted) == 2
        assert all(
            item.rule_source is not RuleSource.CUSTOM
            for item in accepted(result)
        )
        assert result.custom_counts == {}
