package cn.codesentinel.task;

import cn.codesentinel.rule.RuleExecutionService;
import cn.codesentinel.rule.RuleExecutionTaskStatus;
import cn.codesentinel.rule.RuleFindingValidator;
import cn.codesentinel.rule.RulePayloadItem;
import cn.codesentinel.rule.RuleSnapshotService;
import cn.codesentinel.rule.dto.RuleExecutionPayload;
import cn.codesentinel.rule.dto.RuleSnapshotResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Phase 12.5-D: result receipt semantics shared with the Python worker.
 */
class ReviewResultReceiptDTest {

    private static final long TASK_ID = 7L;
    private static final String SHA = "abc123def456";

    private final ObjectMapper mapper = new ObjectMapper();
    private ReviewResultDeliveryRepository repository;
    private RuleFindingValidator findingValidator;
    private RuleExecutionService executionService;
    private RuleResultPersistenceService persistence;
    private ReviewResultService service;

    @BeforeEach
    void setUp() {
        ReviewTaskService taskService = mock(ReviewTaskService.class);
        ReviewTask task = new ReviewTask("owner", "repo", 1, SHA);
        org.springframework.test.util.ReflectionTestUtils.setField(
                task, "id", TASK_ID);
        when(taskService.getTaskById(TASK_ID)).thenReturn(task);

        repository = mock(ReviewResultDeliveryRepository.class);
        findingValidator = mock(RuleFindingValidator.class);
        executionService = mock(RuleExecutionService.class);
        persistence = mock(RuleResultPersistenceService.class);
        ReviewResultPublishService publish = mock(ReviewResultPublishService.class);
        ReviewHistoryService history = mock(ReviewHistoryService.class);
        when(repository.findByTaskIdAndCommitSha(TASK_ID, SHA))
                .thenReturn(Optional.empty());
        when(repository.saveAndFlush(any(ReviewResultDelivery.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(publish.publish(any(ReviewTask.class),
                any(ReviewResultDelivery.class)))
                .thenReturn(new ReviewResultPublishResult(
                        PublishStatus.PUBLISHED, "{}", LocalDateTime.now()));
        when(persistence.persistFirst(any(ReviewTask.class),
                any(ReviewResultRequest.class), any(), any(), any()))
                .thenAnswer(invocation -> {
                    ReviewTask deliveryTask = invocation.getArgument(0);
                    ReviewResultRequest result = invocation.getArgument(1);
                    ReviewResultDelivery delivery = new ReviewResultDelivery(
                            deliveryTask.getId(), result.commitSha(),
                            result.status(), "[]", PublishStatus.PENDING);
                    delivery.applyRuleExecutionJson(result.ruleExecution() == null
                            ? null : mapper.writeValueAsString(
                                    result.ruleExecution()));
                    return delivery;
                });
        service = new ReviewResultService(taskService, repository, mapper,
                publish, history, findingValidator, executionService,
                persistence);
    }

    private static RuleExecutionPayload execution(
            String status, int checked, int failed) {
        return new RuleExecutionPayload(1, 42L, status,
                new RuleExecutionPayload.Totals(checked, 0, failed, 0),
                List.of(), List.of());
    }

    private static ReviewResultRequest request(String reviewStatus,
                                               RuleExecutionPayload payload) {
        return new ReviewResultRequest(SHA, reviewStatus, List.of(), payload);
    }

    private void stub(RuleExecutionTaskStatus status, String snapshotStatus) {
        RuleSnapshotResponse snapshot = snapshotStatus == null ? null
                : new RuleSnapshotResponse(TASK_ID, 42L, 7L, 1, 1, "hash",
                        snapshotStatus, 0, 0, LocalDateTime.now(),
                        List.of(), List.of());
        when(executionService.validate(eq(TASK_ID), eq("owner"), eq("repo"),
                eq(false), any(), any()))
                .thenReturn(new RuleExecutionService.ValidatedExecution(
                        status, 42L, snapshot, List.of(), List.of()));
    }

    @Test
    void completeAndCompletedIsAllowed() {
        stub(RuleExecutionTaskStatus.COMPLETE, "READY");
        assertDoesNotThrow(() -> service.receiveResult(
                TASK_ID, request("COMPLETED", execution("COMPLETE", 0, 0))));
    }

    @Test
    void completeAndDegradedFromAnotherStageIsAllowed() {
        stub(RuleExecutionTaskStatus.COMPLETE, "READY");
        assertDoesNotThrow(() -> service.receiveResult(
                TASK_ID, request("DEGRADED", execution("COMPLETE", 0, 0))));
    }

    @Test
    void degradedSnapshotRequiresDegradedReview() {
        stub(RuleExecutionTaskStatus.COMPLETE, "DEGRADED");
        assertThrows(ReviewResultRejectedException.class,
                () -> service.receiveResult(
                        TASK_ID, request("COMPLETED", execution("COMPLETE", 0, 0))));
        assertDoesNotThrow(() -> service.receiveResult(
                TASK_ID, request("DEGRADED", execution("COMPLETE", 0, 0))));
    }

    @Test
    void partialRequiresDegradedReview() {
        stub(RuleExecutionTaskStatus.PARTIAL, "READY");
        assertThrows(ReviewResultRejectedException.class,
                () -> service.receiveResult(
                        TASK_ID, request("COMPLETED", execution("PARTIAL", 0, 1))));
        assertDoesNotThrow(() -> service.receiveResult(
                TASK_ID, request("DEGRADED", execution("PARTIAL", 0, 1))));
    }

    @Test
    void unavailableRequiresDegradedReview() {
        stub(RuleExecutionTaskStatus.UNAVAILABLE, null);
        assertThrows(ReviewResultRejectedException.class,
                () -> service.receiveResult(
                        TASK_ID, request("COMPLETED", execution("UNAVAILABLE", 0, 0))));
        assertDoesNotThrow(() -> service.receiveResult(
                TASK_ID, request("DEGRADED", execution("UNAVAILABLE", 0, 0))));
    }

    @Test
    void unknownReviewStatusIsRejected() {
        stub(RuleExecutionTaskStatus.COMPLETE, "READY");
        assertThrows(ReviewResultRejectedException.class,
                () -> service.receiveResult(
                        TASK_ID, request("UNKNOWN", execution("COMPLETE", 0, 0))));
    }

    @Test
    void duplicateExclusionOrderIsComparedSemantically() throws Exception {
        RuleExecutionPayload stored = payloadWithExclusions(
                exclusion("AAA-001", 1, 10L, "SHADOWED"),
                exclusion("BBB-001", 1, 11L, "INVALID_RULE"));
        RuleExecutionPayload incoming = payloadWithExclusions(
                exclusion("BBB-001", 1, 999L, "INVALID_RULE"),
                exclusion("AAA-001", 1, 10L, "SHADOWED"));
        when(executionService.validate(TASK_ID, "owner", "repo", false,
                incoming, List.of())).thenReturn(validatedComplete());
        when(repository.findByTaskIdAndCommitSha(TASK_ID, SHA)).thenReturn(
                Optional.of(existingDelivery(mapper.writeValueAsString(stored))));

        ReviewResultResponse response = service.receiveResult(
                TASK_ID, request("COMPLETED", incoming));
        assertTrue(response.duplicate());
    }

    @Test
    void duplicateExclusionTripleIsRejected() throws Exception {
        RuleExecutionPayload stored = payloadWithExclusions(
                exclusion("AAA-001", 1, 10L, "SHADOWED"),
                exclusion("AAA-001", 1, 10L, "SHADOWED"));
        RuleExecutionPayload incoming = payloadWithExclusions(
                exclusion("AAA-001", 1, 10L, "SHADOWED"));
        when(executionService.validate(TASK_ID, "owner", "repo", false,
                incoming, List.of())).thenReturn(validatedComplete());
        when(repository.findByTaskIdAndCommitSha(TASK_ID, SHA)).thenReturn(
                Optional.of(existingDelivery(mapper.writeValueAsString(stored))));

        assertThrows(ReviewResultRejectedException.class,
                () -> service.receiveResult(
                        TASK_ID, request("COMPLETED", incoming)));
    }

    @Test
    void missingSourceRuleSetIdIsNotSemanticallyEqual() throws Exception {
        RuleExecutionPayload stored = payloadWithExclusions(
                new RuleExecutionPayload.Exclusion(
                        "AAA-001", 1, null, "SHADOWED"));
        RuleExecutionPayload incoming = payloadWithExclusions(
                exclusion("AAA-001", 1, 10L, "SHADOWED"));
        when(executionService.validate(TASK_ID, "owner", "repo", false,
                incoming, List.of())).thenReturn(validatedComplete());
        when(repository.findByTaskIdAndCommitSha(TASK_ID, SHA)).thenReturn(
                Optional.of(existingDelivery(mapper.writeValueAsString(stored))));

        assertThrows(ReviewResultRejectedException.class,
                () -> service.receiveResult(
                        TASK_ID, request("COMPLETED", incoming)));
    }

    @Test
    void pythonShapedJsonIsAcceptedByTheJavaValidator() throws Exception {
        String pythonJson = """
                {"schema_version":1,"snapshot_id":42,"status":"COMPLETE",
                 "totals":{"checked_count":1,"skipped_count":0,
                           "failed_count":0,"budget_excluded_count":0},
                 "excluded":[],
                 "records":[{"rule_key":"PROJ-AUTH-001","rule_version":3,
                             "status":"CHECKED","reason":null,
                             "finding_count":0,"duration_ms":null}]}
                """;
        RuleExecutionPayload payload = mapper.readValue(
                pythonJson, RuleExecutionPayload.class);
        assertEquals(1, payload.schemaVersion());
        assertEquals("COMPLETE", payload.status());
        assertEquals(0, payload.records().get(0).findingCount());

        RuleSnapshotService snapshots = mock(RuleSnapshotService.class);
        RuleSnapshotResponse snapshot = new RuleSnapshotResponse(TASK_ID,
                42L, 7L, 1, 1, "hash", "READY", 1, 0, LocalDateTime.now(),
                List.of(new RulePayloadItem("PROJ-AUTH-001", 3, "SECURITY",
                        "HIGH", List.of("JAVA"), List.of(), "PROMPT",
                        "title", "description", "instruction", null,
                        List.of())),
                List.of());
        when(snapshots.getSnapshotResponse(TASK_ID)).thenReturn(snapshot);
        RuleExecutionService real = new RuleExecutionService(
                mock(cn.codesentinel.rule.ReviewRuleExecutionRepository.class),
                mock(ReviewReportRepository.class), snapshots);
        assertDoesNotThrow(
                () -> real.validate(TASK_ID, payload, List.of()));
    }

    private static RuleExecutionPayload.Exclusion exclusion(
            String key, int version, Long source, String reason) {
        return new RuleExecutionPayload.Exclusion(key, version, source, reason);
    }

    private static RuleExecutionPayload payloadWithExclusions(
            RuleExecutionPayload.Exclusion... exclusions) {
        return new RuleExecutionPayload(1, 42L, "COMPLETE",
                new RuleExecutionPayload.Totals(0, 0, 0, 0),
                List.of(exclusions), List.of());
    }

    private static RuleExecutionService.ValidatedExecution validatedComplete() {
        RuleSnapshotResponse snapshot = new RuleSnapshotResponse(TASK_ID,
                42L, 7L, 1, 1, "hash", "READY", 0, 0, LocalDateTime.now(),
                List.of(), List.of());
        return new RuleExecutionService.ValidatedExecution(
                RuleExecutionTaskStatus.COMPLETE, 42L, snapshot,
                List.of(), List.of());
    }

    private ReviewResultDelivery existingDelivery(String ruleExecutionJson) {
        ReviewResultDelivery delivery = new ReviewResultDelivery(
                TASK_ID, SHA, "COMPLETED", "[]", PublishStatus.PUBLISHED);
        delivery.applyRuleExecutionJson(ruleExecutionJson);
        return delivery;
    }
}
