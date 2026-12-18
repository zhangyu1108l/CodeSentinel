"""Applicability of frozen rules to one PR's changed files.

Phase 12.5-B. The rule text itself is trusted (it came from a validated
Java snapshot); the file list is not. Paths are only matched as strings
against the already assembled CodeContext - this module never opens a
file, never resolves a path against the filesystem and never uses a path
supplied by the PR to read anything.

Phase 13.0-C accepts PATTERN rules here as well; execution is still decided
by the executor, which only runs a rule after the gate and the PATTERN
switch have both accepted it.

Glob semantics (approved for Phase 12.5):

* POSIX repository-relative paths; ``/`` is the only separator;
* ``*`` matches within one path segment, ``**`` crosses directories;
* no negation (``!`` is a literal character);
* matching is case sensitive.
"""

from __future__ import annotations

import re
from collections.abc import Sequence
from dataclasses import dataclass

from app.context.diff_parser import detect_language
from app.rules.models import RuleDetectionType, RuleSpec
from app.rules.result_models import RuleExecutionReason
from app.schemas.code_context import CodeContext, FileContext, FileStatus
from app.schemas.static_analysis import is_repo_relative_path


@dataclass(frozen=True)
class ApplicabilityDecision:
    """Outcome of matching one rule against the changed files."""

    applies: bool
    reason: RuleExecutionReason | None
    matched_paths: tuple[str, ...]
    failure: bool = False


def _normalize_path(path: str) -> str | None:
    """Return a safe POSIX path, or None for unusable/untrusted paths.

    Paths are never rewritten: backslashes, absolute/drive forms, empty or
    dot segments, surrounding whitespace and unsafe Unicode categories are
    rejected using the shared repository path rule.  This keeps scanner
    input aligned with the Java write-path and PATTERN candidate guards.
    """
    if not is_repo_relative_path(path):
        return None
    return path


def _compile_glob(pattern: str) -> re.Pattern[str]:
    """Compile one approved POSIX-style glob into an anchored regex."""
    parts: list[str] = []
    index = 0
    while index < len(pattern):
        char = pattern[index]
        if char == "*":
            if index + 1 < len(pattern) and pattern[index + 1] == "*":
                index += 2
                if index < len(pattern) and pattern[index] == "/":
                    # **/ matches zero or more complete directory segments.
                    parts.append("(?:.*/)?")
                    index += 1
                else:
                    parts.append(".*")
            else:
                parts.append("[^/]*")
                index += 1
        elif char == "?":
            parts.append("[^/]")
            index += 1
        else:
            # '!' is deliberately escaped: negation is not supported.
            parts.append(re.escape(char))
            index += 1
    return re.compile("^" + "".join(parts) + "$")


def usable_files(context: CodeContext | None) -> list[tuple[str, FileContext]]:
    """Changed head-side files with safe repository-relative paths.

    Removed files have no head-side content to check, so they are excluded.
    Renamed files use their new path, exactly as the diff contract defines.
    Public since Phase 13.0-C so the PATTERN scanner reuses the exact same
    path normalization as PROMPT applicability.
    """
    if context is None:
        return []
    result: list[tuple[str, FileContext]] = []
    for file_context in context.files:
        path = _normalize_path(file_context.file_diff.path)
        if path is None:
            continue
        if file_context.file_diff.status is FileStatus.REMOVED:
            continue
        result.append((path, file_context))
    return result


def decide(rule: RuleSpec, context: CodeContext | None) -> ApplicabilityDecision:
    """Decide whether one validated rule should be executed."""
    if rule.detection_type not in (
        RuleDetectionType.PROMPT,
        RuleDetectionType.PATTERN,
    ):
        # Defensive last line of defence for an unknown future detection
        # type; it is reported as a rule failure, never run.
        return ApplicabilityDecision(
            applies=False,
            reason=RuleExecutionReason.PROMPT_RENDER_ERROR,
            matched_paths=(),
            failure=True,
        )

    files = usable_files(context)
    if rule.path_globs:
        matchers = [_compile_glob(glob) for glob in rule.path_globs]
        candidates = [
            (path, file_context)
            for path, file_context in files
            if any(matcher.match(path) for matcher in matchers)
        ]
        if not candidates:
            return ApplicabilityDecision(
                applies=False,
                reason=RuleExecutionReason.PATH_MISMATCH,
                matched_paths=(),
            )
    else:
        candidates = files

    if not candidates:
        return ApplicabilityDecision(
            applies=False,
            reason=RuleExecutionReason.PATH_MISMATCH,
            matched_paths=(),
        )

    if "ANY" in rule.languages:
        matched = candidates
    else:
        expected = {
            language for language in rule.languages if language in ("JAVA", "PYTHON")
        }
        matched = [
            (path, file_context)
            for path, file_context in candidates
            if detect_language(path).value in expected
        ]
        if not matched:
            return ApplicabilityDecision(
                applies=False,
                reason=RuleExecutionReason.LANGUAGE_MISMATCH,
                matched_paths=(),
            )

    return ApplicabilityDecision(
        applies=True,
        reason=None,
        matched_paths=tuple(path for path, _ in matched),
    )


__all__ = ["ApplicabilityDecision", "decide", "usable_files"]
