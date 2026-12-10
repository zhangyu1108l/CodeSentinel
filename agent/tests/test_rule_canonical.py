"""Cross-language canonical hash contract tests (Phase 12.4-A2)."""

import hashlib
import json
import pathlib
import unicodedata

import pytest

from app.rules.canonical import (
    FORMAT_VERSION,
    canonical_bytes,
    canonical_text,
    hash_items,
    verify_payload_hash,
)
from app.rules.models import RulePayload, RuleSpec

REPO_ROOT = pathlib.Path(__file__).resolve().parents[2]
VECTORS_PATH = (
    REPO_ROOT / "test-vectors" / "custom-rules" / "hash-vectors.json"
)

BASE_ITEM = {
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


def spec(**overrides):
    return RuleSpec.model_validate({**BASE_ITEM, **overrides})


def payload(items, *, status="READY", hash_value=None):
    return RulePayload.model_validate(
        {
            "schema_version": 1,
            "snapshot_id": 42,
            "task_id": 7,
            "repository": "owner/repo",
            "hash": hash_items(items) if hash_value is None else hash_value,
            "status": status,
            "reason": None,
            "excluded_count": 0,
            "excluded": [],
            "items": items,
        }
    )


@pytest.fixture(scope="module")
def vector_file():
    assert VECTORS_PATH.is_file(), (
        f"shared hash vector file is missing: {VECTORS_PATH}"
    )
    return json.loads(VECTORS_PATH.read_text(encoding="utf-8"))


class TestSharedVectors:
    def test_format_version_and_vectors_are_present(self, vector_file):
        assert vector_file["format_version"] == FORMAT_VERSION
        assert vector_file["vectors"]

    def test_every_vector_reproduces_text_bytes_and_hash(self, vector_file):
        for vector in vector_file["vectors"]:
            name = vector["name"]
            items = [
                RuleSpec.model_validate(item) for item in vector["items"]
            ]
            expected_text = vector["canonical"]
            expected_bytes = expected_text.encode("utf-8")

            assert canonical_text(items) == expected_text, name
            assert canonical_bytes(items) == expected_bytes, name
            assert hash_items(items) == vector["hash"], name
            assert (
                hashlib.sha256(expected_bytes).hexdigest()
                == vector["hash"]
            ), name


class TestCanonicalText:
    def test_empty_items(self):
        assert canonical_text([]) == "v1\n"
        assert canonical_bytes([]) == b"v1\n"
        assert hash_items([]) == (
            "2d27fbdf4e8ca207afbfa388ca9172fbcc6c70e534af2476b3b704f87debadcf"
        )

    def test_rule_key_sorting_is_order_independent(self):
        first = spec(rule_key="A-RULE")
        second = spec(rule_key="B-RULE")

        assert canonical_bytes([second, first]) == canonical_bytes(
            [first, second]
        )
        assert hash_items([second, first]) == hash_items([first, second])

    def test_list_field_order_is_preserved(self):
        item = spec(
            languages=["PYTHON", "JAVA"],
            path_globs=["z/**", "a/**"],
            references=["Z-REF", "A-REF"],
        )
        text = canonical_text([item])

        assert "\tPYTHON,JAVA\tz/**|a/**\t" in text
        assert text.endswith("\tZ-REF|A-REF\n")
        assert hash_items([item]) != hash_items(
            [
                spec(
                    languages=["JAVA", "PYTHON"],
                    path_globs=["a/**", "z/**"],
                    references=["A-REF", "Z-REF"],
                )
            ]
        )

    def test_escape_only_backslash_newline_and_tab(self):
        item = spec(title="a\\b\nc\td")
        columns = canonical_text([item]).split("\n")[1].split("\t")

        assert columns[7] == "a\\\\b\\nc\\td"

    def test_carriage_return_is_not_escaped(self):
        item = spec(title="a\rb")
        columns = canonical_text([item]).split("\n")[1].split("\t")

        assert columns[7] == "a\rb"

    def test_empty_strings_lists_and_optional_fields(self):
        item = spec(
            rule_key="MIN-001",
            rule_version=10,
            languages=[],
            path_globs=[],
            title="",
            description="",
            instruction=None,
            pattern=None,
            references=[],
        )
        expected = (
            "v1\nMIN-001\t10\tSECURITY\tHIGH\t\t\tPROMPT"
            "\t\t\t\t\t\n"
        )

        assert canonical_text([item]) == expected
        assert canonical_bytes([item]) == expected.encode("utf-8")

    def test_unicode_is_encoded_as_utf8(self):
        item = spec(title="Café", description="naïve")
        data = canonical_bytes([item])

        assert data == canonical_text([item]).encode("utf-8")
        assert b"Caf\xc3\xa9" in data
        assert b"na\xc3\xafve" in data

    def test_nfc_and_nfd_are_not_normalized(self):
        nfc = spec(title="Café")
        nfd = spec(title="Cafe\u0301")

        assert unicodedata.normalize("NFC", nfd.title) == nfc.title
        assert canonical_text([nfc]) != canonical_text([nfd])
        assert canonical_bytes([nfc]) != canonical_bytes([nfd])
        assert hash_items([nfc]) != hash_items([nfd])
        assert b"Cafe\xcc\x81" in canonical_bytes([nfd])

    def test_rule_version_is_rendered_as_decimal(self):
        text = canonical_text([spec(rule_version=123)])

        assert "\t123\t" in text

    def test_hash_is_lowercase_hex(self):
        digest = hash_items([spec()])

        assert len(digest) == 64
        assert digest == digest.lower()
        assert set(digest) <= set("0123456789abcdef")


class TestVerifyPayloadHash:
    def test_ready_payload_matches(self):
        assert verify_payload_hash(payload([spec()])) is True

    def test_degraded_payload_matches(self):
        assert (
            verify_payload_hash(payload([spec()], status="DEGRADED"))
            is True
        )

    def test_unavailable_payload_is_not_verifiable(self):
        assert (
            verify_payload_hash(
                payload(
                    [spec()],
                    status="UNAVAILABLE",
                    hash_value="not-a-hash",
                )
            )
            is None
        )

    def test_tampered_hash_fails(self):
        assert (
            verify_payload_hash(
                payload([spec()], hash_value="0" * 64)
            )
            is False
        )

    def test_empty_hash_fails(self):
        assert verify_payload_hash(payload([spec()], hash_value="")) is False

    def test_comparison_is_case_insensitive(self):
        item = spec()
        assert (
            verify_payload_hash(
                payload([item], hash_value=hash_items([item]).upper())
            )
            is True
        )


class TestInvalidInput:
    def test_non_rule_spec_item_raises_type_error(self):
        with pytest.raises(TypeError, match="RuleSpec"):
            canonical_text([{"rule_key": "A-RULE"}])

    def test_none_is_not_an_item_iterable(self):
        with pytest.raises(TypeError, match="iterable of RuleSpec"):
            canonical_text(None)

    def test_text_is_not_an_item_iterable(self):
        with pytest.raises(TypeError, match="iterable of RuleSpec"):
            canonical_text("A-RULE")

    def test_non_iterable_is_rejected_clearly(self):
        with pytest.raises(TypeError, match="iterable of RuleSpec"):
            canonical_text(42)

    def test_verify_rejects_non_payload(self):
        with pytest.raises(TypeError, match="RulePayload"):
            verify_payload_hash({"status": "READY"})
