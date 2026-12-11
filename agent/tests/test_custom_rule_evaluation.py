"""Phase 12.6-D custom-rule evaluation tests.

The shipped corpus is the human annotation: no test calls a real model or
the network. ``run_case`` still drives the real Phase 12.5 pipeline with
a fixed in-memory LLM so the metrics exercise gate, applicability,
rendering, attribution and result building.
"""

from __future__ import annotations

import json
import shutil

import pytest
from pydantic import ValidationError

from app.evaluation.custom_rules import (
    CustomRuleEvalCase,
    CustomRuleEvalReport,
    THRESHOLDS,
    aggregate_outcomes,
    default_custom_cases_root,
    evaluate_cases,
    load_custom_rule_cases,
    main,
    run_case,
)
from app.evaluation.models import EvalLanguage


@pytest.fixture(scope="module")
def shipped_cases():
    return load_custom_rule_cases()


@pytest.fixture(scope="module")
def shipped_outcomes(shipped_cases):
    return [run_case(case) for case in shipped_cases]


def case_by_id(cases, case_id):
    matches = [case for case in cases if case.case_id == case_id]
    assert len(matches) == 1
    return matches[0]


class TestCorpus:
    def test_shipped_corpus_is_complete(self, shipped_cases):
        assert len(shipped_cases) == 38
        languages = [case.language for case in shipped_cases]
        assert languages.count(EvalLanguage.JAVA) == 19
        assert languages.count(EvalLanguage.PYTHON) == 19
        assert sum(1 for case in shipped_cases if case.negative) == 12
        assert sum(1 for case in shipped_cases if not case.negative) == 26
        assert sum(
            len(case.expected_findings) for case in shipped_cases
        ) == 28
        assert len({case.case_id for case in shipped_cases}) == 38

    def test_every_case_freezes_a_prompt_rule_and_annotation(
        self, shipped_cases
    ):
        for case in shipped_cases:
            assert case.rules
            assert all(
                rule.detection_type.value == "PROMPT"
                for rule in case.rules
            )
            rule_keys = {rule.rule_key for rule in case.rules}
            for expected in case.expected_findings:
                assert expected.rule_id in rule_keys
                rule = next(
                    rule
                    for rule in case.rules
                    if rule.rule_key == expected.rule_id
                )
                assert expected.category is rule.category
                assert expected.severity is rule.severity

    def test_default_root_points_at_the_custom_corpus(self):
        root = default_custom_cases_root()
        assert root.name == "custom-rules"
        assert (root / "java").is_dir()
        assert (root / "python").is_dir()


class TestSchema:
    def test_negative_case_rejects_expected_findings(self, shipped_cases):
        negative = next(case for case in shipped_cases if case.negative)
        positive = next(
            case for case in shipped_cases if not case.negative
        )
        data = negative.model_dump(mode="json")
        data["expected_findings"] = [
            item.model_dump(mode="json")
            for item in positive.expected_findings
        ]
        data["negative"] = True

        with pytest.raises(ValidationError, match="negative cases"):
            CustomRuleEvalCase.model_validate(data)

    def test_positive_case_rejects_empty_expected(self, shipped_cases):
        positive = next(
            case for case in shipped_cases if not case.negative
        )
        data = positive.model_dump(mode="json")
        data["expected_findings"] = []

        with pytest.raises(ValidationError, match="positive cases"):
            CustomRuleEvalCase.model_validate(data)

    def test_expected_severity_must_match_the_rule(self, shipped_cases):
        positive = next(
            case for case in shipped_cases if not case.negative
        )
        data = positive.model_dump(mode="json")
        data["expected_findings"][0]["severity"] = "INFO"

        with pytest.raises(ValidationError, match="severity"):
            CustomRuleEvalCase.model_validate(data)

    def test_expected_rule_must_be_applicable(self, shipped_cases):
        conflict = case_by_id(shipped_cases, "custom-java-015")
        data = conflict.model_dump(mode="json")
        data["negative"] = False
        data["expected_findings"] = [
            {
                "rule_id": "CS-SEC-PY-LANG-001",
                "category": "SECURITY",
                "severity": "HIGH",
                "file_path": data["source"]["file_path"],
                "start_line": 1,
                "end_line": 1,
                "description": "intentionally impossible",
            }
        ]

        with pytest.raises(ValidationError, match="not applicable"):
            CustomRuleEvalCase.model_validate(data)

    def test_duplicate_rule_keys_are_rejected(self, shipped_cases):
        positive = next(
            case for case in shipped_cases if not case.negative
        )
        data = positive.model_dump(mode="json")
        data["rules"].append(data["rules"][0])

        with pytest.raises(ValidationError, match="unique"):
            CustomRuleEvalCase.model_validate(data)

    def test_expected_line_beyond_the_source_is_rejected(
        self, shipped_cases
    ):
        positive = next(
            case for case in shipped_cases if not case.negative
        )
        data = positive.model_dump(mode="json")
        data["expected_findings"][0]["end_line"] = 999

        with pytest.raises(ValidationError, match="exceeds"):
            CustomRuleEvalCase.model_validate(data)


class TestLoader:
    def test_duplicate_case_ids_are_rejected(self, tmp_path):
        source = default_custom_cases_root() / "java" / (
            "custom-java-001.json"
        )
        first = tmp_path / "a"
        second = tmp_path / "b"
        first.mkdir()
        second.mkdir()
        shutil.copy(source, first / "one.json")
        shutil.copy(source, second / "two.json")

        with pytest.raises(ValueError, match="duplicate custom-rule"):
            load_custom_rule_cases(tmp_path)

    def test_invalid_case_reports_its_path(self, tmp_path):
        path = tmp_path / "bad.json"
        path.write_text("{not json", encoding="utf-8")

        with pytest.raises(ValueError, match="bad.json"):
            load_custom_rule_cases(tmp_path)

    def test_missing_directory_is_rejected(self, tmp_path):
        with pytest.raises(ValueError, match="not found"):
            load_custom_rule_cases(tmp_path / "missing")


class TestExecution:
    def test_shipped_corpus_meets_every_threshold(
        self, shipped_cases, shipped_outcomes
    ):
        report = aggregate_outcomes(shipped_outcomes)

        assert report.cases == 38
        assert report.positive_cases == 26
        assert report.negative_cases == 12
        assert report.expected_total == 28
        assert report.passed(), report.threshold_failures()
        assert report.precision == pytest.approx(24 / 29)
        assert report.recall == pytest.approx(24 / 28)
        assert report.false_positive_rate == pytest.approx(1 / 12)
        assert report.line_localization == pytest.approx(22 / 24)
        assert report.rule_match_rate == pytest.approx(22 / 24)
        assert report.duplicate_rate == 0.0
        assert report.cases_with_false_positives == 1

    def test_every_shipped_threshold_is_declared(self):
        assert set(THRESHOLDS) == {
            "precision",
            "recall",
            "false_positive_rate",
            "line_localization",
            "rule_match_rate",
            "duplicate_rate",
        }

    def test_language_conflict_is_skipped_without_findings(
        self, shipped_cases
    ):
        outcome = run_case(case_by_id(shipped_cases, "custom-java-015"))

        assert outcome.predicted == []
        assert outcome.execution_status == "COMPLETE"
        assert outcome.rule_records == (
            ("CS-SEC-PY-LANG-001", "SKIPPED", "LANGUAGE_MISMATCH"),
        )

    def test_path_conflict_is_skipped_without_findings(
        self, shipped_cases
    ):
        outcome = run_case(case_by_id(shipped_cases, "custom-java-016"))

        assert outcome.predicted == []
        assert outcome.rule_records == (
            ("CS-SEC-API-PATH-001", "SKIPPED", "PATH_MISMATCH"),
        )

    def test_wrong_rule_keeps_tp_but_loses_rule_match(
        self, shipped_cases
    ):
        outcome = run_case(case_by_id(shipped_cases, "custom-java-009"))

        assert (outcome.true_positives, outcome.false_positives,
                outcome.false_negatives) == (1, 0, 0)
        assert outcome.rule_matches == 0
        assert outcome.predicted[0].rule_id == "AI-SQL-GUESS-001"

    def test_wrong_line_is_fp_fn_and_line_miss(self, shipped_cases):
        outcome = run_case(case_by_id(shipped_cases, "custom-java-010"))

        assert (outcome.true_positives, outcome.false_positives,
                outcome.false_negatives) == (0, 1, 1)
        assert outcome.identity_matches == 1
        assert outcome.localized_matches == 0

    def test_negative_false_positive_drives_the_fpr(
        self, shipped_cases, shipped_outcomes
    ):
        outcome = run_case(case_by_id(shipped_cases, "custom-java-018"))
        report = aggregate_outcomes(shipped_outcomes)

        assert outcome.negative is True
        assert outcome.false_positives == 1
        assert report.cases_with_false_positives == 1
        assert report.false_positive_rate == pytest.approx(1 / 12)

    def test_forged_severity_is_overridden_by_the_frozen_rule(
        self, shipped_cases
    ):
        java = run_case(case_by_id(shipped_cases, "custom-java-001"))
        python = run_case(case_by_id(shipped_cases, "custom-python-008"))

        assert java.predicted[0].severity.value == "HIGH"
        assert python.predicted[0].severity.value == "CRITICAL"
        assert java.severity_matches == 1
        assert python.severity_matches == 1

    def test_evaluation_is_deterministic(self, shipped_cases):
        first = evaluate_cases(shipped_cases)
        second = evaluate_cases(shipped_cases)

        assert first == second

    def test_terminal_report_contains_metrics_and_result(
        self, shipped_cases
    ):
        report = evaluate_cases(shipped_cases)
        text = report.format_terminal()

        for label in (
            "Precision",
            "Recall",
            "False Positive Rate",
            "Line Localization",
            "Rule Match",
            "Duplicate Rate",
        ):
            assert label in text
        assert "RESULT: PASS" in text

    def test_cli_runs_and_exits_zero(self, capsys):
        exit_code = main([])
        output = capsys.readouterr().out

        assert exit_code == 0
        assert "RESULT: PASS" in output


class TestThresholdGate:
    def make_report(self, **overrides):
        data = {
            "cases": 1,
            "positive_cases": 1,
            "negative_cases": 0,
            "expected_total": 1,
            "predicted_total": 1,
            "true_positives": 1,
            "false_positives": 0,
            "false_negatives": 0,
            "rule_matches": 1,
            "severity_matches": 1,
            "identity_matches": 1,
            "localized_matches": 1,
            "duplicates": 0,
            "cases_with_false_positives": 0,
            "precision": 1.0,
            "recall": 1.0,
            "false_positive_rate": 0.0,
            "line_localization": 1.0,
            "rule_match_rate": 1.0,
            "duplicate_rate": 0.0,
        }
        data.update(overrides)
        return CustomRuleEvalReport(**data)

    def test_a_clean_report_passes(self):
        assert self.make_report().passed() is True

    def test_low_precision_and_recall_fail(self):
        report = self.make_report(precision=0.5, recall=0.4)
        failures = report.threshold_failures()

        assert any("precision" in failure for failure in failures)
        assert any("recall" in failure for failure in failures)

    def test_high_fpr_and_duplicate_rate_fail(self):
        report = self.make_report(
            false_positive_rate=0.5, duplicate_rate=0.1
        )
        failures = report.threshold_failures()

        assert any("false_positive_rate" in failure for failure in failures)
        assert any("duplicate_rate" in failure for failure in failures)

    def test_undefined_metrics_fail_closed(self):
        report = self.make_report(
            false_positive_rate=None,
            line_localization=None,
            rule_match_rate=None,
            duplicate_rate=None,
        )
        failures = report.threshold_failures()

        assert len(failures) == 4
        assert all("undefined" in failure for failure in failures)
