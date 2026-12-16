"""Phase 13.0-E security tests for the PATTERN scanner.

The portable dialect already rejects nested quantifiers at the write/gate
boundary, so these cases exercise defense in depth: the scanner must still
bound a catastrophic match with the real ``regex`` timeout, and its logs
must never contain pattern text, source text or matched text.
"""

import logging
import time

from app.rules.gate import RuleGateResult, evaluate_rules_gate
from app.rules.models import RuleSnapshotStatus
from app.rules.pattern import (
    PatternScanLimits,
    PatternScanOutcome,
    scan_pattern_candidates,
)
from app.rules.result_models import RuleExecutionReason
from app.schemas.code_context import CodeContext, FileStatus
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


def only_scan(result):
    assert len(result.rules) == 1
    return next(iter(result.rules.values()))


def test_real_timeout_stops_a_catastrophic_match():
    """Bypass dialect validation to prove the regex timeout still guards us."""
    rule = pattern_rule(pattern="^(a+)+$")
    context = CodeContext(
        repository="owner/repo",
        pr_number=42,
        files=[
            make_file_context(
                "src/A.java",
                FileStatus.MODIFIED,
                content=("a" * 4000) + "!\n",
                changed_ranges=[(1, 1)],
            )
        ],
    )
    started = time.monotonic()
    result = scan_pattern_candidates(
        raw_gate(rule),
        context,
        PatternScanLimits(
            line_timeout_seconds=0.02,
            task_budget_seconds=5.0,
        ),
    )
    elapsed = time.monotonic() - started
    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.FAILED
    assert scan.reason is RuleExecutionReason.PATTERN_TIMEOUT
    # The timeout must bound wall-clock time, not merely map an exception.
    assert elapsed < 2.0


def test_scan_logs_never_contain_pattern_source_or_match_text(caplog):
    caplog.set_level(logging.DEBUG, logger="app.rules.pattern")
    secret_pattern = "SECRET_PATTERN_MARKER"
    secret_source = "SECRET_SOURCE_MARKER"
    rule = pattern_rule(
        rule_key="PROJ-SEC-LOG-001",
        pattern=secret_pattern,
    )
    context = CodeContext(
        repository="owner/repo",
        pr_number=42,
        files=[
            make_file_context(
                "src/A.java",
                FileStatus.MODIFIED,
                content=(
                    f"{secret_source} {secret_pattern}\n"
                    f"{secret_source} {secret_pattern}\n"
                ),
                changed_ranges=[(1, 2)],
            ),
            make_file_context(
                "src/B.java",
                FileStatus.MODIFIED,
                content_available=False,
            ),
        ],
    )

    result = scan_pattern_candidates(
        gate_for(rule),
        context,
        PatternScanLimits(max_candidates_per_rule=1),
    )

    scan = only_scan(result)
    assert scan.outcome is PatternScanOutcome.CANDIDATES
    assert scan.candidate_count == 2
    assert len(scan.candidates) == 1
    assert "truncated candidates" in caplog.text
    assert secret_pattern not in caplog.text
    assert secret_source not in caplog.text
