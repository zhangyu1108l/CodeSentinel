package cn.codesentinel.rule;

import cn.codesentinel.rule.dto.RuleExecutionPayload;
import cn.codesentinel.rule.dto.RuleSnapshotResponse;
import cn.codesentinel.task.ReviewResultFinding;
import cn.codesentinel.task.ReviewResultRejectedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RuleExecutionServiceTest {

    private static final long TASK_ID = 5L;
    private static final long SNAPSHOT_ID = 42L;

    private ReviewRuleExecutionRepository executionRepository;
    private RuleSnapshotService snapshotService;
    private RuleExecutionService service;

    @BeforeEach
    void setUp() {
        executionRepository = mock(ReviewRuleExecutionRepository.class);
        snapshotService = mock(RuleSnapshotService.class);
        service = new RuleExecutionService(executionRepository,
                mock(cn.codesentinel.task.ReviewReportRepository.class),
                snapshotService);
    }

    @Test
    void shouldRejectMissingPayload() {
        assertRejected(() -> service.validate(TASK_ID, null, List.of()),
                "rule_execution is required");
    }

    @Test
    void shouldRejectUnsupportedSchemaAndStatus() {
        assertRejected(() -> service.validate(TASK_ID, payload(2,
                "COMPLETE", List.of(), totals(0, 0, 0, 0), List.of()),
                List.of()), "schema_version");
        assertRejected(() -> service.validate(TASK_ID, payload(1,
                "DONE", List.of(), totals(0, 0, 0, 0), List.of()),
                List.of()), "status is unsupported");
    }

    @Test
    void shouldRejectSnapshotIdMismatch() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(), List.of()));

        assertRejected(() -> service.validate(TASK_ID, new RuleExecutionPayload(
                1, 99L, "UNAVAILABLE", totals(0, 0, 0, 0),
                List.of(), List.of()), List.of()), "snapshot_id");
    }

    @Test
    void shouldRejectCompleteExecutionWithoutSnapshot() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(null);

        assertRejected(() -> service.validate(TASK_ID, payload(1,
                "COMPLETE", List.of(), totals(0, 0, 0, 0), List.of()),
                List.of()), "requires an existing task snapshot");
    }

    @Test
    void shouldAcceptNotApplicableExecutionWithoutSnapshot() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(null);

        RuleExecutionService.ValidatedExecution execution =
                service.validate(TASK_ID, payload(1, "NOT_APPLICABLE",
                        List.of(), totals(0, 0, 0, 0), List.of()),
                        List.of());

        assertEquals(RuleExecutionTaskStatus.NOT_APPLICABLE,
                execution.status());
        assertEquals(null, execution.snapshotId());
    }

    @Test
    void shouldRejectNotApplicableWhenRulesWereEnabledAtCreation() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(null);

        assertRejected(() -> service.validate(TASK_ID, null, null, true,
                payload(1, "NOT_APPLICABLE", List.of(), totals(0, 0, 0, 0),
                        List.of()), List.of()),
                "NOT_APPLICABLE requires rules disabled at creation");
    }

    @Test
    void shouldRejectRecordsOnUnavailableExecution() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(null);

        assertRejected(() -> service.validate(TASK_ID, null, null, true,
                payload(1, "UNAVAILABLE", List.of(record("A-001", 1,
                        "CHECKED", null, 0)), totals(1, 0, 0, 0), List.of()),
                List.of()), "must not contain records");
    }

    @Test
    void shouldAcceptUnavailableWhenSnapshotViewIsUnavailable() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(unavailableSnapshot());

        RuleExecutionService.ValidatedExecution execution =
                service.validate(TASK_ID, payload(1, "UNAVAILABLE", List.of(),
                        totals(0, 0, 0, 0), List.of()), List.of());

        assertEquals(RuleExecutionTaskStatus.UNAVAILABLE, execution.status());
        assertEquals(SNAPSHOT_ID, execution.snapshotId());
    }

    @Test
    void shouldAcceptUnavailableWhenSnapshotIsMissingAndRulesWereEnabled() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(null);

        RuleExecutionService.ValidatedExecution execution =
                service.validate(TASK_ID, null, null, true, payload(1,
                        "UNAVAILABLE", List.of(), totals(0, 0, 0, 0),
                        List.of()), List.of());

        assertEquals(RuleExecutionTaskStatus.UNAVAILABLE, execution.status());
        assertEquals(null, execution.snapshotId());
    }

    @Test
    void shouldRejectUnavailableWhenSnapshotIsMissingAndRulesWereDisabled() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(null);

        assertRejected(() -> service.validate(TASK_ID, payload(1,
                "UNAVAILABLE", List.of(), totals(0, 0, 0, 0), List.of()),
                List.of()), "UNAVAILABLE requires");
    }

    @Test
    void shouldRejectUnavailableAgainstReadySnapshot() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(), List.of()));

        assertRejected(() -> service.validate(TASK_ID, payload(1,
                "UNAVAILABLE", List.of(), totals(0, 0, 0, 0), List.of()),
                List.of()), "UNAVAILABLE requires");
    }

    @Test
    void shouldRejectUnavailableAgainstDegradedSnapshot() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(new RuleSnapshotResponse(TASK_ID, SNAPSHOT_ID, 7L,
                        1, 1, RuleCanonicalizer.hash(List.of()), "DEGRADED",
                        0, 0, LocalDateTime.now(), List.of(), List.of()));

        assertRejected(() -> service.validate(TASK_ID, payload(1,
                "UNAVAILABLE", List.of(), totals(0, 0, 0, 0), List.of()),
                List.of()), "UNAVAILABLE requires");
    }

    @Test
    void shouldAcceptCompleteExecutionCoveringEverySnapshotItem() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)),
                        List.of()));
        ReviewResultFinding finding = customFinding("A-001", 1, "HIGH");

        RuleExecutionService.ValidatedExecution execution =
                service.validate(TASK_ID, payload(1, "COMPLETE",
                        List.of(record("A-001", 1, "CHECKED", null, 1)),
                        totals(1, 0, 0, 0), List.of()),
                        List.of(finding));

        assertEquals(RuleExecutionTaskStatus.COMPLETE, execution.status());
        assertEquals(SNAPSHOT_ID, execution.snapshotId());
    }

    @Test
    void shouldRejectMissingCoverageAndUnknownRecords() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1),
                        item("B-002", 1)), List.of()));
        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(record("A-001", 1, "CHECKED", null, 0)),
                totals(1, 0, 0, 0), List.of()), List.of()), "missing execution");

        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(record("A-001", 1, "CHECKED", null, 0),
                        record("B-002", 1, "CHECKED", null, 0),
                        record("C-003", 1, "CHECKED", null, 0)),
                totals(3, 0, 0, 0), List.of()), List.of()),
                "unknown rule");
    }

    @Test
    void shouldRejectVersionAndFindingCountMismatch() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 2)), List.of()));
        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(record("A-001", 1, "CHECKED", null, 0)),
                totals(1, 0, 0, 0), List.of()), List.of()),
                "version mismatch");

        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(record("A-001", 2, "CHECKED", null, 1)),
                totals(1, 0, 0, 0), List.of()), List.of()),
                "finding_count mismatch");
    }

    @Test
    void shouldRejectInvalidRecordReasons() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)), List.of()));
        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(record("A-001", 1, "CHECKED", "WHY", 0)),
                totals(1, 0, 0, 0), List.of()), List.of()),
                "must not carry a reason");

        assertRejected(() -> service.validate(TASK_ID, payload(1, "PARTIAL",
                List.of(record("A-001", 1, "SKIPPED", "WHY", 0)),
                totals(0, 1, 0, 0), List.of()), List.of()),
                "SKIPPED reason is unsupported");

        assertRejected(() -> service.validate(TASK_ID, payload(1, "PARTIAL",
                List.of(record("A-001", 1, "FAILED", "CHECKED", 0)),
                totals(0, 0, 1, 0), List.of()), List.of()),
                "FAILED reason is unsupported");
    }

    @Test
    void shouldAcceptPartialWithFailedOrBudgetExcludedRecords() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1),
                        item("B-002", 1)), List.of()));

        RuleExecutionService.ValidatedExecution failed =
                service.validate(TASK_ID, payload(1, "PARTIAL",
                        List.of(record("A-001", 1, "FAILED",
                                        "PROMPT_RENDER_ERROR", 0),
                                record("B-002", 1, "CHECKED", null, 0)),
                        totals(1, 0, 1, 0), List.of()), List.of());
        assertEquals(RuleExecutionTaskStatus.PARTIAL, failed.status());

        RulePayloadExclusion exclusion = new RulePayloadExclusion(
                "B-002", 1, 10L, "TOTAL_TEXT_EXCEEDED");
        // A budget-excluded rule is not an included winner (REV 3.2 D1).
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)),
                        List.of(exclusion)));
        RuleExecutionService.ValidatedExecution budget =
                service.validate(TASK_ID, payload(1, "PARTIAL",
                        List.of(record("A-001", 1, "CHECKED", null, 0),
                                record("B-002", 1, "BUDGET_EXCLUDED",
                                        "TOTAL_TEXT_EXCEEDED", 0)),
                        totals(1, 0, 0, 1), List.of(exclusionPayload(exclusion))),
                        List.of());
        assertEquals(RuleExecutionTaskStatus.PARTIAL, budget.status());
    }

    @Test
    void shouldTreatPatternSkippedReasonsAsComplete() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1),
                        item("B-002", 1)), List.of()));

        RuleExecutionService.ValidatedExecution execution =
                service.validate(TASK_ID, payload(1, "COMPLETE",
                        List.of(record("A-001", 1, "SKIPPED", "NO_MATCH", 0),
                                record("B-002", 1, "SKIPPED",
                                        "CONTENT_UNAVAILABLE", 0)),
                        totals(0, 2, 0, 0), List.of()), List.of());

        assertEquals(RuleExecutionTaskStatus.COMPLETE, execution.status());
        assertEquals("COMPLETED", execution.expectedReviewStatus());
    }

    @Test
    void shouldTreatPatternFailedReasonsAsPartial() {
        for (String reason : List.of("PATTERN_COMPILE_ERROR",
                "PATTERN_TIMEOUT", "PATTERN_BUDGET_EXCEEDED")) {
            when(snapshotService.getSnapshotResponse(TASK_ID))
                    .thenReturn(snapshot(List.of(item("A-001", 1),
                            item("B-002", 1)), List.of()));

            RuleExecutionService.ValidatedExecution execution =
                    service.validate(TASK_ID, payload(1, "PARTIAL",
                            List.of(record("A-001", 1, "FAILED", reason, 0),
                                    record("B-002", 1, "CHECKED", null, 0)),
                            totals(1, 0, 1, 0), List.of()), List.of());

            assertEquals(RuleExecutionTaskStatus.PARTIAL, execution.status(),
                    reason);
            assertEquals("DEGRADED", execution.expectedReviewStatus(),
                    reason);
        }
    }

    @Test
    void shouldRejectPartialWithoutFailureOrExclusion() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)), List.of()));

        assertRejected(() -> service.validate(TASK_ID, payload(1, "PARTIAL",
                List.of(record("A-001", 1, "CHECKED", null, 0)),
                totals(1, 0, 0, 0), List.of()), List.of()),
                "PARTIAL execution requires");
    }

    @Test
    void shouldRejectCompleteWithFailures() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)), List.of()));

        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(record("A-001", 1, "FAILED", "INTERNAL_ERROR", 0)),
                totals(0, 0, 1, 0), List.of()), List.of()),
                "COMPLETE execution must not");
    }

    @Test
    void shouldRejectTotalsMismatch() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)), List.of()));

        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(record("A-001", 1, "CHECKED", null, 0)),
                totals(2, 0, 0, 0), List.of()), List.of()),
                "totals do not match");
    }

    @Test
    void shouldRejectExclusionsThatDoNotMatchTheSnapshot() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)),
                        List.of(new RulePayloadExclusion("B-002", 1, 10L,
                                "SHADOWED"))));

        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(record("A-001", 1, "CHECKED", null, 0)),
                totals(1, 0, 0, 0), List.of()), List.of()),
                "does not match the task snapshot");
    }

    @Test
    void shouldRejectBudgetExclusionWithoutBudgetRecord() {
        RulePayloadExclusion exclusion = new RulePayloadExclusion(
                "B-002", 1, 10L, "LIMIT_EXCEEDED");
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)),
                        List.of(exclusion)));

        assertRejected(() -> service.validate(TASK_ID, payload(1, "PARTIAL",
                List.of(record("A-001", 1, "CHECKED", null, 0)),
                totals(1, 0, 0, 0), List.of(exclusionPayload(exclusion))),
                List.of()), "requires a BUDGET_EXCLUDED record");
    }

    @Test
    void shouldAcceptShadowedExclusionWithWinnerRecord() {
        // REV 3.2 D1: SHADOWED may share rule_key with the winner; only
        // the winner produces an execution record.
        RulePayloadExclusion exclusion = new RulePayloadExclusion(
                "B-002", 1, 10L, "SHADOWED");
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1),
                        item("B-002", 3)), List.of(exclusion)));

        RuleExecutionService.ValidatedExecution execution =
                service.validate(TASK_ID, payload(1, "COMPLETE",
                        List.of(record("A-001", 1, "CHECKED", null, 0),
                                record("B-002", 3, "CHECKED", null, 0)),
                        totals(2, 0, 0, 0),
                        List.of(exclusionPayload(exclusion))), List.of());

        assertEquals(RuleExecutionTaskStatus.COMPLETE, execution.status());
        assertEquals(1, execution.excluded().size());
        assertEquals(2, execution.records().size());
    }

    @Test
    void shouldRejectExecutionRecordForShadowedDefinitionVersion() {
        RulePayloadExclusion exclusion = new RulePayloadExclusion(
                "B-002", 1, 10L, "SHADOWED");
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)),
                        List.of(exclusion)));

        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(record("A-001", 1, "CHECKED", null, 0),
                        record("B-002", 1, "CHECKED", null, 0)),
                totals(2, 0, 0, 0), List.of(exclusionPayload(exclusion))),
                List.of()), "unknown rule");
    }

    @Test
    void shouldRejectDuplicateShadowedTriple() {
        RulePayloadExclusion shadowed = new RulePayloadExclusion(
                "G-001", 2, 10L, "SHADOWED");
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)),
                        List.of(shadowed, shadowed)));

        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(record("A-001", 1, "CHECKED", null, 0)),
                totals(1, 0, 0, 0),
                List.of(exclusionPayload(shadowed),
                        exclusionPayload(shadowed))), List.of()),
                "duplicate triple");
    }

    @Test
    void shouldAcceptShadowedExclusionsWithDifferentVersions() {
        RulePayloadExclusion first = new RulePayloadExclusion(
                "G-001", 1, 10L, "SHADOWED");
        RulePayloadExclusion second = new RulePayloadExclusion(
                "G-001", 2, 10L, "SHADOWED");
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)),
                        List.of(first, second)));

        RuleExecutionService.ValidatedExecution execution =
                service.validate(TASK_ID, payload(1, "COMPLETE",
                        List.of(record("A-001", 1, "CHECKED", null, 0)),
                        totals(1, 0, 0, 0),
                        List.of(exclusionPayload(first),
                                exclusionPayload(second))), List.of());

        assertEquals(2, execution.excluded().size());
    }

    @Test
    void shouldRejectNonShadowedExclusionOverlappingWinner() {
        RulePayloadExclusion invalid = new RulePayloadExclusion(
                "A-001", 1, 10L, "INVALID_RULE");
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)),
                        List.of(invalid)));

        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(record("A-001", 1, "CHECKED", null, 0)),
                totals(1, 0, 0, 0),
                List.of(exclusionPayload(invalid))), List.of()),
                "non-SHADOWED exclusion overlaps");
    }

    @Test
    void shouldAcceptExcludedInAnyOrder() {
        RulePayloadExclusion first = new RulePayloadExclusion(
                "A-001", 1, 10L, "SHADOWED");
        RulePayloadExclusion second = new RulePayloadExclusion(
                "G-001", 1, 10L, "INVALID_RULE");
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 2)),
                        List.of(first, second)));

        assertDoesNotThrow(() -> service.validate(TASK_ID,
                payload(1, "COMPLETE",
                        List.of(record("A-001", 2, "CHECKED", null, 0)),
                        totals(1, 0, 0, 0),
                        List.of(exclusionPayload(second),
                                exclusionPayload(first))), List.of()));
    }

    @Test
    void shouldRejectTamperedExcludedReason() {
        RulePayloadExclusion expected = new RulePayloadExclusion(
                "G-001", 1, 10L, "SHADOWED");
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)),
                        List.of(expected)));

        RulePayloadExclusion tampered = new RulePayloadExclusion(
                "G-001", 1, 10L, "INVALID_RULE");
        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(record("A-001", 1, "CHECKED", null, 0)),
                totals(1, 0, 0, 0),
                List.of(exclusionPayload(tampered))), List.of()),
                "does not match the task snapshot");
    }

    @Test
    void shouldRejectMissingSnapshotIdForComplete() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)), List.of()));
        RuleExecutionPayload missingId = new RuleExecutionPayload(1, null,
                "COMPLETE", totals(1, 0, 0, 0), List.of(),
                List.of(record("A-001", 1, "CHECKED", null, 0)));

        assertRejected(() -> service.validate(TASK_ID, missingId, List.of()),
                "snapshot_id is required");
    }

    @Test
    void shouldRejectUnavailableExecutionWithExcludedOrNonZeroTotals() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(null);
        RulePayloadExclusion echo = new RulePayloadExclusion(
                "G-001", 1, 10L, "SHADOWED");

        assertRejected(() -> service.validate(TASK_ID, null, null, true,
                payload(1, "UNAVAILABLE", List.of(), totals(0, 0, 0, 0),
                        List.of(exclusionPayload(echo))), List.of()),
                "requires empty records and excluded");
        assertRejected(() -> service.validate(TASK_ID, null, null, true,
                payload(1, "UNAVAILABLE", List.of(), totals(1, 0, 0, 0),
                        List.of()), List.of()), "requires zero totals");
    }

    @Test
    void shouldRejectCompleteAgainstUnavailableSnapshotView() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(unavailableSnapshot());

        assertRejected(() -> service.validate(TASK_ID, payload(1, "COMPLETE",
                List.of(), totals(0, 0, 0, 0), List.of()), List.of()),
                "requires an available snapshot");
    }

    @Test
    void shouldMapExpectedReviewStatus() {
        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(snapshot(List.of(item("A-001", 1)), List.of()));
        RuleExecutionService.ValidatedExecution complete =
                service.validate(TASK_ID, payload(1, "COMPLETE",
                        List.of(record("A-001", 1, "CHECKED", null, 0)),
                        totals(1, 0, 0, 0), List.of()), List.of());
        assertEquals("COMPLETED", complete.expectedReviewStatus());

        when(snapshotService.getSnapshotResponse(TASK_ID))
                .thenReturn(new RuleSnapshotResponse(TASK_ID, SNAPSHOT_ID, 7L,
                        1, 1, RuleCanonicalizer.hash(List.of()), "DEGRADED",
                        1, 0, LocalDateTime.now(),
                        List.of(item("A-001", 1)), List.of()));
        RuleExecutionService.ValidatedExecution degraded =
                service.validate(TASK_ID, payload(1, "COMPLETE",
                        List.of(record("A-001", 1, "SKIPPED", "DISABLED", 0)),
                        totals(0, 1, 0, 0), List.of()), List.of());
        assertEquals("DEGRADED", degraded.expectedReviewStatus());
    }

    private static RuleSnapshotResponse unavailableSnapshot() {
        return new RuleSnapshotResponse(TASK_ID, SNAPSHOT_ID, 7L, 1, 1, "",
                "UNAVAILABLE", 0, 0, LocalDateTime.now(), List.of(), List.of());
    }

    private static void assertRejected(org.junit.jupiter.api.function.Executable
                                               executable, String message) {
        ReviewResultRejectedException error = assertThrows(
                ReviewResultRejectedException.class, executable);
        assertEquals(422, error.getStatus());
        org.junit.jupiter.api.Assertions.assertTrue(
                error.getMessage().contains(message),
                "expected message to contain '" + message + "': "
                        + error.getMessage());
    }

    private static RuleExecutionPayload payload(int schemaVersion,
                                                String status,
                                                List<RuleExecutionPayload.Record>
                                                        records,
                                                RuleExecutionPayload.Totals totals,
                                                List<RuleExecutionPayload.Exclusion>
                                                        excluded) {
        return new RuleExecutionPayload(schemaVersion, SNAPSHOT_ID, status,
                totals, excluded, records);
    }

    private static RuleExecutionPayload.Totals totals(int checked, int skipped,
                                                       int failed,
                                                       int excluded) {
        return new RuleExecutionPayload.Totals(checked, skipped, failed,
                excluded);
    }

    private static RuleExecutionPayload.Record record(String ruleKey,
                                                      int version,
                                                      String status,
                                                      String reason,
                                                      int findings) {
        return new RuleExecutionPayload.Record(ruleKey, version, status,
                reason, findings, 12);
    }

    private static RuleExecutionPayload.Exclusion exclusionPayload(
            RulePayloadExclusion exclusion) {
        return new RuleExecutionPayload.Exclusion(exclusion.ruleKey(),
                exclusion.ruleVersion(), exclusion.sourceRuleSetId(),
                exclusion.reason());
    }

    private static RulePayloadItem item(String ruleKey, int version) {
        return new RulePayloadItem(ruleKey, version, "SECURITY", "HIGH",
                List.of("JAVA"), List.of(), "PROMPT", "title", "description",
                "instruction", null, List.of());
    }

    private static RuleSnapshotResponse snapshot(
            List<RulePayloadItem> items, List<RulePayloadExclusion> excluded) {
        return new RuleSnapshotResponse(TASK_ID, SNAPSHOT_ID, 7L, 1, 1,
                RuleCanonicalizer.hash(items), "READY", items.size(),
                excluded.size(), LocalDateTime.now(), items, excluded);
    }

    private static ReviewResultFinding customFinding(String ruleKey,
                                                     int version,
                                                     String severity) {
        return new ReviewResultFinding("SECURITY", severity, 0.9, ruleKey,
                "title", "src/App.java", 10, 10, "description", "reason",
                "suggestion", List.of(), "CUSTOM", version);
    }
}
