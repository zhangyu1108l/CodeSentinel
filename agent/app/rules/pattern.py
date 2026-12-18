"""Portable PATTERN dialect and deterministic changed-line scanning (Phase 13.0-C).

The dialect validator is a line-by-line port of the Java
``RulePatternValidator`` (Phase 13.0-B).  Both sides consume the same
``test-vectors/pattern-dialect-vectors.json`` file and must return the exact
same ``valid`` / ``reason`` pair for every case.  ``regex.compile`` is used
only for the final syntax / zero-width checks that Java performs with
``Pattern.compile``; it is never the definition of the accepted dialect.

The scanner only reads an already-built :class:`CodeContext`.  It never
opens a file, calls GitHub, inspects a database or executes PR code.  It
scans changed *head-side* lines of files that a rule really matches, keeps
no match text and stores only ``(rule_key, rule_version, file_path, line)``
candidates.  The synchronous core is pure and directly callable from tests;
the async wrapper moves the CPU-bound ``regex`` work to a worker thread and
caps process-local concurrency.
"""

from __future__ import annotations

import asyncio
import logging
import threading
import time
import unicodedata
from collections.abc import Mapping
from dataclasses import dataclass, replace
from enum import Enum

import regex

from app.context.file_context_builder import split_lines
from app.rules.applicability import decide, usable_files
from app.rules.gate import RuleGateResult
from app.rules.models import RuleDetectionType, RuleSpec
from app.rules.result_models import RuleExecutionReason
from app.schemas.code_context import CodeContext, FileContext

logger = logging.getLogger(__name__)

MAX_PATTERN_CHARS = 200
MAX_QUANTIFIER_BOUND = 1000

REASON_EMPTY = "empty"
REASON_TOO_LONG = "too_long"
REASON_CODE_FENCE = "code_fence"
REASON_PROMPT_BOUNDARY = "prompt_boundary"
REASON_NEWLINE = "newline"
REASON_CONTROL_CHARACTER = "control_character"
REASON_FORBIDDEN_CHARACTER = "forbidden_character"
REASON_LOOKAROUND = "lookaround"
REASON_BACKREFERENCE = "backreference"
REASON_NAMED_GROUP = "named_group"
REASON_INLINE_FLAGS = "inline_flags"
REASON_ATOMIC_GROUP = "atomic_group"
REASON_POSSESSIVE_QUANTIFIER = "possessive_quantifier"
REASON_CONDITIONAL = "conditional"
REASON_RECURSION = "recursion"
REASON_UNICODE_PROPERTY = "unicode_property"
REASON_UNSUPPORTED_ESCAPE = "unsupported_escape"
REASON_POSIX_CLASS = "posix_class"
REASON_CHARACTER_CLASS_OPERATION = "character_class_operation"
REASON_COMMENT = "comment"
REASON_CODE_EXECUTION = "code_execution"
REASON_UNSUPPORTED_GROUP = "unsupported_group"
REASON_NESTED_QUANTIFIER = "nested_quantifier"
REASON_INVALID_QUANTIFIER = "invalid_quantifier"
REASON_QUANTIFIER_RANGE = "quantifier_range"
REASON_UNCLOSED_GROUP = "unclosed_group"
REASON_UNCLOSED_CLASS = "unclosed_class"
REASON_EMPTY_CHARACTER_CLASS = "empty_character_class"
REASON_DANGLING_ESCAPE = "dangling_escape"
REASON_ZERO_WIDTH = "zero_width"
REASON_SYNTAX = "syntax"

#: Escapes accepted by both Java and Python without changing meaning.
_ALLOWED_ESCAPES = frozenset(
    "\\[](){}*+?|^$-.nrtdDwWsSbB"
)

#: Java ``String.strip`` whitespace; NBSP-like spaces are deliberately kept.
_JAVA_WHITESPACE_EXTRAS = frozenset("\t\n\v\f\r\x1c\x1d\x1e\x1f")
_JAVA_NON_STRIPPED_SPACES = frozenset("\u00a0\u2007\u202f")


def _is_java_whitespace(char: str) -> bool:
    """Mirror ``Character.isWhitespace`` for the strip step."""
    if char in _JAVA_NON_STRIPPED_SPACES:
        return False
    if char in _JAVA_WHITESPACE_EXTRAS:
        return True
    return unicodedata.category(char) in ("Zs", "Zl", "Zp")


def _java_strip(value: str) -> str:
    start = 0
    end = len(value)
    while start < end and _is_java_whitespace(value[start]):
        start += 1
    while end > start and _is_java_whitespace(value[end - 1]):
        end -= 1
    return value[start:end]


def _unsafe_pattern_character(char: str) -> str | None:
    """Classify a pattern code point using explicit Unicode categories."""
    if char in ("\n", "\r"):
        return REASON_NEWLINE
    category = unicodedata.category(char)
    if category == "Cc":
        return REASON_CONTROL_CHARACTER
    if category in ("Cf", "Cs", "Zl", "Zp"):
        return REASON_FORBIDDEN_CHARACTER
    return None


def _is_ascii_digit(char: str) -> bool:
    return "0" <= char <= "9"


def _is_letter(char: str) -> bool:
    return unicodedata.category(char).startswith("L")


@dataclass(frozen=True)
class PatternValidation:
    """Result of the portable dialect check.

    ``pattern`` is the NFC-normalized, stripped form for a valid pattern and
    ``None`` otherwise.  ``reason`` is a stable lower-case code shared with
    Java; it is never shown to the user verbatim.
    """

    valid: bool
    pattern: str | None
    reason: str | None


@dataclass
class _GroupFrame:
    contains_quantifier: bool = False
    contains_alternation: bool = False


def validate_pattern(
    raw_pattern: str | None, *, compile_syntax: bool = True
) -> PatternValidation:
    """Validate one snapshot pattern against the Java/Python dialect.

    ``compile_syntax=False`` is used by the Python gate when the PATTERN
    switch is off: it still performs every structural dialect check but must
    not call ``regex.compile``.  The scanner owns compilation once the switch
    is on.
    """
    if raw_pattern is None:
        return PatternValidation(False, None, REASON_EMPTY)
    pattern = unicodedata.normalize("NFC", _java_strip(raw_pattern))
    if not pattern:
        return PatternValidation(False, None, REASON_EMPTY)
    if len(pattern) > MAX_PATTERN_CHARS:
        return PatternValidation(False, None, REASON_TOO_LONG)
    if "```" in pattern:
        return PatternValidation(False, None, REASON_CODE_FENCE)
    lower = pattern.lower()
    if "<pattern_candidates>" in lower or "</pattern_candidates>" in lower:
        return PatternValidation(False, None, REASON_PROMPT_BOUNDARY)
    for char in pattern:
        unsafe_reason = _unsafe_pattern_character(char)
        if unsafe_reason is not None:
            return PatternValidation(False, None, unsafe_reason)
    structural_reason = _scan(pattern)
    if structural_reason is not None:
        return PatternValidation(False, None, structural_reason)
    if not compile_syntax:
        return PatternValidation(True, pattern, None)
    try:
        compiled = regex.compile(pattern)
    except regex.error:
        return PatternValidation(False, None, REASON_SYNTAX)
    if compiled.search("") is not None:
        return PatternValidation(False, None, REASON_ZERO_WIDTH)
    return PatternValidation(True, pattern, None)


def _scan(pattern: str) -> str | None:
    groups: list[_GroupFrame] = []
    atom_available = False
    last_closed: _GroupFrame | None = None
    index = 0
    while index < len(pattern):
        current = pattern[index]
        if current == "(":
            if index + 1 < len(pattern) and pattern[index + 1] == "?":
                reason = _classify_special_group(pattern, index)
                if reason is not None:
                    return reason
                groups.append(_GroupFrame())
                index += 3
            else:
                groups.append(_GroupFrame())
                index += 1
            atom_available = False
            last_closed = None
            continue
        if current == ")":
            if not groups:
                return REASON_UNCLOSED_GROUP
            frame = groups.pop()
            if groups and (
                frame.contains_quantifier or frame.contains_alternation
            ):
                groups[-1].contains_quantifier |= frame.contains_quantifier
                groups[-1].contains_alternation |= frame.contains_alternation
            last_closed = frame
            atom_available = True
            index += 1
            continue
        if current == "|":
            if groups:
                groups[-1].contains_alternation = True
            atom_available = False
            last_closed = None
            index += 1
            continue
        if current == "[":
            next_index, reason = _scan_character_class(pattern, index)
            if reason is not None:
                return reason
            atom_available = True
            last_closed = None
            index = next_index
            continue
        if current == "\\":
            next_index, atom, reason = _scan_escape(pattern, index)
            if reason is not None:
                return reason
            atom_available = atom
            last_closed = None
            index = next_index
            continue
        if current in "*+?{":
            next_index, reason = _scan_quantifier(
                pattern, index, atom_available, last_closed, groups
            )
            if reason is not None:
                return reason
            atom_available = False
            last_closed = None
            index = next_index
            continue
        if current in "^$":
            atom_available = False
            last_closed = None
            index += 1
            continue
        if current == ".":
            atom_available = True
            last_closed = None
            index += 1
            continue
        # Literal character, including ']', '}' and '-'.
        atom_available = True
        last_closed = None
        index += 1
    if groups:
        return REASON_UNCLOSED_GROUP
    return None


def _classify_special_group(pattern: str, start: int) -> str | None:
    if pattern.startswith(("(?<=", "(?<!", "(?=", "(?!"), start):
        return REASON_LOOKAROUND
    if pattern.startswith("(?:", start):
        return None
    if pattern.startswith("(?P<", start):
        return REASON_NAMED_GROUP
    if pattern.startswith("(?P=", start):
        return REASON_BACKREFERENCE
    if pattern.startswith("(?<", start):
        return REASON_NAMED_GROUP
    if pattern.startswith("(?>", start):
        return REASON_ATOMIC_GROUP
    if pattern.startswith("(?#", start):
        return REASON_COMMENT
    if pattern.startswith("(?(", start):
        return REASON_CONDITIONAL
    if pattern.startswith(("(?R", "(?0"), start):
        return REASON_RECURSION
    if pattern.startswith(("(??{", "(?{"), start):
        return REASON_CODE_EXECUTION
    if start + 2 < len(pattern):
        flag = pattern[start + 2]
        if _is_letter(flag) or flag == "-":
            return REASON_INLINE_FLAGS
    return REASON_UNSUPPORTED_GROUP


def _scan_character_class(pattern: str, start: int) -> tuple[int, str | None]:
    index = start + 1
    if index < len(pattern) and pattern[index] == "^":
        index += 1
    empty = True
    while index < len(pattern):
        current = pattern[index]
        if current == "]":
            if empty:
                return -1, REASON_EMPTY_CHARACTER_CLASS
            return index + 1, None
        if current == "\\":
            if index + 1 >= len(pattern):
                return -1, REASON_UNCLOSED_CLASS
            escaped = pattern[index + 1]
            if "1" <= escaped <= "9":
                return -1, REASON_BACKREFERENCE
            if escaped in ("p", "P"):
                return -1, REASON_UNICODE_PROPERTY
            if escaped not in _ALLOWED_ESCAPES:
                return -1, REASON_UNSUPPORTED_ESCAPE
            index += 2
            empty = False
            continue
        if current == "[":
            if index + 1 < len(pattern) and pattern[index + 1] == ":":
                return -1, REASON_POSIX_CLASS
            return -1, REASON_CHARACTER_CLASS_OPERATION
        if current == "&" and index + 1 < len(pattern) and pattern[index + 1] == "&":
            return -1, REASON_CHARACTER_CLASS_OPERATION
        if current == "-" and index + 1 < len(pattern) and pattern[index + 1] == "-":
            return -1, REASON_CHARACTER_CLASS_OPERATION
        index += 1
        empty = False
    return -1, REASON_UNCLOSED_CLASS


def _scan_escape(pattern: str, start: int) -> tuple[int, bool, str | None]:
    if start + 1 >= len(pattern):
        return -1, False, REASON_DANGLING_ESCAPE
    escaped = pattern[start + 1]
    if "1" <= escaped <= "9":
        return -1, False, REASON_BACKREFERENCE
    if (
        escaped == "k"
        and start + 2 < len(pattern)
        and pattern[start + 2] == "<"
    ):
        return -1, False, REASON_BACKREFERENCE
    if (
        escaped == "g"
        and start + 2 < len(pattern)
        and pattern[start + 2] in ("<", "'")
    ):
        return -1, False, REASON_BACKREFERENCE
    if escaped in ("p", "P"):
        return -1, False, REASON_UNICODE_PROPERTY
    if escaped not in _ALLOWED_ESCAPES:
        return -1, False, REASON_UNSUPPORTED_ESCAPE
    return start + 2, escaped not in ("b", "B"), None


def _scan_quantifier(
    pattern: str,
    start: int,
    atom_available: bool,
    last_closed: _GroupFrame | None,
    groups: list[_GroupFrame],
) -> tuple[int, str | None]:
    if not atom_available:
        return -1, REASON_INVALID_QUANTIFIER
    if last_closed is not None and (
        last_closed.contains_quantifier or last_closed.contains_alternation
    ):
        return -1, REASON_NESTED_QUANTIFIER
    index = start
    current = pattern[index]
    if current in "*+?":
        index += 1
    else:
        index, reason = _parse_brace_quantifier(pattern, start)
        if reason is not None:
            return -1, reason
    if index < len(pattern) and pattern[index] == "?":
        index += 1
    elif index < len(pattern) and pattern[index] == "+":
        return -1, REASON_POSSESSIVE_QUANTIFIER
    if groups:
        groups[-1].contains_quantifier = True
    return index, None


def _parse_brace_quantifier(
    pattern: str, start: int
) -> tuple[int, str | None]:
    index = start + 1
    min_start = index
    minimum = 0
    while index < len(pattern) and _is_ascii_digit(pattern[index]):
        minimum = _bounded_value(minimum, pattern[index])
        index += 1
    if index == min_start:
        return -1, REASON_INVALID_QUANTIFIER
    if index < len(pattern) and pattern[index] == "}":
        maximum = minimum
        index += 1
    elif index < len(pattern) and pattern[index] == ",":
        index += 1
        max_start = index
        maximum = 0
        while index < len(pattern) and _is_ascii_digit(pattern[index]):
            maximum = _bounded_value(maximum, pattern[index])
            index += 1
        if index >= len(pattern) or pattern[index] != "}":
            return -1, REASON_INVALID_QUANTIFIER
        if index == max_start:
            maximum = -1
        index += 1
    else:
        return -1, REASON_INVALID_QUANTIFIER
    if minimum > MAX_QUANTIFIER_BOUND or (
        maximum >= 0
        and (maximum > MAX_QUANTIFIER_BOUND or minimum > maximum)
    ):
        return -1, REASON_QUANTIFIER_RANGE
    return index, None


def _bounded_value(current: int, digit: str) -> int:
    value = current * 10 + (ord(digit) - ord("0"))
    return MAX_QUANTIFIER_BOUND + 1 if value > MAX_QUANTIFIER_BOUND else value


@dataclass(frozen=True)
class PatternCandidate:
    """One changed line matched by one rule; never carries match text."""

    rule_key: str
    rule_version: int
    file_path: str
    line: int


class PatternScanOutcome(str, Enum):
    """Per-rule scanner outcome (executor maps it to a result record)."""

    CANDIDATES = "CANDIDATES"
    NO_MATCH = "NO_MATCH"
    CONTENT_UNAVAILABLE = "CONTENT_UNAVAILABLE"
    FAILED = "FAILED"


_FAILURE_REASONS = frozenset(
    {
        RuleExecutionReason.PATTERN_COMPILE_ERROR,
        RuleExecutionReason.PATTERN_TIMEOUT,
        RuleExecutionReason.PATTERN_BUDGET_EXCEEDED,
    }
)


@dataclass(frozen=True)
class PatternRuleScan:
    """Scanner outcome for one applicable PATTERN rule."""

    rule_key: str
    rule_version: int
    outcome: PatternScanOutcome
    reason: RuleExecutionReason | None
    candidates: tuple[PatternCandidate, ...]
    candidate_count: int
    scanned_lines: int
    elapsed_ms: int

    def __post_init__(self) -> None:
        if self.candidate_count < len(self.candidates):
            raise ValueError("candidate_count cannot be smaller than candidates")
        if self.outcome is PatternScanOutcome.CANDIDATES:
            if not self.candidates or self.reason is not None:
                raise ValueError("CANDIDATES requires candidates and no reason")
        elif self.outcome in (
            PatternScanOutcome.NO_MATCH,
            PatternScanOutcome.CONTENT_UNAVAILABLE,
        ):
            if self.candidates or self.reason is not None:
                raise ValueError("skip outcomes cannot carry candidates or reasons")
        elif self.outcome is PatternScanOutcome.FAILED:
            if self.candidates or self.reason not in _FAILURE_REASONS:
                raise ValueError("FAILED requires a pattern failure reason")

    @property
    def truncated(self) -> bool:
        return self.candidate_count > len(self.candidates)


@dataclass(frozen=True)
class PatternScanResult:
    """Deterministic result of scanning all applicable PATTERN rules."""

    rules: Mapping[tuple[str, int], PatternRuleScan]
    total_candidates: int
    changed_lines: int
    elapsed_ms: int

    def __post_init__(self) -> None:
        submitted = sum(len(scan.candidates) for scan in self.rules.values())
        if submitted != self.total_candidates:
            raise ValueError("total_candidates must equal submitted candidates")
        if set(self.rules) != {
            (scan.rule_key, scan.rule_version) for scan in self.rules.values()
        }:
            raise ValueError("rule mapping keys must match rule identities")


@dataclass(frozen=True)
class PatternScanLimits:
    """Execution-time budgets; production values are exposed via settings."""

    line_timeout_seconds: float = 0.05
    task_budget_seconds: float = 2.0
    max_candidates_per_rule: int = 20
    max_candidates_per_task: int = 50
    max_changed_lines: int = 5000
    max_concurrency: int = 2

    def __post_init__(self) -> None:
        if self.line_timeout_seconds <= 0:
            raise ValueError("line_timeout_seconds must be positive")
        if self.task_budget_seconds < 0:
            raise ValueError("task_budget_seconds cannot be negative")
        if self.max_candidates_per_rule < 1:
            raise ValueError("max_candidates_per_rule must be at least 1")
        if self.max_candidates_per_task < 1:
            raise ValueError("max_candidates_per_task must be at least 1")
        if self.max_changed_lines < 1:
            raise ValueError("max_changed_lines must be at least 1")
        if not 1 <= self.max_concurrency <= 2:
            raise ValueError("max_concurrency must be between 1 and 2")


DEFAULT_PATTERN_SCAN_LIMITS = PatternScanLimits()


class _PatternProcessGate:
    """Process-wide concurrency gate shared by every event loop.

    The design freezes the PATTERN scan cap at two per Python process, not
    two per task or two per event loop.  A ``threading.Condition`` is used
    instead of ``asyncio.Semaphore`` because the latter is bound to a single
    event loop and would give every loop its own budget.

    ``limit == 2`` is the normal shared mode: at most two scans run.  A
    ``limit == 1`` caller is exclusive: it waits for all running scans and
    blocks new ones.  Waiting exclusives also block new shared scans so a
    rare ``limit == 1`` scan cannot starve behind a stream of shared scans.
    """

    _MAX = 2

    def __init__(self) -> None:
        self._condition = threading.Condition()
        self._active = 0
        self._exclusive = False
        self._exclusive_waiters = 0

    def acquire(self, limit: int) -> None:
        if limit not in (1, self._MAX):
            raise ValueError("max_concurrency must be between 1 and 2")
        with self._condition:
            if limit == 1:
                self._exclusive_waiters += 1
                try:
                    while self._exclusive or self._active:
                        self._condition.wait()
                    self._exclusive = True
                    self._active = 1
                finally:
                    self._exclusive_waiters -= 1
                    self._condition.notify_all()
                return
            while (
                self._exclusive
                or self._exclusive_waiters
                or self._active >= self._MAX
            ):
                self._condition.wait()
            self._active += 1

    def release(self, limit: int) -> None:
        if limit not in (1, self._MAX):
            raise ValueError("max_concurrency must be between 1 and 2")
        with self._condition:
            if limit == 1:
                if not self._exclusive:
                    raise RuntimeError("PATTERN permit released without owner")
                self._exclusive = False
                self._active = 0
            else:
                if self._exclusive or self._active <= 0:
                    raise RuntimeError("PATTERN permit released without owner")
                self._active -= 1
            self._condition.notify_all()


_PATTERN_PROCESS_GATE = _PatternProcessGate()


@dataclass(frozen=True)
class _FileScanData:
    path: str
    lines: tuple[str, ...]
    changed_lines: tuple[int, ...]
    usable: bool


def _content_usable(file_context: FileContext) -> bool:
    # A truncated payload is fail-closed: never scan half a file.  Both the
    # context and its attached content model carry the explicit flag.
    if file_context.content_truncated:
        return False
    if not file_context.content_available or file_context.content is None:
        return False
    if file_context.content.content_truncated:
        return False
    return file_context.content.content is not None


def _build_file_data(
    file_context: FileContext, path: str
) -> _FileScanData:
    if not _content_usable(file_context):
        return _FileScanData(path, (), (), False)
    content = file_context.content
    assert content is not None and content.content is not None
    lines = tuple(split_lines(content.content))
    if not lines:
        # Content exists but has no lines; §9.5 treats this as unavailable.
        return _FileScanData(path, (), (), False)
    changed: set[int] = set()
    for changed_range in file_context.file_diff.changed_ranges:
        start = max(1, changed_range.start_line)
        end = min(changed_range.end_line, len(lines))
        if end >= start:
            changed.update(range(start, end + 1))
    return _FileScanData(path, lines, tuple(sorted(changed)), True)


def _elapsed_ms(started: float) -> int:
    return max(0, int((time.monotonic() - started) * 1000))


def _failed_scan(
    rule: RuleSpec,
    reason: RuleExecutionReason,
    *,
    scanned_lines: int,
    elapsed_ms: int,
) -> PatternRuleScan:
    return PatternRuleScan(
        rule_key=rule.rule_key,
        rule_version=rule.rule_version,
        outcome=PatternScanOutcome.FAILED,
        reason=reason,
        candidates=(),
        candidate_count=0,
        scanned_lines=scanned_lines,
        elapsed_ms=elapsed_ms,
    )


def _scan_rule(
    rule: RuleSpec,
    file_data: tuple[_FileScanData, ...],
    limits: PatternScanLimits,
    deadline: float,
) -> tuple[PatternRuleScan, bool]:
    """Scan one applicable rule; ``True`` means the task budget ran out."""
    started = time.monotonic()
    usable = tuple(data for data in file_data if data.usable)
    if not usable:
        return (
            PatternRuleScan(
                rule_key=rule.rule_key,
                rule_version=rule.rule_version,
                outcome=PatternScanOutcome.CONTENT_UNAVAILABLE,
                reason=None,
                candidates=(),
                candidate_count=0,
                scanned_lines=0,
                elapsed_ms=_elapsed_ms(started),
            ),
            False,
        )
    unavailable_files = len(file_data) - len(usable)
    if unavailable_files:
        # Counts only: never log source text, file content or match text.
        logger.debug(
            "PATTERN rule %s v%d skipped %d unavailable file(s)",
            rule.rule_key,
            rule.rule_version,
            unavailable_files,
        )

    if not rule.pattern:
        return (
            _failed_scan(
                rule,
                RuleExecutionReason.PATTERN_COMPILE_ERROR,
                scanned_lines=0,
                elapsed_ms=_elapsed_ms(started),
            ),
            False,
        )
    try:
        compiled = regex.compile(rule.pattern)
    except regex.error:
        return (
            _failed_scan(
                rule,
                RuleExecutionReason.PATTERN_COMPILE_ERROR,
                scanned_lines=0,
                elapsed_ms=_elapsed_ms(started),
            ),
            False,
        )

    targets = sorted(
        (
            (data.path, line, data.lines[line - 1])
            for data in usable
            for line in data.changed_lines
        ),
        key=lambda item: (item[0], item[1]),
    )
    if not targets:
        # Content is available but this PR only deleted lines for this file
        # set.  The scan completed with zero candidates; compilation already
        # ran, so a broken pattern is still exposed as COMPILE_ERROR above.
        return (
            PatternRuleScan(
                rule_key=rule.rule_key,
                rule_version=rule.rule_version,
                outcome=PatternScanOutcome.NO_MATCH,
                reason=None,
                candidates=(),
                candidate_count=0,
                scanned_lines=0,
                elapsed_ms=_elapsed_ms(started),
            ),
            False,
        )

    found: list[PatternCandidate] = []
    found_count = 0
    scanned_lines = 0
    for path, line, text in targets:
        remaining = deadline - time.monotonic()
        if remaining <= 0:
            return (
                _failed_scan(
                    rule,
                    RuleExecutionReason.PATTERN_BUDGET_EXCEEDED,
                    scanned_lines=scanned_lines,
                    elapsed_ms=_elapsed_ms(started),
                ),
                True,
            )
        budget_limited = remaining < limits.line_timeout_seconds
        timeout = min(limits.line_timeout_seconds, remaining)
        try:
            match = compiled.search(text, timeout=timeout)
        except TimeoutError:
            reason = (
                RuleExecutionReason.PATTERN_BUDGET_EXCEEDED
                if budget_limited
                else RuleExecutionReason.PATTERN_TIMEOUT
            )
            return (
                _failed_scan(
                    rule,
                    reason,
                    scanned_lines=scanned_lines,
                    elapsed_ms=_elapsed_ms(started),
                ),
                budget_limited,
            )
        scanned_lines += 1
        if match is not None and match.start() != match.end():
            found_count += 1
            if len(found) < limits.max_candidates_per_rule:
                found.append(
                    PatternCandidate(
                        rule_key=rule.rule_key,
                        rule_version=rule.rule_version,
                        file_path=path,
                        line=line,
                    )
                )
    elapsed = _elapsed_ms(started)
    if found_count == 0:
        return (
            PatternRuleScan(
                rule_key=rule.rule_key,
                rule_version=rule.rule_version,
                outcome=PatternScanOutcome.NO_MATCH,
                reason=None,
                candidates=(),
                candidate_count=0,
                scanned_lines=scanned_lines,
                elapsed_ms=elapsed,
            ),
            time.monotonic() >= deadline,
        )
    if found_count > len(found):
        # Candidate soft truncation is visible in logs only; it is not a
        # failure unless every candidate for the rule was dropped.
        logger.debug(
            "PATTERN rule %s v%d truncated candidates %d -> %d",
            rule.rule_key,
            rule.rule_version,
            found_count,
            len(found),
        )
    if not found:
        return (
            _failed_scan(
                rule,
                RuleExecutionReason.PATTERN_BUDGET_EXCEEDED,
                scanned_lines=scanned_lines,
                elapsed_ms=elapsed,
            ),
            False,
        )
    return (
        PatternRuleScan(
            rule_key=rule.rule_key,
            rule_version=rule.rule_version,
            outcome=PatternScanOutcome.CANDIDATES,
            reason=None,
            candidates=tuple(found),
            candidate_count=found_count,
            scanned_lines=scanned_lines,
            elapsed_ms=elapsed,
        ),
        time.monotonic() >= deadline,
    )


def scan_pattern_candidates(
    gate: RuleGateResult,
    context: CodeContext | None,
    limits: PatternScanLimits = DEFAULT_PATTERN_SCAN_LIMITS,
) -> PatternScanResult:
    """Scan changed head-side lines for every applicable PATTERN rule.

    The function is synchronous and pure.  Rules that the applicability
    layer rejects are omitted; the executor handles those decisions itself.
    Once the task budget is exhausted, the current and all remaining rules
    fail with ``PATTERN_BUDGET_EXCEEDED`` instead of being reported as
    ``NO_MATCH``.
    """
    started = time.monotonic()
    pattern_rules = tuple(
        sorted(
            (
                rule
                for rule in gate.executable_items
                if rule.detection_type is RuleDetectionType.PATTERN
            ),
            key=lambda rule: (rule.rule_key, rule.rule_version),
        )
    )
    if not pattern_rules:
        return PatternScanResult(
            rules={},
            total_candidates=0,
            changed_lines=0,
            elapsed_ms=0,
        )

    file_index: dict[str, FileContext] = {}
    for path, file_context in usable_files(context):
        file_index.setdefault(path, file_context)

    applications: list[tuple[RuleSpec, tuple[_FileScanData, ...]]] = []
    file_cache: dict[str, _FileScanData] = {}
    for rule in pattern_rules:
        decision = decide(rule, context)
        if not decision.applies:
            continue
        matched: list[_FileScanData] = []
        seen_paths: set[str] = set()
        for path in decision.matched_paths:
            if path in seen_paths:
                # The diff contract keeps paths unique; this defensive
                # dedupe preserves one candidate per file/line even for a
                # malformed context with duplicate file entries.
                continue
            seen_paths.add(path)
            file_context = file_index.get(path)
            if file_context is None:
                continue
            data = file_cache.get(path)
            if data is None:
                data = _build_file_data(file_context, path)
                file_cache[path] = data
            matched.append(data)
        if matched:
            applications.append((rule, tuple(matched)))

    changed_lines = len(
        {
            (data.path, line)
            for _, files in applications
            for data in files
            for line in data.changed_lines
        }
    )

    if changed_lines > limits.max_changed_lines:
        elapsed = _elapsed_ms(started)
        logger.warning(
            "PATTERN scan failed: %d changed lines exceeds %d",
            changed_lines,
            limits.max_changed_lines,
        )
        failed = {
            (rule.rule_key, rule.rule_version): _failed_scan(
                rule,
                RuleExecutionReason.PATTERN_BUDGET_EXCEEDED,
                scanned_lines=0,
                elapsed_ms=elapsed,
            )
            for rule, _ in applications
        }
        return PatternScanResult(
            rules=failed,
            total_candidates=0,
            changed_lines=changed_lines,
            elapsed_ms=elapsed,
        )

    deadline = started + limits.task_budget_seconds
    scans: list[PatternRuleScan] = []
    budget_exhausted = False
    for rule, files in applications:
        if budget_exhausted:
            scans.append(
                _failed_scan(
                    rule,
                    RuleExecutionReason.PATTERN_BUDGET_EXCEEDED,
                    scanned_lines=0,
                    elapsed_ms=0,
                )
            )
            continue
        scan, exhausted = _scan_rule(rule, files, limits, deadline)
        scans.append(scan)
        if exhausted:
            budget_exhausted = True

    remaining_task_budget = limits.max_candidates_per_task
    selected: dict[tuple[str, int], PatternRuleScan] = {}
    for scan in scans:
        identity = (scan.rule_key, scan.rule_version)
        if scan.outcome is not PatternScanOutcome.CANDIDATES:
            selected[identity] = scan
            continue
        take = min(len(scan.candidates), remaining_task_budget)
        if take <= 0:
            selected[identity] = replace(
                scan,
                outcome=PatternScanOutcome.FAILED,
                reason=RuleExecutionReason.PATTERN_BUDGET_EXCEEDED,
                candidates=(),
            )
            continue
        remaining_task_budget -= take
        selected[identity] = replace(scan, candidates=scan.candidates[:take])

    total_candidates = sum(
        len(scan.candidates) for scan in selected.values()
    )
    return PatternScanResult(
        rules=selected,
        total_candidates=total_candidates,
        changed_lines=changed_lines,
        elapsed_ms=_elapsed_ms(started),
    )


def _scan_with_process_permit(
    gate: RuleGateResult,
    context: CodeContext | None,
    limits: PatternScanLimits,
) -> PatternScanResult:
    """Acquire the process gate in the worker thread, then scan.

    Acquiring must not happen on the event loop: a busy gate would block
    FastAPI while a scan waits.  Acquire and release live in the same worker
    call so an exception, a scanner-internal timeout or cancellation of the
    awaiting coroutine cannot leak a permit.  Cancellation only stops the
    await; the worker still reaches ``finally`` and releases the permit.
    """
    _PATTERN_PROCESS_GATE.acquire(limits.max_concurrency)
    try:
        return scan_pattern_candidates(gate, context, limits)
    finally:
        _PATTERN_PROCESS_GATE.release(limits.max_concurrency)


async def scan_pattern_candidates_async(
    gate: RuleGateResult,
    context: CodeContext | None,
    limits: PatternScanLimits = DEFAULT_PATTERN_SCAN_LIMITS,
) -> PatternScanResult:
    """Run the synchronous scanner in a worker thread under the process cap."""
    return await asyncio.to_thread(
        _scan_with_process_permit, gate, context, limits
    )


__all__ = [
    "DEFAULT_PATTERN_SCAN_LIMITS",
    "MAX_PATTERN_CHARS",
    "MAX_QUANTIFIER_BOUND",
    "PatternCandidate",
    "PatternRuleScan",
    "PatternScanLimits",
    "PatternScanOutcome",
    "PatternScanResult",
    "PatternValidation",
    "scan_pattern_candidates",
    "scan_pattern_candidates_async",
    "validate_pattern",
]
