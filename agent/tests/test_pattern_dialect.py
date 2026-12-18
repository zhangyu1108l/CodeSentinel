"""Shared Java/Python PATTERN dialect parity (Phase 13.0-C).

Both languages consume the same JSON file; no vector is duplicated here.
"""

import json
import pathlib

import pytest

from app.rules.pattern import validate_pattern

REPO_ROOT = pathlib.Path(__file__).resolve().parents[2]
VECTORS_PATH = REPO_ROOT / "test-vectors" / "pattern-dialect-vectors.json"


@pytest.fixture(scope="module")
def vector_file():
    assert VECTORS_PATH.is_file(), f"shared fixture is missing: {VECTORS_PATH}"
    return json.loads(VECTORS_PATH.read_text(encoding="utf-8"))


def test_vector_file_is_the_shared_88_case_fixture(vector_file):
    assert vector_file["version"] == 1
    assert len(vector_file["cases"]) == 88


def test_case_names_are_unique(vector_file):
    names = [case["name"] for case in vector_file["cases"]]
    assert len(names) == len(set(names))


@pytest.mark.parametrize(
    "case",
    [
        case
        for case in json.loads(
            VECTORS_PATH.read_text(encoding="utf-8")
        )["cases"]
    ],
    ids=lambda case: case["name"],
)
def test_shared_dialect_case(case):
    result = validate_pattern(case["pattern"])
    assert result.valid is case["valid"], case["name"]
    assert result.reason == case["reason"], case["name"]
    if case["valid"]:
        assert result.pattern is not None
    else:
        assert result.pattern is None


def test_validation_normalizes_nfc_and_strips_like_java():
    # "e" + combining acute normalizes to the precomposed form; surrounding
    # Java whitespace is stripped before the dialect scan.
    assert validate_pattern("  e\u0301  ").pattern == "\u00e9"
    # NBSP is not Java whitespace and stays inside the pattern.
    assert validate_pattern("\u00a0execute\u00a0").pattern == "\u00a0execute\u00a0"


def test_reasons_are_stable_lower_case_codes():
    reasons = {
        validate_pattern(case["pattern"]).reason
        for case in json.loads(VECTORS_PATH.read_text(encoding="utf-8"))[
            "cases"
        ]
        if case["reason"] is not None
    }
    assert reasons
    assert all(reason == reason.lower() for reason in reasons)
