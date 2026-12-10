"""Cross-language canonical rule hash (Phase 12.4-A2).

This module mirrors the Java ``RuleCanonicalizer`` byte-for-byte.  The
canonical form is an explicit tab-separated text, never a JSON
serialization::

    v1\\n
    rule_key \\t rule_version \\t category \\t severity \\t
    languages(",") \\t path_globs("|") \\t detection_type \\t
    title \\t description \\t instruction \\t pattern \\t
    references("|") \\n

Only ``items`` participate in the hash.  The canonicalizer does not
apply Unicode NFC normalization: the Java producer normalizes rule text
at write time (``RuleValidationService``), and this consumer must
preserve the bytes it received.  Normalizing here would make a valid
Java hash fail for decomposed input.

Java list fields are joined in their existing order and are never
sorted.  Only the item list is sorted, by ``rule_key`` ascending.
"""

from __future__ import annotations

import hashlib
from collections.abc import Iterable

from app.rules.models import RulePayload, RuleSnapshotStatus, RuleSpec

FORMAT_VERSION = "v1"

_LANGUAGES_SEPARATOR = ","
_LIST_SEPARATOR = "|"
_COLUMN_SEPARATOR = "\t"
_LINE_SEPARATOR = "\n"


def _escape(value: str | None) -> str:
    """Mirror ``RuleCanonicalizer.escape``.

    Only backslash, newline and tab are escaped.  Backslash must be
    replaced first so that the backslashes introduced for newline/tab
    are not escaped a second time.
    """

    if value is None:
        return ""
    return (
        value.replace("\\", "\\\\")
        .replace("\n", "\\n")
        .replace("\t", "\\t")
    )


def _require_spec(item: object) -> RuleSpec:
    if not isinstance(item, RuleSpec):
        raise TypeError(
            "canonical items must be RuleSpec instances, "
            f"got {type(item).__name__}"
        )
    return item


def _line(item: RuleSpec) -> str:
    columns = (
        _escape(item.rule_key),
        str(item.rule_version),
        item.category.value,
        item.severity.value,
        _escape(_LANGUAGES_SEPARATOR.join(item.languages)),
        _escape(_LIST_SEPARATOR.join(item.path_globs)),
        item.detection_type.value,
        _escape(item.title),
        _escape(item.description),
        _escape(item.instruction),
        _escape(item.pattern),
        _escape(_LIST_SEPARATOR.join(item.references)),
    )
    return _COLUMN_SEPARATOR.join(columns)


def canonical_text(items: Iterable[RuleSpec]) -> str:
    """Return the exact canonical ``v1`` text for ``items``."""

    if items is None or isinstance(items, (str, bytes)):
        raise TypeError("canonical items must be an iterable of RuleSpec")
    try:
        iterator = iter(items)
    except TypeError as error:
        raise TypeError(
            "canonical items must be an iterable of RuleSpec"
        ) from error

    checked = [_require_spec(item) for item in iterator]
    ordered = sorted(checked, key=lambda item: item.rule_key)

    return FORMAT_VERSION + _LINE_SEPARATOR + "".join(
        _line(item) + _LINE_SEPARATOR for item in ordered
    )


def canonical_bytes(items: Iterable[RuleSpec]) -> bytes:
    """Return the UTF-8 bytes hashed by both implementations."""

    return canonical_text(items).encode("utf-8")


def hash_items(items: Iterable[RuleSpec]) -> str:
    """Return the lowercase hexadecimal SHA-256 of the canonical bytes."""

    return hashlib.sha256(canonical_bytes(items)).hexdigest()


def verify_payload_hash(payload: RulePayload) -> bool | None:
    """Verify ``payload.hash`` against ``payload.items``.

    ``UNAVAILABLE`` payloads are not verifiable: Java may preserve the
    previous hash or use an empty one while marking a snapshot
    unavailable, and callers must not report that state as a hash
    mismatch.  ``None`` is returned for that state; otherwise the result
    is a boolean.

    The comparison is case-insensitive because Java uses
    ``String.equalsIgnoreCase``.  A missing/empty hash fails closed.
    """

    if not isinstance(payload, RulePayload):
        raise TypeError(
            "payload must be a RulePayload instance, "
            f"got {type(payload).__name__}"
        )
    if payload.status is RuleSnapshotStatus.UNAVAILABLE:
        return None
    return payload.hash.lower() == hash_items(payload.items)
