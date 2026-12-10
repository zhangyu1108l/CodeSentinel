package cn.codesentinel.task;

import cn.codesentinel.persistence.UniqueKeyViolationClassifier;
import cn.codesentinel.rule.RuleExecutionService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Rule-aware result persistence (Phase 12.2 / REV 3 §16.5).
 *
 * <p>When a result carries {@code rule_execution}, the delivery row, the
 * structured history and the per-rule execution records are written in
 * one transaction. A failure aborts the receipt and is surfaced to the
 * caller as 5xx, so Python retries; execution records are never a silent
 * best-effort side effect. The legacy result path (no execution payload)
 * stays untouched in {@link ReviewResultService}.
 */
@Service
public class RuleResultPersistenceService {

    private final ReviewResultDeliveryRepository deliveryRepository;
    private final ReviewReportRepository reportRepository;
    private final ReviewHistoryService historyService;
    private final RuleExecutionService executionService;
    private final TransactionTemplate transactionTemplate;

    public RuleResultPersistenceService(
            ReviewResultDeliveryRepository deliveryRepository,
            ReviewReportRepository reportRepository,
            ReviewHistoryService historyService,
            RuleExecutionService executionService,
            TransactionTemplate transactionTemplate) {
        this.deliveryRepository = deliveryRepository;
        this.reportRepository = reportRepository;
        this.historyService = historyService;
        this.executionService = executionService;
        this.transactionTemplate = transactionTemplate;
    }

    public ReviewResultDelivery persistFirst(
            ReviewTask task, ReviewResultRequest request, String findingsJson,
            String ruleExecutionJson,
            RuleExecutionService.ValidatedExecution execution) {
        try {
            return transactionTemplate.execute(status ->
                    persistFirstInTransaction(task, request, findingsJson,
                            ruleExecutionJson, execution));
        } catch (DataIntegrityViolationException error) {
            if (!UniqueKeyViolationClassifier.isUniqueKeyViolation(error)) {
                throw error;
            }
            throw new ConcurrentDeliveryException(error);
        }
    }

    private ReviewResultDelivery persistFirstInTransaction(
            ReviewTask task, ReviewResultRequest request, String findingsJson,
            String ruleExecutionJson,
            RuleExecutionService.ValidatedExecution execution) {
        ReviewResultDelivery delivery = new ReviewResultDelivery(
                task.getId(), request.commitSha(), request.status(),
                findingsJson, PublishStatus.PENDING);
        delivery.applyRuleExecutionJson(ruleExecutionJson);
        ReviewResultDelivery saved = deliveryRepository.saveAndFlush(delivery);
        historyService.ensureHistory(task, saved);
        ReviewReport report = reportRepository.findByTaskId(task.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "structured report missing after history write"));
        executionService.persist(task.getId(),
                new RuleExecutionService.ReviewerReportRef(report.getId()),
                execution);
        return saved;
    }

    /**
     * Self-heal path for an identical duplicate whose stored delivery was
     * created before rule execution recording existed. Only fills a
     * missing buffer; a different value is rejected by the caller.
     */
    public void fillMissingExecution(
            ReviewTask task, ReviewResultDelivery delivery,
            String ruleExecutionJson,
            RuleExecutionService.ValidatedExecution execution) {
        transactionTemplate.executeWithoutResult(status -> {
            if (delivery.getRuleExecutionJson() == null) {
                delivery.applyRuleExecutionJson(ruleExecutionJson);
                deliveryRepository.saveAndFlush(delivery);
            }
            historyService.ensureHistory(task, delivery);
            ReviewReport report = reportRepository.findByTaskId(task.getId())
                    .orElseThrow(() -> new IllegalStateException(
                            "structured report missing after history write"));
            executionService.persist(task.getId(),
                    new RuleExecutionService.ReviewerReportRef(report.getId()),
                    execution);
        });
    }

    public static class ConcurrentDeliveryException extends RuntimeException {

        public ConcurrentDeliveryException(Throwable cause) {
            super(cause);
        }
    }
}
