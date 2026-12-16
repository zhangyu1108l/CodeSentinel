"""Shared deterministic fixtures for Phase 12.5-B rule execution tests."""

from app.context.file_context_builder import split_lines
from app.rules.canonical import hash_items
from app.rules.models import RuleSpec
from app.schemas.code_context import (
    ChangedRange,
    CodeContext,
    FileContent,
    FileContext,
    FileDiff,
    FileStatus,
)
from app.schemas.review import Category, Severity


def make_rule(**overrides):
    data = {
        "rule_key": "PROJ-AUTH-001",
        "rule_version": 3,
        "category": Category.SECURITY,
        "severity": Severity.HIGH,
        "languages": ["JAVA"],
        "path_globs": [],
        "detection_type": "PROMPT",
        "title": "Check authorization",
        "description": "Every handler must check authorization.",
        "instruction": "Flag handlers that read request data without an authorization check.",
        "pattern": None,
        "references": [],
    }
    data.update(overrides)
    return RuleSpec.model_validate(data)


def make_payload(
    items,
    *,
    status="READY",
    excluded=None,
    task_id=1,
    repository="owner/repo",
    snapshot_id=42,
    reason=None,
):
    excluded = excluded or []
    return {
        "schema_version": 1,
        "snapshot_id": snapshot_id,
        "task_id": task_id,
        "repository": repository,
        "hash": hash_items(items),
        "status": status,
        "reason": reason,
        "excluded_count": len(excluded),
        "excluded": list(excluded),
        "items": list(items),
    }


def make_file_context(
    path="src/A.java",
    status=FileStatus.MODIFIED,
    *,
    content=None,
    changed_ranges=(),
    content_available=None,
):
    """Build one FileContext; content-bearing variants keep the diff contract."""
    ranges = [
        item
        if isinstance(item, ChangedRange)
        else ChangedRange(start_line=item[0], end_line=item[1])
        for item in changed_ranges
    ]
    file_diff = FileDiff(
        path=path,
        status=status,
        changed_ranges=ranges,
    )
    if content is None:
        return FileContext(
            file_diff=file_diff,
            content_available=(
                False if content_available is None else content_available
            ),
        )
    lines = split_lines(content)
    return FileContext(
        file_diff=file_diff,
        content=FileContent(path=path, content=content),
        line_count=len(lines),
        content_available=(
            True if content_available is None else content_available
        ),
    )


def make_context(paths=("src/A.java",)):
    return CodeContext(
        repository="owner/repo",
        pr_number=42,
        files=[make_file_context(path) for path in paths],
    )
