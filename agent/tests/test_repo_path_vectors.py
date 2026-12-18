"""Shared Java/Python repository-relative path vectors (Phase 13.0-J).

Both languages consume the same JSON file: Java through
``RulePathValidator`` / ``RuleValidationService`` and Python through
``is_repo_relative_path`` / applicability / PATTERN candidate validation.
"""

import json
import pathlib

import pytest

from app.rules.applicability import usable_files
from app.schemas.code_context import CodeContext, FileContext, FileDiff
from app.schemas.static_analysis import is_repo_relative_path

REPO_ROOT = pathlib.Path(__file__).resolve().parents[2]
VECTORS_PATH = REPO_ROOT / "test-vectors" / "repo-path-vectors.json"


@pytest.fixture(scope="module")
def vector_file():
    assert VECTORS_PATH.is_file(), f"shared fixture is missing: {VECTORS_PATH}"
    return json.loads(VECTORS_PATH.read_text(encoding="utf-8"))


def test_vector_file_is_the_shared_59_case_fixture(vector_file):
    assert vector_file["version"] == 1
    assert len(vector_file["cases"]) == 59


def test_case_names_are_unique(vector_file):
    names = [case["name"] for case in vector_file["cases"]]
    assert len(names) == len(set(names))


@pytest.mark.parametrize(
    "case",
    json.loads(VECTORS_PATH.read_text(encoding="utf-8"))["cases"],
    ids=lambda case: case["name"],
)
def test_shared_repo_path_case(case):
    assert is_repo_relative_path(case["path"]) is case["valid"], case["name"]


@pytest.mark.parametrize(
    "case",
    json.loads(VECTORS_PATH.read_text(encoding="utf-8"))["cases"],
    ids=lambda case: case["name"],
)
def test_applicability_uses_the_shared_repo_path_rule(case):
    context = CodeContext(
        repository="owner/repo",
        pr_number=42,
        files=[FileContext(file_diff=FileDiff(path=case["path"]))],
    )
    assert bool(usable_files(context)) is case["valid"], case["name"]
