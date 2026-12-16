"""Deterministic applicability tests for Phase 12.5-B custom rules."""

from app.rules.applicability import decide
from app.rules.result_models import RuleExecutionReason
from app.schemas.code_context import FileStatus
from tests.rule_execution_helpers import make_context, make_file_context, make_rule


def test_java_rule_matches_java_file():
    decision = decide(make_rule(languages=["JAVA"]), make_context())
    assert decision.applies is True
    assert decision.reason is None
    assert decision.matched_paths == ("src/A.java",)


def test_python_rule_does_not_match_java_file():
    decision = decide(make_rule(languages=["PYTHON"]), make_context())
    assert decision.applies is False
    assert decision.reason is RuleExecutionReason.LANGUAGE_MISMATCH


def test_any_rule_matches_unrecognized_language():
    decision = decide(
        make_rule(languages=["ANY"]), make_context(("docs/notes.md",))
    )
    assert decision.applies is True
    assert decision.matched_paths == ("docs/notes.md",)


def test_java_rule_skips_unrecognized_language():
    decision = decide(
        make_rule(languages=["JAVA"]), make_context(("docs/notes.md",))
    )
    assert decision.applies is False
    assert decision.reason is RuleExecutionReason.LANGUAGE_MISMATCH


def test_path_glob_match():
    decision = decide(
        make_rule(languages=["JAVA"], path_globs=["**/*Controller.java"]),
        make_context(("src/main/UserController.java",)),
    )
    assert decision.applies is True
    assert decision.matched_paths == ("src/main/UserController.java",)


def test_star_does_not_cross_directory_boundary():
    decision = decide(
        make_rule(languages=["JAVA"], path_globs=["*.java"]),
        make_context(("src/main/A.java",)),
    )
    assert decision.applies is False
    assert decision.reason is RuleExecutionReason.PATH_MISMATCH


def test_double_star_crosses_directories():
    decision = decide(
        make_rule(languages=["JAVA"], path_globs=["src/**/A.java"]),
        make_context(("src/main/deep/A.java",)),
    )
    assert decision.applies is True


def test_path_glob_mismatch():
    decision = decide(
        make_rule(languages=["JAVA"], path_globs=["**/*Test.java"]),
        make_context(),
    )
    assert decision.applies is False
    assert decision.reason is RuleExecutionReason.PATH_MISMATCH


def test_multiple_files_only_matching_paths_are_returned():
    context = make_context(("src/A.java", "src/B.java", "src/C.py"))
    decision = decide(make_rule(languages=["JAVA"], path_globs=["src/*.java"]), context)
    assert decision.applies is True
    assert decision.matched_paths == ("src/A.java", "src/B.java")


def test_removed_file_is_never_applicable():
    context = make_context()
    context.files[0].file_diff.status = FileStatus.REMOVED
    decision = decide(make_rule(languages=["ANY"]), context)
    assert decision.applies is False
    assert decision.reason is RuleExecutionReason.PATH_MISMATCH


def test_renamed_file_uses_new_path():
    context = make_context(("src/new/A.java",))
    context.files[0].file_diff.status = FileStatus.RENAMED
    context.files[0].file_diff.previous_path = "src/old/A.java"
    decision = decide(
        make_rule(languages=["JAVA"], path_globs=["src/new/*.java"]), context
    )
    assert decision.applies is True
    assert decision.matched_paths == ("src/new/A.java",)


def test_empty_file_list():
    decision = decide(make_rule(languages=["ANY"]), make_context(()))
    assert decision.applies is False
    assert decision.reason is RuleExecutionReason.PATH_MISMATCH


def test_no_context_is_not_applicable():
    decision = decide(make_rule(languages=["ANY"]), None)
    assert decision.applies is False
    assert decision.reason is RuleExecutionReason.PATH_MISMATCH


def test_path_traversal_is_ignored_without_filesystem_access():
    context = make_context(("../outside/A.java",))
    decision = decide(make_rule(languages=["ANY"]), context)
    assert decision.applies is False
    assert decision.reason is RuleExecutionReason.PATH_MISMATCH


def test_absolute_path_is_ignored():
    context = make_context(("/etc/passwd",))
    decision = decide(make_rule(languages=["ANY"]), context)
    assert decision.applies is False


def test_negation_is_literal_not_applied():
    decision = decide(
        make_rule(languages=["JAVA"], path_globs=["!src/*.java"]),
        make_context(),
    )
    assert decision.applies is False
    assert decision.reason is RuleExecutionReason.PATH_MISMATCH


def test_pattern_rule_is_applicable_like_a_prompt_rule():
    decision = decide(
        make_rule(
            detection_type="PATTERN",
            pattern="execute",
        ),
        make_context(),
    )
    assert decision.applies is True
    assert decision.failure is False
    assert decision.reason is None
    assert decision.matched_paths == ("src/A.java",)
