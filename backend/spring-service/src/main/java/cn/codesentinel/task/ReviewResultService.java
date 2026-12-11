package cn.codesentinel.task;

import cn.codesentinel.persistence.UniqueKeyViolationClassifier;
import cn.codesentinel.rule.RuleExecutionService;
import cn.codesentinel.rule.RuleFindingValidator;
import cn.codesentinel.rule.dto.RuleExecutionPayload;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Reception of one AI review result (Phase 9.5.3B1) with synchronous
 * publication of the first receipt (Phase 9.5.3C).
 *
 * <p>Responsibilities: structural validation of the transport payload,
 * binding to the review task (the task must exist and the payload commit
 * SHA must match the task's SHA; owner/repo/PR are never taken from the
 * payload), durable idempotent persistence of the result snapshot, and
 * duplicate/conflict semantics on the (taskId, commitSha) idempotency
 * key. Only the successful first insert triggers one synchronous
 * publication attempt (see {@link ReviewResultPublishService}); a
 * duplicate receipt never publishes again and answers the stored
 * {@code publish_status}. The review task status is never changed here.
 *
 * <p>Publication failure semantics: the GitHub side effects of one
 * attempt are not transactional and are never considered rolled back by
 * this class; the publish orchestration contains its own failures and
 * records them on the delivery row. Only the delivery update itself may
 * still fail after external side effects happened. The unique key is
 * the single-flight guard, so a concurrent duplicate can never reach
 * the publish call; the publish attempt itself runs outside any service
 * level transaction.
 *
 * <p>Structured history (Phase 10.3): after the first insert and
 * before publication - and again as a best-effort self-heal on
 * duplicate receipts - {@link ReviewHistoryService#ensureHistory} writes
 * the snapshot-derived history rows. After the delivery reaches its
 * terminal state, {@link ReviewHistoryService#ensurePublishHistory}
 * mirrors the publication outcome into review_comment/review_report
 * (Phase 10.4). Each history call is isolated at its own boundary
 * (redacted ERROR log); neither ever changes the reception,
 * publication, delivery update or response semantics, and neither
 * swallows publish or delivery failures.
 *
 * <p>Deliberately not wrapped in one service-level transaction: each
 * repository call is transactional on its own, so a unique-key race
 * ({@link DataIntegrityViolationException}) is caught after its own
 * transaction has rolled back cleanly and can be answered
 * deterministically instead of contaminating a rollback-only
 * transaction. The duplicate pre-check and the insert are therefore two
 * transactions by design; the unique key is the real guard.
 *
 * <p>Test structure (Phase 10.6.3): unit tests cover the service
 * branches, payload validation and duplicate/conflict handling. Real
 * MySQL integration tests (Testcontainers 2.0.3, MySQL 8.0.46) cover
 * the unique-key, transaction and concurrency semantics that unit tests
 * cannot reproduce; the Phase 10.6.3 verification ran 445 unit tests
 * and 50 MySQL integration tests with no failures, errors or skips. No
 * real GitHub end-to-end publication is performed by these tests.
 *
 * <p>Unique-key handling (L-1, Phase 10.6.3): only an explicit
 * {@link org.springframework.dao.DuplicateKeyException} or a
 * {@link java.sql.SQLException} with MySQL error code 1062 and SQLState
 * 23000 is treated as a duplicate-key race. Other
 * {@link DataIntegrityViolationException} causes are rethrown unchanged,
 * so a non-unique integrity failure can never be converted into an
 * idempotent duplicate response. A duplicate key is accepted only after
 * a fresh read confirms the stored row and its identity.
 */
@Service
public class ReviewResultService {

    static final String STATUS_COMPLETED = "COMPLETED";
    static final String STATUS_DEGRADED = "DEGRADED";

    private static final Set<String> ALLOWED_STATUSES =
            Set.of(STATUS_COMPLETED, STATUS_DEGRADED);
    private static final Set<String> ALLOWED_CATEGORIES = Set.of(
            "BUG", "SECURITY", "PERFORMANCE", "QUALITY");
    private static final Set<String> ALLOWED_SEVERITIES = Set.of(
            "CRITICAL", "HIGH", "MEDIUM", "LOW", "INFO");

    private static final Logger log =
            LoggerFactory.getLogger(ReviewResultService.class);

    private final ReviewTaskService reviewTaskService;
    private final ReviewResultDeliveryRepository repository;
    private final ObjectMapper objectMapper;
    private final ReviewResultPublishService publishService;
    private final ReviewHistoryService historyService;
    private final RuleFindingValidator ruleFindingValidator;
    private final RuleExecutionService ruleExecutionService;
    private final RuleResultPersistenceService rulePersistenceService;

    public ReviewResultService(ReviewTaskService reviewTaskService,
                               ReviewResultDeliveryRepository repository,
                               ObjectMapper objectMapper,
                               ReviewResultPublishService publishService,
                               ReviewHistoryService historyService) {
        this(reviewTaskService, repository, objectMapper, publishService,
                historyService, null, null, null);
    }

    @Autowired
    public ReviewResultService(ReviewTaskService reviewTaskService,
                               ReviewResultDeliveryRepository repository,
                               ObjectMapper objectMapper,
                               ReviewResultPublishService publishService,
                               ReviewHistoryService historyService,
                               RuleFindingValidator ruleFindingValidator,
                               RuleExecutionService ruleExecutionService,
                               RuleResultPersistenceService rulePersistenceService) {
        this.reviewTaskService = reviewTaskService;
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.publishService = publishService;
        this.historyService = historyService;
        this.ruleFindingValidator = ruleFindingValidator;
        this.ruleExecutionService = ruleExecutionService;
        this.rulePersistenceService = rulePersistenceService;
    }

    public ReviewResultResponse receiveResult(Long taskId,
                                              ReviewResultRequest request) {
        validateRequest(request);
        ReviewTask task = reviewTaskService.getTaskById(taskId);
        if (!task.getCommitSha().equals(request.commitSha())) {
            throw new ReviewResultRejectedException(
                    409, "commitSha does not match the review task");
        }

        if (ruleFindingValidator != null) {
            ruleFindingValidator.validate(taskId, task.getOwner(),
                    task.getRepo(), request.findings());
        }
        RuleExecutionService.ValidatedExecution execution = null;
        String ruleExecutionJson = null;
        if (request.ruleExecution() != null) {
            if (ruleExecutionService == null) {
                throw new IllegalStateException(
                        "rule execution support is not configured");
            }
            execution = ruleExecutionService.validate(taskId,
                    task.getOwner(), task.getRepo(),
                    task.isRulesEnabledAtCreation(),
                    request.ruleExecution(), request.findings());
            if (!execution.allowsReviewStatus(request.status())) {
                throw new ReviewResultRejectedException(422,
                        "review status must be DEGRADED for this rule "
                                + "execution");
            }
            ruleExecutionJson = serializeRuleExecution(
                    request.ruleExecution());
        } else if (task.isRulesEnabledAtCreation()
                || (ruleExecutionService != null
                    && ruleExecutionService.hasFrozenSnapshot(taskId))) {
            throw new ReviewResultRejectedException(422,
                    "rule_execution is required for a task with rules "
                            + "enabled at creation or a frozen snapshot");
        } else if (requiresRuleExecution(request.findings())) {
            throw new ReviewResultRejectedException(422,
                    "rule_execution is required for attributed findings");
        }

        String findingsJson = serializeFindings(request.findings());
        ReviewResultDelivery existing = repository
                .findByTaskIdAndCommitSha(taskId, request.commitSha())
                .orElse(null);
        if (existing != null) {
            return duplicateOrConflict(task, existing, request.status(),
                    findingsJson, ruleExecutionJson, execution);
        }

        if (ruleExecutionJson != null) {
            try {
                ReviewResultDelivery saved = rulePersistenceService
                        .persistFirst(task, request, findingsJson,
                                ruleExecutionJson, execution);
                log.info("Stored rule-aware review result for task {} "
                                + "commit {}: status={}, findings={}",
                        taskId, request.commitSha(), request.status(),
                        request.findings().size());
                return publishFirstReceipt(task, saved, true);
            } catch (RuleResultPersistenceService
                    .ConcurrentDeliveryException error) {
                log.warn("Concurrent duplicate rule-aware result delivery for "
                        + "task {} commit {}", taskId, request.commitSha());
                ReviewResultDelivery other = repository
                        .findByTaskIdAndCommitSha(taskId, request.commitSha())
                        .orElseThrow(() -> new IllegalStateException(
                                "concurrent delivery row disappeared", error));
                return duplicateOrConflict(task, other, request.status(),
                        findingsJson, ruleExecutionJson, execution);
            }
        }

        ReviewResultDelivery delivery = new ReviewResultDelivery(
                taskId, request.commitSha(), request.status(), findingsJson,
                PublishStatus.PENDING);
        ReviewResultDelivery saved;
        try {
            saved = repository.saveAndFlush(delivery);
        } catch (DataIntegrityViolationException e) {
            if (!UniqueKeyViolationClassifier.isUniqueKeyViolation(e)) {
                throw e;
            }
            log.warn(
                    "Concurrent duplicate result delivery for task {} commit {}",
                    taskId, request.commitSha());
            return repository
                    .findByTaskIdAndCommitSha(taskId, request.commitSha())
                    .map(other -> duplicateOrConflict(task, other,
                            request.status(), findingsJson, null, null))
                    .orElseThrow(() -> e);
        }
        log.info(
                "Stored review result for task {} commit {}: status={}, findings={}",
                taskId, request.commitSha(), request.status(),
                request.findings().size());
        return publishFirstReceipt(task, saved, false);
    }

    private static boolean requiresRuleExecution(
            List<ReviewResultFinding> findings) {
        return findings.stream().anyMatch(finding -> finding != null
                && finding.ruleSource() != null
                && !finding.ruleSource().isBlank());
    }

    /**
     * Structured history first, then one synchronous publication attempt
     * for the just-inserted first receipt. The ensureHistory call is
     * isolated: a history failure is logged and never changes the
     * publish path. The publish service contains its own failures; only
     * the delivery update can still fail here, after external side
     * effects may already exist (they are never pretended to be rolled
     * back).
     */
    private ReviewResultResponse publishFirstReceipt(ReviewTask task,
                                                     ReviewResultDelivery saved,
                                                     boolean historyWritten) {
        if (!historyWritten) {
            ensureHistorySafely(task, saved);
        }
        ReviewResultPublishResult publishResult =
                publishService.publish(task, saved);
        saved.recordPublishOutcome(publishResult.status(),
                publishResult.outcomeJson(), publishResult.publishedAt());
        repository.save(saved);
        ensurePublishHistorySafely(task, saved);
        log.info(
                "Review result for task {} commit {} finalized: publishStatus={}",
                saved.getTaskId(), saved.getCommitSha(),
                saved.getPublishStatus());
        return new ReviewResultResponse(saved.getTaskId(),
                saved.getCommitSha(), false,
                saved.getPublishStatus().name(), saved.getReceivedAt());
    }

    /**
     * Best-effort structured history write (Phase 10.3). Only this call
     * is isolated: failures are logged with a redacted reason and the
     * frozen Phase 9 flow continues unchanged. Exceptions from
     * publication or the delivery update are never caught here.
     */
    private void ensureHistorySafely(ReviewTask task,
                                     ReviewResultDelivery delivery) {
        try {
            historyService.ensureHistory(task, delivery);
        } catch (RuntimeException error) {
            log.error(
                    "Review history write failed for task {} commit {}: {}",
                    delivery.getTaskId(), delivery.getCommitSha(),
                    historyFailureReason(error));
        }
    }

    /**
     * Best-effort structured publication history (Phase 10.4): mirrors
     * the terminal outcome into review_comment/review_report. Isolated
     * exactly like the reception history call.
     */
    private void ensurePublishHistorySafely(ReviewTask task,
                                            ReviewResultDelivery delivery) {
        try {
            historyService.ensurePublishHistory(task, delivery);
        } catch (RuntimeException error) {
            log.error(
                    "Publish history write failed for task {} commit {}: {}",
                    delivery.getTaskId(), delivery.getCommitSha(),
                    historyFailureReason(error));
        }
    }

    private static String historyFailureReason(RuntimeException error) {
        if (error instanceof ReviewHistoryConstraintException) {
            return error.getMessage();
        }
        return error.getClass().getSimpleName();
    }

    private ReviewResultResponse duplicateOrConflict(
            ReviewTask task, ReviewResultDelivery existing,
            String requestStatus, String findingsJson,
            String ruleExecutionJson,
            RuleExecutionService.ValidatedExecution execution) {
        if (!existing.getAiStatus().equals(requestStatus)
                || !existing.getFindingsJson().equals(findingsJson)) {
            throw new ReviewResultRejectedException(409,
                    "a different result already exists for this task and "
                            + "commit");
        }
        if (ruleExecutionJson != null
                && existing.getRuleExecutionJson() == null) {
            if (rulePersistenceService == null || execution == null) {
                throw new IllegalStateException(
                        "rule execution support is not configured");
            }
            rulePersistenceService.fillMissingExecution(task, existing,
                    ruleExecutionJson, execution);
            existing = repository
                    .findByTaskIdAndCommitSha(task.getId(),
                            existing.getCommitSha())
                    .orElse(existing);
        } else if (ruleExecutionJson != null
                && !sameRuleExecution(
                existing.getRuleExecutionJson(), ruleExecutionJson)) {
            throw new ReviewResultRejectedException(409,
                    "a different rule execution result already exists for "
                            + "this task and commit");
        } else if (ruleExecutionJson == null
                && existing.getRuleExecutionJson() != null) {
            throw new ReviewResultRejectedException(409,
                    "the stored result includes rule execution data that is "
                            + "missing from this delivery");
        }
        ensureHistorySafely(task, existing);
        ensurePublishHistorySafely(task, existing);
        log.info(
                "Duplicate review result for task {} commit {}: publishStatus={}",
                existing.getTaskId(), existing.getCommitSha(),
                existing.getPublishStatus());
        return new ReviewResultResponse(existing.getTaskId(),
                existing.getCommitSha(), true,
                existing.getPublishStatus().name(),
                existing.getReceivedAt());
    }

    /**
     * REV 3.2 D3: compare the semantic content of two rule execution
     * payloads. Record and exclusion order is irrelevant; the exclusion
     * identity is (rule_key, rule_version, reason) and source_rule_set_id
     * must be present but is not part of the equality key. Duplicate
     * triples and alternate orderings can never masquerade as the same
     * result because the sorted lists keep every entry.
     */
    private boolean sameRuleExecution(String stored, String incoming) {
        if (stored == null || incoming == null) {
            return stored == null && incoming == null;
        }
        return semanticRuleExecutionKey(parseRuleExecution(stored))
                .equals(semanticRuleExecutionKey(parseRuleExecution(incoming)));
    }

    private RuleExecutionPayload parseRuleExecution(String json) {
        try {
            return objectMapper.readValue(json, RuleExecutionPayload.class);
        } catch (Exception error) {
            throw new ReviewResultRejectedException(409,
                    "stored rule execution is unreadable");
        }
    }

    private String semanticRuleExecutionKey(RuleExecutionPayload payload) {
        StringBuilder key = new StringBuilder();
        key.append(payload.schemaVersion()).append('|')
                .append(payload.snapshotId()).append('|')
                .append(payload.status()).append('|');
        RuleExecutionPayload.Totals totals = payload.totals();
        if (totals == null) {
            key.append("totals-missing");
        } else {
            key.append(totals.checkedCount()).append(',')
                    .append(totals.skippedCount()).append(',')
                    .append(totals.failedCount()).append(',')
                    .append(totals.budgetExcludedCount());
        }
        List<String> records = new ArrayList<>();
        for (RuleExecutionPayload.Record record : payload.records()) {
            records.add(record.ruleKey() + "#" + record.ruleVersion() + "#"
                    + record.status() + "#" + record.reason() + "#"
                    + record.findingCount() + "#" + record.durationMs());
        }
        Collections.sort(records);
        key.append("|records:").append(String.join(";", records));

        List<String> exclusions = new ArrayList<>();
        for (RuleExecutionPayload.Exclusion exclusion : payload.excluded()) {
            if (exclusion.sourceRuleSetId() == null) {
                return "invalid-exclusion-source";
            }
            exclusions.add(exclusion.ruleKey() + "#"
                    + exclusion.ruleVersion() + "#" + exclusion.reason());
        }
        Collections.sort(exclusions);
        key.append("|excluded:").append(String.join(";", exclusions));
        return key.toString();
    }

    private void validateRequest(ReviewResultRequest request) {
        if (request == null) {
            throw new ReviewResultRejectedException(422,
                    "request body is required");
        }
        if (request.commitSha() == null || request.commitSha().isBlank()) {
            throw new ReviewResultRejectedException(422,
                    "commit_sha must not be blank");
        }
        if (request.status() == null
                || !ALLOWED_STATUSES.contains(request.status())) {
            throw new ReviewResultRejectedException(422,
                    "status must be COMPLETED or DEGRADED");
        }
        List<ReviewResultFinding> findings = request.findings();
        if (findings == null) {
            throw new ReviewResultRejectedException(422,
                    "findings must not be null");
        }
        for (int index = 0; index < findings.size(); index++) {
            validateFinding(index, findings.get(index));
        }
    }

    private void validateFinding(int index, ReviewResultFinding finding) {
        if (finding == null) {
            throw rejectFinding(index, "entry must not be null");
        }
        if (finding.category() == null
                || !ALLOWED_CATEGORIES.contains(finding.category())) {
            throw rejectFinding(index,
                    "category must be BUG, SECURITY, PERFORMANCE or QUALITY");
        }
        if (finding.severity() == null
                || !ALLOWED_SEVERITIES.contains(finding.severity())) {
            throw rejectFinding(index,
                    "severity must be CRITICAL, HIGH, MEDIUM, LOW or INFO");
        }
        if (finding.confidence() == null
                || finding.confidence() < 0.0
                || finding.confidence() > 1.0) {
            throw rejectFinding(index,
                    "confidence must be between 0.0 and 1.0");
        }
        requireText(index, "rule_id", finding.ruleId());
        requireText(index, "title", finding.title());
        requireText(index, "file_path", finding.filePath());
        requireText(index, "description", finding.description());
        requireText(index, "reason", finding.reason());
        requireText(index, "suggestion", finding.suggestion());
        if (finding.startLine() == null || finding.startLine() < 1) {
            throw rejectFinding(index,
                    "start_line must be a positive line number");
        }
        if (finding.endLine() == null
                || finding.endLine() < finding.startLine()) {
            throw rejectFinding(index,
                    "end_line must not be smaller than start_line");
        }
        if (finding.references() == null) {
            throw rejectFinding(index,
                    "references must be a list (possibly empty)");
        }
    }

    private static ReviewResultRejectedException rejectFinding(int index,
                                                               String reason) {
        return new ReviewResultRejectedException(422,
                "findings[" + index + "] " + reason);
    }

    private static void requireText(int index, String field, String value) {
        if (value == null || value.isBlank()) {
            throw rejectFinding(index, field + " must not be blank");
        }
    }

    /**
     * Canonical serialization of the finding list: it doubles as the
     * stored replay snapshot and as the deterministic comparison value
     * for "same idempotency key, same payload" duplicate detection.
     */
    private String serializeFindings(List<ReviewResultFinding> findings) {
        try {
            return objectMapper.writeValueAsString(findings);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(
                    "Failed to serialize result findings", e);
        }
    }

    private String serializeRuleExecution(
            cn.codesentinel.rule.dto.RuleExecutionPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(
                    "Failed to serialize rule execution payload", e);
        }
    }
}