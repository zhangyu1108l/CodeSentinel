"""Deterministic PATTERN scanning tests (Phase 13.0-C)."""

import asyncio
import logging
import threading
import time

import pytest
import regex

from app.rules import pattern as pattern_module
from app.rules.gate import RuleGateResult, evaluate_rules_gate
from app.rules.models import RuleSnapshotStatus
from app.rules.pattern import (
    PatternRuleScan,
    PatternScanLimits,
    PatternScanOutcome,
    PatternScanResult,
    scan_pattern_candidates,
    scan_pattern_candidates_async,
)
from app.rules.result_models import RuleExecutionReason
from app.context.code_context_builder import CodeContextBuilder
from app.schemas.code_context import CodeContext, FileStatus
from app.schemas.pr_context import PrContext
from tests.rule_execution_helpers import (
    make_file_context,
    make_payload,
    make_rule,
)


def pattern_rule(**overrides):
    data = {
        "detection_type": "PATTERN",
        "pattern": "TODO",
        "title": "Find TODO markers",
        "description": "Changed lines must not keep TODO markers.",
        "instruction": "Flag TODO markers in changed lines.",
    }
    data.update(overrides)
    return make_rule(**data)


def gate_for(*rules):
    return evaluate_rules_gate(
        True,
        make_payload(list(rules)),
        task_id=1,
        repository="owner/repo",
    )


def raw_gate(*rules):
    return RuleGateResult(
        enabled=True,
        status=RuleSnapshotStatus.READY,
        unavailable_reason=None,
        executable_items=tuple(rules),
    )


def context_with(
    content,
    changed_ranges=(),
    *,
    path="src/A.java",
    status=FileStatus.MODIFIED,
    content_available=None,
):
    return CodeContext(
        repository="owner/repo",
        pr_number=42,
        files=[
            make_file_context(
                path,
                status,
                content=content,
                changed_ranges=changed_ranges,
                content_available=content_available,
            )
        ],
    )


def only_scan(result):
    assert len(result.rules) == 1
    return next(iter(result.rules.values()))


def empty_scan_result():
    return PatternScanResult(
        rules={},
        total_candidates=0,
        changed_lines=0,
        elapsed_ms=0,
    )


def test_scans_only_changed_head_side_lines():
    result = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with("TODO first\nclean\nTODO third\nclean", [(1, 2)]),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.CANDIDATES
    assert [(item.file_path, item.line) for item in scan.candidates] == [
        ("src/A.java", 1)
    ]
    assert scan.candidate_count == 1
    assert scan.scanned_lines == 2


def test_crlf_and_lone_cr_follow_the_git_line_model():
    result = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with("one\r\ntwo\rTODO\r\n", [(3, 3)]),
    )
    scan = only_scan(result)
    assert [item.line for item in scan.candidates] == [3]


def test_renamed_file_uses_the_new_path():
    result = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with(
            "TODO\n",
            [(1, 1)],
            path="src/New.java",
            status=FileStatus.RENAMED,
        ),
    )
    scan = only_scan(result)
    assert scan.candidates[0].file_path == "src/New.java"


def test_removed_file_is_not_scanned():
    result = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with(
            "TODO\n",
            [(1, 1)],
            path="src/Gone.java",
            status=FileStatus.REMOVED,
        ),
    )
    assert result.rules == {}
    assert result.total_candidates == 0
    assert result.changed_lines == 0


def test_all_matched_content_unavailable_is_not_no_match():
    result = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with("TODO\n", [(1, 1)], content_available=False),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.CONTENT_UNAVAILABLE
    assert scan.reason is None
    assert scan.candidates == ()


def test_zero_line_content_is_content_unavailable():
    result = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with("", []),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.CONTENT_UNAVAILABLE


def build_real_context(*, content_truncated):
    return CodeContextBuilder().build(
        PrContext.model_validate(
            {
                "taskId": 1,
                "owner": "owner",
                "repo": "repo",
                "prNumber": 42,
                "commitSha": "abc123",
                "files": [
                    {
                        "path": "src/A.java",
                        "status": "modified",
                        "additions": 1,
                        "deletions": 1,
                        "changes": 2,
                        "patch": "@@ -1,1 +1,1 @@\n-old\n+TODO",
                        "content_available": True,
                        "content_truncated": content_truncated,
                        "content": "TODO\n",
                    }
                ],
            }
        )
    )


def test_real_builder_truncated_true_is_fail_closed():
    context = build_real_context(content_truncated=True)
    file_context = context.files[0]
    assert file_context.content is not None
    assert file_context.content.content_truncated is True
    assert file_context.content_truncated is True

    result = scan_pattern_candidates(gate_for(pattern_rule()), context)
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.CONTENT_UNAVAILABLE
    assert scan.candidates == ()
    assert scan.candidate_count == 0
    assert scan.scanned_lines == 0


def test_real_builder_truncated_false_scans_normally():
    context = build_real_context(content_truncated=False)
    file_context = context.files[0]
    assert file_context.content is not None
    assert file_context.content.content_truncated is False
    assert file_context.content_truncated is False

    result = scan_pattern_candidates(gate_for(pattern_rule()), context)
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.CANDIDATES
    assert [(item.file_path, item.line) for item in scan.candidates] == [
        ("src/A.java", 1)
    ]
    assert scan.scanned_lines == 1


@pytest.mark.parametrize("flag", ["file_context", "file_content"])
def test_either_truncation_flag_is_fail_closed(flag):
    context = context_with("TODO\n", [(1, 1)])
    file_context = context.files[0]
    assert file_context.content is not None
    if flag == "file_context":
        file_context.content_truncated = True
    else:
        file_context.content.content_truncated = True
    result = scan_pattern_candidates(gate_for(pattern_rule()), context)
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.CONTENT_UNAVAILABLE
    assert scan.candidates == ()


def test_partially_unavailable_files_scan_available_ones():
    files = [
        make_file_context(
            "src/A.java", content="TODO\n", changed_ranges=[(1, 1)]
        ),
        make_file_context(
            "src/B.java",
            content="TODO\n",
            changed_ranges=[(1, 1)],
            content_available=False,
        ),
    ]
    result = scan_pattern_candidates(
        gate_for(pattern_rule()),
        CodeContext(repository="owner/repo", pr_number=42, files=files),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.CANDIDATES
    assert [item.file_path for item in scan.candidates] == ["src/A.java"]


def test_partial_unavailable_files_are_logged_without_content(caplog):
    caplog.set_level(logging.DEBUG, logger="app.rules.pattern")
    secret_marker = "SECRET_SOURCE_MARKER"
    files = [
        make_file_context(
            "src/A.java", content="TODO\n", changed_ranges=[(1, 1)]
        ),
        make_file_context(
            "src/B.java",
            content=f"{secret_marker}\n",
            changed_ranges=[(1, 1)],
            content_available=False,
        ),
    ]
    scan_pattern_candidates(
        gate_for(pattern_rule()),
        CodeContext(repository="owner/repo", pr_number=42, files=files),
    )
    assert "skipped 1 unavailable file(s)" in caplog.text
    assert secret_marker not in caplog.text
    assert "TODO" not in caplog.text


def test_pure_deletion_with_available_content_is_no_match():
    result = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with("TODO\n", []),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.NO_MATCH
    assert scan.scanned_lines == 0


def test_overlapping_ranges_are_deduplicated():
    result = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with(
            "TODO\nTODO\nTODO\nTODO\nTODO\n",
            [(1, 3), (2, 4)],
        ),
    )
    scan = only_scan(result)
    assert [item.line for item in scan.candidates] == [1, 2, 3, 4]
    assert scan.candidate_count == 4


def test_duplicate_file_contexts_do_not_duplicate_candidates():
    file_context = make_file_context(
        "src/A.java", content="TODO\n", changed_ranges=[(1, 1)]
    )
    context = CodeContext(
        repository="owner/repo",
        pr_number=42,
        files=[file_context, file_context],
    )
    result = scan_pattern_candidates(gate_for(pattern_rule()), context)
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.CANDIDATES
    assert [(item.file_path, item.line) for item in scan.candidates] == [
        ("src/A.java", 1)
    ]
    assert scan.candidate_count == 1


def test_no_match_is_reported_as_no_match():
    result = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with("clean\n", [(1, 1)]),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.NO_MATCH
    assert scan.reason is None
    assert scan.candidate_count == 0


def test_zero_length_matches_are_ignored():
    rule = pattern_rule(pattern="a*")
    result = scan_pattern_candidates(
        raw_gate(rule),
        context_with("bbb\n", [(1, 1)]),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.NO_MATCH


def test_per_rule_candidate_cap_keeps_the_first_candidates():
    result = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with(
            "\n".join(["TODO"] * 25) + "\n",
            [(1, 25)],
        ),
        PatternScanLimits(
            max_candidates_per_rule=20,
            max_candidates_per_task=50,
        ),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.CANDIDATES
    assert scan.candidate_count == 25
    assert len(scan.candidates) == 20
    assert scan.truncated is True
    assert [item.line for item in scan.candidates] == list(range(1, 21))


def test_task_candidate_cap_fails_a_rule_with_zero_submitted_candidates():
    first = pattern_rule(rule_key="PROJ-A-001", rule_version=1)
    second = pattern_rule(rule_key="PROJ-B-001", rule_version=1)
    result = scan_pattern_candidates(
        gate_for(first, second),
        context_with("\n".join(["TODO"] * 10) + "\n", [(1, 10)]),
        PatternScanLimits(
            max_candidates_per_rule=10,
            max_candidates_per_task=5,
        ),
    )
    first_scan = result.rules[("PROJ-A-001", 1)]
    second_scan = result.rules[("PROJ-B-001", 1)]
    assert first_scan.outcome is PatternScanOutcome.CANDIDATES
    assert len(first_scan.candidates) == 5
    assert second_scan.outcome is PatternScanOutcome.FAILED
    assert second_scan.reason is RuleExecutionReason.PATTERN_BUDGET_EXCEEDED
    assert second_scan.candidates == ()
    assert second_scan.candidate_count == 10
    assert result.total_candidates == 5


def test_changed_line_cap_fails_all_applicable_rules_before_scanning():
    result = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with("TODO\nTODO\nTODO\nTODO\n", [(1, 4)]),
        PatternScanLimits(max_changed_lines=3),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.FAILED
    assert scan.reason is RuleExecutionReason.PATTERN_BUDGET_EXCEEDED
    assert scan.candidates == ()
    assert result.changed_lines == 4


def test_default_changed_line_cap_boundary_is_5000():
    within = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with("clean\n" * 5000, [(1, 5000)]),
    )
    assert only_scan(within).outcome is PatternScanOutcome.NO_MATCH
    assert within.changed_lines == 5000

    over = scan_pattern_candidates(
        gate_for(pattern_rule()),
        context_with("clean\n" * 5001, [(1, 5001)]),
    )
    scan = only_scan(over)
    assert scan.outcome is PatternScanOutcome.FAILED
    assert scan.reason is RuleExecutionReason.PATTERN_BUDGET_EXCEEDED
    assert over.changed_lines == 5001


def test_default_task_candidate_cap_is_50():
    rules = [
        pattern_rule(rule_key=f"PROJ-{letter}-001", rule_version=1)
        for letter in "ABCD"
    ]
    result = scan_pattern_candidates(
        gate_for(*rules),
        context_with("\n".join(["TODO"] * 20) + "\n", [(1, 20)]),
    )
    counts = {
        key: len(scan.candidates) for key, scan in result.rules.items()
    }
    assert counts == {
        ("PROJ-A-001", 1): 20,
        ("PROJ-B-001", 1): 20,
        ("PROJ-C-001", 1): 10,
        ("PROJ-D-001", 1): 0,
    }
    assert result.total_candidates == 50
    assert (
        result.rules[("PROJ-D-001", 1)].outcome
        is PatternScanOutcome.FAILED
    )
    assert (
        result.rules[("PROJ-D-001", 1)].reason
        is RuleExecutionReason.PATTERN_BUDGET_EXCEEDED
    )


def test_compile_error_maps_to_pattern_compile_error(monkeypatch):
    def fail(_pattern):
        raise regex.error("synthetic")

    monkeypatch.setattr(pattern_module.regex, "compile", fail)
    result = scan_pattern_candidates(
        raw_gate(pattern_rule()),
        context_with("TODO\n", [(1, 1)]),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.FAILED
    assert scan.reason is RuleExecutionReason.PATTERN_COMPILE_ERROR


def test_compile_error_wins_over_zero_changed_lines(monkeypatch):
    def fail(_pattern):
        raise regex.error("synthetic")

    monkeypatch.setattr(pattern_module.regex, "compile", fail)
    result = scan_pattern_candidates(
        raw_gate(pattern_rule()),
        context_with("clean\n", []),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.FAILED
    assert scan.reason is RuleExecutionReason.PATTERN_COMPILE_ERROR
    assert scan.scanned_lines == 0


def test_content_unavailable_wins_over_compile_error(monkeypatch):
    called = False

    def fail(_pattern):
        nonlocal called
        called = True
        raise regex.error("synthetic")

    monkeypatch.setattr(pattern_module.regex, "compile", fail)
    result = scan_pattern_candidates(
        raw_gate(pattern_rule()),
        context_with("TODO\n", [(1, 1)], content_available=False),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.CONTENT_UNAVAILABLE
    assert scan.reason is None
    assert called is False


class _RaisingPattern:
    def search(self, _text, timeout=None):
        assert timeout is not None
        raise TimeoutError


def test_line_timeout_maps_to_pattern_timeout(monkeypatch):
    monkeypatch.setattr(
        pattern_module.regex, "compile", lambda _pattern: _RaisingPattern()
    )
    result = scan_pattern_candidates(
        raw_gate(pattern_rule()),
        context_with("TODO\n", [(1, 1)]),
        PatternScanLimits(line_timeout_seconds=0.05, task_budget_seconds=2),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.FAILED
    assert scan.reason is RuleExecutionReason.PATTERN_TIMEOUT


def test_budget_limited_timeout_maps_to_budget_exceeded(monkeypatch):
    monkeypatch.setattr(
        pattern_module.regex, "compile", lambda _pattern: _RaisingPattern()
    )
    result = scan_pattern_candidates(
        raw_gate(pattern_rule()),
        context_with("TODO\n", [(1, 1)]),
        PatternScanLimits(
            line_timeout_seconds=10.0, task_budget_seconds=0.001
        ),
    )
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.FAILED
    assert scan.reason is RuleExecutionReason.PATTERN_BUDGET_EXCEEDED


def test_exhausted_task_budget_never_masquerades_as_no_match():
    first = pattern_rule(rule_key="PROJ-A-001", rule_version=1)
    second = pattern_rule(rule_key="PROJ-B-001", rule_version=1)
    result = scan_pattern_candidates(
        gate_for(first, second),
        context_with("TODO\n", [(1, 1)]),
        PatternScanLimits(task_budget_seconds=0),
    )
    assert {scan.outcome for scan in result.rules.values()} == {
        PatternScanOutcome.FAILED
    }
    assert {
        scan.reason for scan in result.rules.values()
    } == {RuleExecutionReason.PATTERN_BUDGET_EXCEEDED}


def test_async_wrapper_enforces_process_concurrency_cap(monkeypatch):
    active = 0
    maximum = 0
    lock = threading.Lock()

    def fake_scan(gate, context, limits):
        nonlocal active, maximum
        with lock:
            active += 1
            maximum = max(maximum, active)
        try:
            time.sleep(0.02)
            return empty_scan_result()
        finally:
            with lock:
                active -= 1

    monkeypatch.setattr(
        pattern_module, "scan_pattern_candidates", fake_scan
    )
    gate = raw_gate()

    async def run_all():
        return await asyncio.gather(
            *[
                scan_pattern_candidates_async(
                    gate,
                    None,
                    PatternScanLimits(max_concurrency=2),
                )
                for _ in range(6)
            ]
        )

    results = asyncio.run(run_all())
    assert len(results) == 6
    assert maximum == 2


def test_process_gate_is_shared_across_event_loops(monkeypatch):
    active = 0
    maximum = 0
    condition = threading.Condition()
    release = threading.Event()
    start_second = threading.Event()
    started = {
        "loop-a": threading.Event(),
        "loop-b": threading.Event(),
    }

    def fake_scan(gate, context, limits):
        nonlocal active, maximum
        label = context
        with condition:
            active += 1
            maximum = max(maximum, active)
            started[label].set()
            condition.notify_all()
        try:
            assert release.wait(timeout=5)
            return empty_scan_result()
        finally:
            with condition:
                active -= 1
                condition.notify_all()

    monkeypatch.setattr(
        pattern_module, "scan_pattern_candidates", fake_scan
    )
    errors: list[BaseException] = []

    def run_loop(label):
        async def run():
            first = asyncio.create_task(
                scan_pattern_candidates_async(
                    raw_gate(),
                    label,
                    PatternScanLimits(max_concurrency=2),
                )
            )
            assert await asyncio.to_thread(started[label].wait, 5)
            await asyncio.to_thread(start_second.wait, 5)
            second = asyncio.create_task(
                scan_pattern_candidates_async(
                    raw_gate(),
                    label,
                    PatternScanLimits(max_concurrency=2),
                )
            )
            return await asyncio.gather(first, second)

        try:
            asyncio.run(run())
        except BaseException as error:  # surfaced by the asserting thread
            errors.append(error)

    threads = [
        threading.Thread(
            target=run_loop, args=(label,), name=f"pattern-{label}"
        )
        for label in ("loop-a", "loop-b")
    ]
    try:
        for thread in threads:
            thread.start()
        # One scan from each loop is already running, so a per-loop
        # semaphore would now admit two more scans (four in total).
        assert started["loop-a"].wait(timeout=5)
        assert started["loop-b"].wait(timeout=5)
        with condition:
            while active < 2:
                assert condition.wait(timeout=5)
        start_second.set()
        time.sleep(0.2)
        with condition:
            assert maximum == 2
            assert active == 2
    finally:
        start_second.set()
        release.set()
        for thread in threads:
            thread.join(timeout=5)
    assert not errors
    assert not any(thread.is_alive() for thread in threads)


def test_limit_one_is_exclusive(monkeypatch):
    active = 0
    maximum = 0
    release = threading.Event()
    started = threading.Event()
    lock = threading.Lock()

    def fake_scan(gate, context, limits):
        nonlocal active, maximum
        with lock:
            active += 1
            maximum = max(maximum, active)
            started.set()
        try:
            assert release.wait(timeout=5)
            return empty_scan_result()
        finally:
            with lock:
                active -= 1

    monkeypatch.setattr(
        pattern_module, "scan_pattern_candidates", fake_scan
    )

    async def run_all():
        first = asyncio.create_task(
            scan_pattern_candidates_async(
                raw_gate(), None, PatternScanLimits(max_concurrency=1)
            )
        )
        assert await asyncio.to_thread(started.wait, 5)
        others = [
            asyncio.create_task(
                scan_pattern_candidates_async(
                    raw_gate(), None, PatternScanLimits(max_concurrency=1)
                )
            )
            for _ in range(3)
        ]
        try:
            await asyncio.sleep(0.2)
            assert maximum == 1
        finally:
            release.set()
        return await asyncio.gather(first, *others)

    assert len(asyncio.run(run_all())) == 4
    assert maximum == 1


def test_scan_limits_reject_concurrency_above_two():
    with pytest.raises(ValueError, match="max_concurrency"):
        PatternScanLimits(max_concurrency=3)


def test_failed_async_scan_releases_process_permit(monkeypatch):
    attempts = 0
    active = 0
    maximum = 0
    lock = threading.Lock()

    def flaky_scan(gate, context, limits):
        nonlocal attempts, active, maximum
        with lock:
            attempts += 1
            if attempts == 1:
                raise RuntimeError("synthetic scan failure")
            active += 1
            maximum = max(maximum, active)
        try:
            time.sleep(0.02)
            return empty_scan_result()
        finally:
            with lock:
                active -= 1

    monkeypatch.setattr(
        pattern_module, "scan_pattern_candidates", flaky_scan
    )

    with pytest.raises(RuntimeError, match="synthetic scan failure"):
        asyncio.run(
            scan_pattern_candidates_async(
                raw_gate(), None, PatternScanLimits()
            )
        )

    async def run_all():
        return await asyncio.gather(
            *[
                scan_pattern_candidates_async(
                    raw_gate(), None, PatternScanLimits()
                )
                for _ in range(4)
            ]
        )

    assert len(asyncio.run(run_all())) == 4
    assert attempts == 5
    assert maximum == 2


def test_cancelled_async_scan_releases_process_permit(monkeypatch):
    started = threading.Event()
    release = threading.Event()
    finished = threading.Event()

    def blocking_scan(gate, context, limits):
        started.set()
        try:
            assert release.wait(timeout=5)
            return empty_scan_result()
        finally:
            finished.set()

    monkeypatch.setattr(
        pattern_module, "scan_pattern_candidates", blocking_scan
    )

    async def cancel_running_scan():
        task = asyncio.create_task(
            scan_pattern_candidates_async(
                raw_gate(), None, PatternScanLimits()
            )
        )
        assert await asyncio.to_thread(started.wait, 5)
        task.cancel()
        with pytest.raises(asyncio.CancelledError):
            await task
        # The worker cannot be cancelled; let it finish before the loop
        # shuts down its default executor.
        release.set()
        assert await asyncio.to_thread(finished.wait, 5)

    asyncio.run(cancel_running_scan())

    active = 0
    maximum = 0
    lock = threading.Lock()

    def counting_scan(gate, context, limits):
        nonlocal active, maximum
        with lock:
            active += 1
            maximum = max(maximum, active)
        try:
            time.sleep(0.02)
            return empty_scan_result()
        finally:
            with lock:
                active -= 1

    monkeypatch.setattr(
        pattern_module, "scan_pattern_candidates", counting_scan
    )

    async def run_all():
        return await asyncio.gather(
            *[
                scan_pattern_candidates_async(
                    raw_gate(), None, PatternScanLimits()
                )
                for _ in range(4)
            ]
        )

    assert len(asyncio.run(run_all())) == 4
    assert maximum == 2


def test_scan_result_is_deterministic_and_sorted():
    first = pattern_rule(rule_key="PROJ-B-001", rule_version=1)
    second = pattern_rule(rule_key="PROJ-A-001", rule_version=1)
    context = CodeContext(
        repository="owner/repo",
        pr_number=42,
        files=[
            make_file_context(
                "src/B.java", content="TODO\n", changed_ranges=[(1, 1)]
            ),
            make_file_context(
                "src/A.java", content="TODO\n", changed_ranges=[(1, 1)]
            ),
        ],
    )
    result = scan_pattern_candidates(gate_for(first, second), context)
    assert list(result.rules) == [
        ("PROJ-A-001", 1),
        ("PROJ-B-001", 1),
    ]
    for scan in result.rules.values():
        assert [item.file_path for item in scan.candidates] == [
            "src/A.java",
            "src/B.java",
        ]
