package cn.codesentinel.task;

import cn.codesentinel.rule.RuleExecutionService;
import cn.codesentinel.rule.RuleExecutionTaskStatus;
import cn.codesentinel.rule.RuleFindingValidator;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * REV 3.2 D2/D5 result-receipt contract: the review status must agree with
 * the validated frozen snapshot and the rule execution status.
 */
class ReviewResultServiceRuleC2Test {

    private static final long TASK_ID = 7L;
    private static final String SHA = "abc123def456";

    private ReviewTask task;
    private ReviewResultDeliveryRepository repository;
    private ReviewResultPublishService publishService;
    private ReviewHistoryService historyService;
    private RuleFindingValidator findingValidator;
    private RuleExecutionService executionService;
    private RuleResultPersistenceService persistenceService;
    private ReviewResultService service;

    @BeforeEach
    void setUp() {
        ReviewTaskService taskService = mock(ReviewTaskService.class);
        task = new ReviewTask("owner", "repo", 1, SHA);
        org.springframework.test.util.ReflectionTestUtils.setField(
                task, "id", TASK_ID);
        when(taskService.getTaskById(TASK_ID)).thenReturn(task);

        repository = mock(ReviewResultDeliveryRepository.class);
        publishService = mock(ReviewResultPublishService.class);
        historyService = mock(ReviewHistoryService.class);
        findingValidator = mock(RuleFindingValidator.class);
        executionService = mock(RuleExecutionService.class);
        persistenceService = mock(RuleResultPersistenceService.class);

        when(repository.findByTaskIdAndCommitSha(TASK_ID, SHA))
                .thenReturn(Optional.empty());
        when(repository.saveAndFlush(any(ReviewResultDelivery.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(publishService.publish(any(ReviewTask.class),
                any(ReviewResultDelivery.class)))
                .thenReturn(new ReviewResultPublishResult(
                        PublishStatus.PUBLISHED, "{}", LocalDateTime.now()));
        when(persistenceService.persistFirst(any(ReviewTask.class),
                any(ReviewResultRequest.class), any(), any(), any()))
                .thenAnswer(invocation -> {
                    ReviewTask deliveryTask = invocation.getArgument(0);
                    ReviewResultRequest result = invocation.getArgument(1);
                    return new ReviewResultDelivery(deliveryTask.getId(),
                            result.commitSha(), result.status(), "[]",
                            PublishStatus.PENDING);
                });

        service = new ReviewResultService(taskService, repository,
                new ObjectMapper(), publishService, historyService,
                findingValidator, executionService, persistenceService);
    }

    @Test
    void shouldAcceptCompleteWithReadySnapshotAndCompletedReview() {
        stubExecution(RuleExecutionTaskStatus.COMPLETE, "READY");
        ReviewResultRequest request = request("COMPLETED", execution());

        assertDoesNotThrow(() -> service.receiveResult(TASK_ID, request));
    }

    @Test
    void shouldRejectCompleteWithDegradedSnapshotWhenReviewIsCompleted() {
        stubExecution(RuleExecutionTaskStatus.COMPLETE, "DEGRADED");
        ReviewResultRejectedException error = assertThrows(
                ReviewResultRejectedException.class,
                () -> service.receiveResult(TASK_ID,
                        request("COMPLETED", execution())));

        assertEquals(422, error.getStatus());
        org.junit.jupiter.api.Assertions.assertTrue(
                error.getMessage().contains("must be DEGRADED"));
    }

    @Test
    void shouldAcceptCompleteWithDegradedSnapshotWhenReviewIsDegraded() {
        stubExecution(RuleExecutionTaskStatus.COMPLETE, "DEGRADED");
        assertDoesNotThrow(() -> service.receiveResult(TASK_ID,
                request("DEGRADED", execution())));
    }

    @Test
    void shouldRejectPartialWhenReviewIsCompleted() {
        stubExecution(RuleExecutionTaskStatus.PARTIAL, "READY");
        assertThrows(ReviewResultRejectedException.class,
                () -> service.receiveResult(TASK_ID,
                        request("COMPLETED", execution())));
    }

    @Test
    void shouldAcceptPartialWhenReviewIsDegraded() {
        stubExecution(RuleExecutionTaskStatus.PARTIAL, "READY");
        assertDoesNotThrow(() -> service.receiveResult(TASK_ID,
                request("DEGRADED", execution())));
    }

    @Test
    void shouldRejectUnavailableWhenReviewIsCompleted() {
        stubExecution(RuleExecutionTaskStatus.UNAVAILABLE, "UNAVAILABLE");
        assertThrows(ReviewResultRejectedException.class,
                () -> service.receiveResult(TASK_ID,
                        request("COMPLETED", execution())));
    }

    @Test
    void shouldAcceptNotApplicableWithoutSnapshotWhenReviewIsCompleted() {
        when(executionService.validate(TASK_ID, "owner", "repo", false, execution(),
                List.of())).thenReturn(validated(
                        RuleExecutionTaskStatus.NOT_APPLICABLE, null));
        assertDoesNotThrow(() -> service.receiveResult(TASK_ID,
                request("COMPLETED", execution())));
    }

    @Test
    void shouldRequireRuleExecutionWhenSnapshotExists() {
        when(executionService.hasFrozenSnapshot(TASK_ID)).thenReturn(true);
        ReviewResultRejectedException error = assertThrows(
                ReviewResultRejectedException.class,
                () -> service.receiveResult(TASK_ID,
                        request("COMPLETED", null)));
        assertEquals(422, error.getStatus());
    }

    @Test
    void shouldRequireRuleExecutionWhenRulesWereEnabledWithoutSnapshot() {
        task.freezeRulesEnabledAtCreation(true);
        when(executionService.hasFrozenSnapshot(TASK_ID)).thenReturn(false);

        ReviewResultRejectedException error = assertThrows(
                ReviewResultRejectedException.class,
                () -> service.receiveResult(TASK_ID,
                        request("COMPLETED", null)));

        assertEquals(422, error.getStatus());
        assertTrue(error.getMessage().contains("rules enabled at creation"));
    }

    @Test
    void shouldAcceptLegacyResultWithoutRuleExecutionWhenRulesWereDisabled() {
        when(executionService.hasFrozenSnapshot(TASK_ID)).thenReturn(false);

        assertDoesNotThrow(() -> service.receiveResult(TASK_ID,
                request("COMPLETED", null)));
    }

    private void stubExecution(RuleExecutionTaskStatus status,
                               String snapshotStatus) {
        when(executionService.validate(TASK_ID, "owner", "repo", false, execution(),
                List.of())).thenReturn(validated(status,
                        snapshotStatus == null ? null : 42L, snapshotStatus));
    }

    private static RuleExecutionService.ValidatedExecution validated(
            RuleExecutionTaskStatus status, Long snapshotId) {
        return validated(status, snapshotId, "READY");
    }

    private static RuleExecutionService.ValidatedExecution validated(
            RuleExecutionTaskStatus status, Long snapshotId,
            String snapshotStatus) {
        RuleSnapshotResponse snapshot = snapshotId == null ? null
                : new RuleSnapshotResponse(TASK_ID, snapshotId, 7L, 1, 1,
                        "hash", snapshotStatus, 0, 0, LocalDateTime.now(),
                        List.of(), List.of());
        return new RuleExecutionService.ValidatedExecution(status, snapshotId,
                snapshot, List.of(), List.of());
    }

    private static RuleExecutionPayload execution() {
        return new RuleExecutionPayload(1, 42L, "COMPLETE",
                new RuleExecutionPayload.Totals(0, 0, 0, 0), List.of(),
                List.of());
    }

    private static ReviewResultRequest request(String status,
                                               RuleExecutionPayload execution) {
        return new ReviewResultRequest(SHA, status, List.of(), execution);
    }
}
