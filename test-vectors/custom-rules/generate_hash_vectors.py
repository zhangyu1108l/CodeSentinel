"""Generate the cross-language canonical hash vectors (REV 3 §8.4).

Run from the repository root:
    python test-vectors/custom-rules/generate_hash_vectors.py
The Java and Python implementations both consume hash-vectors.json.
"""

import hashlib
import json
import unicodedata
from pathlib import Path


def esc(value):
    if value is None:
        return ""
    return value.replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t")


def canonical(items):
    lines = ["v1"]
    for item in sorted(items, key=lambda entry: entry["rule_key"]):
        lines.append(
            "\t".join(
                [
                    esc(item["rule_key"]),
                    str(item["rule_version"]),
                    item["category"],
                    item["severity"],
                    esc(",".join(item.get("languages") or [])),
                    esc("|".join(item.get("path_globs") or [])),
                    item["detection_type"],
                    esc(item.get("title")),
                    esc(item.get("description")),
                    esc(item.get("instruction")),
                    esc(item.get("pattern")),
                    esc("|".join(item.get("references") or [])),
                ]
            )
        )
    return "\n".join(lines) + "\n"


def item(**overrides):
    base = {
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
    base.update(overrides)
    return base


VECTORS = [
    {"name": "empty", "items": []},
    {"name": "single-basic", "items": [item()]},
    {
        "name": "escaping-and-sorting",
        "items": [
            item(
                rule_key="PROJ-LOG-002",
                rule_version=1,
                category="QUALITY",
                severity="LOW",
                languages=["JAVA", "PYTHON"],
                path_globs=[],
                title="Log\twith\ttabs",
                description="line1\nline2",
                instruction="back\\slash",
                references=[],
            ),
            item(),
        ],
    },
    {
        "name": "unicode-nfc",
        "items": [
            item(
                rule_key="PROJ-UNI-003",
                title=unicodedata.normalize("NFC", "Caf\u00e9 rule"),
                description="na\u00efve",
            )
        ],
    },
]


def main():
    vectors = []
    for vector in VECTORS:
        items = vector["items"]
        text = canonical(items)
        vectors.append(
            {
                "name": vector["name"],
                "items": items,
                "canonical": text,
                "hash": hashlib.sha256(text.encode("utf-8")).hexdigest(),
            }
        )
    output = {
        "format_version": "v1",
        "description": (
            "Canonical rule hash vectors (REV 3 §8.4). Both the Java "
            "RuleCanonicalizer and the Python implementation must "
            "reproduce every canonical text and hash byte-for-byte."
        ),
        "vectors": vectors,
    }
    target = Path(__file__).with_name("hash-vectors.json")
    target.write_text(
        json.dumps(output, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(target)


if __name__ == "__main__":
    main()
