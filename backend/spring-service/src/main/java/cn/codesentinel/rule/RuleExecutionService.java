package cn.codesentinel.rule;

import cn.codesentinel.rule.dto.RuleExecutionPayload;
import cn.codesentinel.rule.dto.RuleExecutionResponse;
import cn.codesentinel.rule.dto.RuleSnapshotResponse;
import cn.codesentinel.task.ReviewReport;
import cn.codesentinel.task.ReviewReportRepository;
import cn.codesentinel.task.ReviewResultFinding;
import cn.codesentinel.task.ReviewResultRejectedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Validation, persistence and query of per-rule execution records
 * (REV 3 §16 / §17). Execution-record writes intentionally throw instead
 * of degrading silently: the caller wraps them in the result-receipt
 * transaction and returns 5xx on failure.
 */
@Service
public class RuleExecutionService {

    private static final Set<String> SKIPPED_REASONS = Set.of(
            "LANGUAGE_MISMATCH", "PATH_MISMATCH", "DISABLED",
            "NO_MATCH", "CONTENT_UNAVAILABLE");
    private static final Set<String> FAILURE_REASONS = Set.of(
            "PROMPT_RENDER_ERROR", "INTERNAL_ERROR",
            "PATTERN_COMPILE_ERROR", "PATTERN_TIMEOUT",
            "PATTERN_BUDGET_EXCEEDED");
    private static final Set<String> BUDGET_REASONS = Set.of(
            RuleExclusionReason.LIMIT_EXCEEDED,
            RuleExclusionReason.RULE_COUNT_EXCEEDED,
            RuleExclusionReason.TOTAL_TEXT_EXCEEDED);
    private static final Set<String> EXCLUSION_REASONS = Set.of(
            RuleExclusionReason.SHADOWED,
            RuleExclusionReason.INVALID_RULE,
            RuleExclusionReason.LIMIT_EXCEEDED,
            RuleExclusionReason.RULE_COUNT_EXCEEDED,
            RuleExclusionReason.TOTAL_TEXT_EXCEEDED);

    private final ReviewRuleExecutionRepository executionRepository;
    private final ReviewReportRepository reportRepository;
    private final RuleSnapshotService snapshotService;

    public RuleExecutionService(
            ReviewRuleExecutionRepository executionRepository,
            ReviewReportRepository reportRepository,
            RuleSnapshotService snapshotService) {
        this.executionRepository = executionRepository;
        this.reportRepository = reportRepository;
        this.snapshotService = snapshotService;
    }

    /** Test/IT entry point; the production path supplies task owner/repo. */
    public ValidatedExecution validate(long taskId,
                                       RuleExecutionPayload payload,
                                       List<ReviewResultFinding> findings) {
        return validate(taskId, null, null, payload, findings);
    }

    public boolean hasFrozenSnapshot(long taskId) {
        return snapshotService.hasSnapshot(taskId);
    }

    /**
     * Fully validates the execution payload against the task's frozen
     * snapshot and its findings. Never writes and never re-resolves rules.
     */
    /** Compatibility overload for tests that do not model the task flag. */
    public ValidatedExecution validate(long taskId, String owner, String repo,
                                       RuleExecutionPayload payload,
                                       List<ReviewResultFinding> findings) {
        return validate(taskId, owner, repo, false, payload, findings);
    }

    /**
     * Production entry point: {@code rulesEnabledAtCreation} is the frozen
     * task value and, together with snapshot presence, decides whether
     * NOT_APPLICABLE is legal (REV 3.2 D4).
     */
    public ValidatedExecution validate(long taskId, String owner, String repo,
                                       boolean rulesEnabledAtCreation,
                                       RuleExecutionPayload payload,
                                       List<ReviewResultFinding> findings) {
        if (payload == null) {
            throw reject("rule_execution is required");
        }
        if (payload.schemaVersion() == null
                || payload.schemaVersion() != 1) {
            throw reject("rule_execution.schema_version must be 1");
        }
        RuleExecutionTaskStatus status =
                RuleExecutionTaskStatus.parse(payload.status());
        if (status == null) {
            throw reject("rule_execution.status is unsupported");
        }
        RuleSnapshotResponse snapshot = owner == null
                ? snapshotService.getSnapshotResponse(taskId)
                : snapshotService.getValidatedSnapshotResponse(taskId,
                        owner, repo);
        boolean unavailableSnapshot = snapshot != null
                && RuleSnapshotStatus.UNAVAILABLE.name()
                        .equals(snapshot.status());
        if (status == RuleExecutionTaskStatus.COMPLETE
                || status == RuleExecutionTaskStatus.PARTIAL) {
            if (snapshot == null) {
                throw reject(
                        "rule_execution requires an existing task snapshot");
            }
            if (unavailableSnapshot) {
                throw reject("rule_execution requires an available snapshot");
            }
            if (payload.snapshotId() == null) {
                throw reject("rule_execution.snapshot_id is required");
            }
            if (payload.snapshotId() != snapshot.snapshotId()) {
                throw reject("rule_execution.snapshot_id does not match the "
                        + "task");
            }
        } else {
            if (snapshot != null && payload.snapshotId() != null
                    && payload.snapshotId() != snapshot.snapshotId()) {
                throw reject("rule_execution.snapshot_id does not match the "
                        + "task");
            }
            if (status == RuleExecutionTaskStatus.NOT_APPLICABLE
                    && (snapshot != null || rulesEnabledAtCreation)) {
                throw reject("NOT_APPLICABLE requires rules disabled at "
                        + "creation and no frozen snapshot");
            }
            // REV 3.2 D2: UNAVAILABLE is only legal for an UNAVAILABLE
            // snapshot view, or for a missing snapshot frozen with rules on.
            if (status == RuleExecutionTaskStatus.UNAVAILABLE
                    && !(unavailableSnapshot
                        || (snapshot == null && rulesEnabledAtCreation))) {
                throw reject("UNAVAILABLE requires an UNAVAILABLE snapshot "
                        + "or a missing snapshot with rules enabled at "
                        + "creation");
            }
            if (unavailableSnapshot
                    && status != RuleExecutionTaskStatus.UNAVAILABLE) {
                throw reject("UNAVAILABLE snapshot requires UNAVAILABLE "
                        + "execution");
            }
        }

        List<RuleExecutionPayload.Record> records = payload.records();
        Map<String, RuleExecutionPayload.Record> byKey = new HashMap<>();
        Map<String, Integer> customFindingCounts =
                customFindingCounts(findings);
        for (RuleExecutionPayload.Record record : records) {
            if (record == null) {
                throw reject("rule_execution.records contains a null entry");
            }
            if (record.ruleKey() == null || record.ruleKey().isBlank()) {
                throw reject("rule_execution record rule_key is required");
            }
            if (byKey.putIfAbsent(record.ruleKey(), record) != null) {
                throw reject("rule_execution contains duplicate rule_key: "
                        + record.ruleKey());
            }
            validateRecord(record);
            int expectedFindings = customFindingCounts.getOrDefault(
                    key(record.ruleKey(), record.ruleVersion()), 0);
            if (record.findingCount() == null
                    || record.findingCount() != expectedFindings) {
                throw reject("rule_execution finding_count mismatch for "
                        + record.ruleKey());
            }
        }

        validateExclusions(payload, snapshot);
        validateCoverage(status, snapshot, payload, byKey);
        if (status == RuleExecutionTaskStatus.UNAVAILABLE
                || status == RuleExecutionTaskStatus.NOT_APPLICABLE) {
            if (!payload.records().isEmpty() || !payload.excluded().isEmpty()) {
                throw reject("UNAVAILABLE/NOT_APPLICABLE requires empty "
                        + "records and excluded");
            }
            RuleExecutionPayload.Totals zero = payload.totals();
            if (zero.checkedCount() != 0 || zero.skippedCount() != 0
                    || zero.failedCount() != 0
                    || zero.budgetExcludedCount() != 0) {
                throw reject("UNAVAILABLE/NOT_APPLICABLE requires zero totals");
            }
        }
        validateTotals(payload, status);

        Long snapshotId = snapshot == null ? null : snapshot.snapshotId();
        return new ValidatedExecution(status, snapshotId, snapshot,
                List.copyOf(records), payload.excluded());
    }

    /**
     * Idempotent write of all execution rows plus the report summary.
     * Must run inside the result-receipt transaction.
     */
    @Transactional
    public RuleExecutionSummary persist(long taskId, ReviewerReportRef report,
                                        ValidatedExecution execution) {
        for (RuleExecutionPayload.Record record :
                execution.records()) {
            ReviewRuleExecution existing = executionRepository
                    .findByTaskIdAndRuleKeyAndRuleVersion(taskId,
                            record.ruleKey(), record.ruleVersion())
                    .orElse(null);
            RuleExecutionStatus status = parseStatus(record.status());
            if (existing != null) {
                if (existing.getStatus() != status
                        || !Objects.equals(existing.getReason(),
                        record.reason())
                        || existing.getFindingCount() != nullValue(
                        record.findingCount())
                        || !Objects.equals(existing.getDurationMs(),
                        record.durationMs())) {
                    throw new ReviewResultRejectedException(409,
                            "rule execution record conflicts with an "
                                    + "existing result");
                }
                continue;
            }
            executionRepository.saveAndFlush(new ReviewRuleExecution(
                    taskId, report.reportId(), execution.snapshotId(),
                    record.ruleKey(), record.ruleVersion(), status,
                    record.reason(), nullValue(record.findingCount()),
                    record.durationMs()));
        }
        int checked = count(execution.recordsOrDefault(),
                RuleExecutionStatus.CHECKED);
        int failed = count(execution.recordsOrDefault(),
                RuleExecutionStatus.FAILED);
        int excluded = count(execution.recordsOrDefault(),
                RuleExecutionStatus.BUDGET_EXCLUDED);
        ReviewReport reviewReport = reportRepository
                .findById(report.reportId())
                .orElseThrow(() -> new IllegalStateException(
                        "review report disappeared during result receipt"));
        reviewReport.applyRuleSummary(execution.snapshotId(),
                execution.status().name(), checked, failed, excluded);
        reportRepository.save(reviewReport);
        return new RuleExecutionSummary(execution.status(), checked, failed,
                excluded, execution.snapshotId());
    }

    @Transactional(readOnly = true)
    public List<cn.codesentinel.rule.dto.RuleStatisticsResponse> statistics() {
        List<cn.codesentinel.rule.dto.RuleStatisticsResponse> result =
                new ArrayList<>();
        for (ReviewRuleExecutionRepository.RuleStatisticsRow row :
                executionRepository.findRuleStatistics()) {
            result.add(new cn.codesentinel.rule.dto.RuleStatisticsResponse(
                    row.getRuleKey(),
                    row.getExecutionCount() == null ? 0
                            : row.getExecutionCount(),
                    row.getFindingCount() == null ? 0 : row.getFindingCount(),
                    row.getFailedCount() == null ? 0 : row.getFailedCount(),
                    row.getExcludedCount() == null ? 0
                            : row.getExcludedCount()));
        }
        return List.copyOf(result);
    }

    @Transactional(readOnly = true)
    public RuleExecutionResponse getResponse(long taskId) {
        ReviewReport report = reportRepository.findByTaskId(taskId)
                .orElse(null);
        List<ReviewRuleExecution> rows = executionRepository
                .findByTaskIdOrderByRuleKeyAsc(taskId);
        RuleSnapshotResponse snapshot = snapshotService
                .getSnapshotResponse(taskId);
        if (report == null || report.getRuleExecutionStatus() == null) {
            return new RuleExecutionResponse(taskId,
                    snapshot == null ? null : snapshot.snapshotId(),
                    RuleExecutionTaskStatus.NOT_APPLICABLE.name(),
                    0, 0, 0, 0, List.of(),
                    snapshot == null ? List.of() : snapshot.excluded());
        }
        List<RuleExecutionResponse.Record> records = new ArrayList<>();
        int skipped = 0;
        for (ReviewRuleExecution row : rows) {
            records.add(new RuleExecutionResponse.Record(row.getRuleKey(),
                    row.getRuleVersion(), row.getStatus().name(),
                    row.getReason(), row.getFindingCount(),
                    row.getDurationMs()));
            if (row.getStatus() == RuleExecutionStatus.SKIPPED) {
                skipped++;
            }
        }
        return new RuleExecutionResponse(taskId,
                report.getRuleSnapshotId(),
                report.getRuleExecutionStatus(),
                report.getRulesCheckedCount(),
                skipped,
                report.getRulesFailedCount(),
                report.getRulesExcludedCount(),
                records,
                snapshot == null ? List.of() : snapshot.excluded());
    }

    private void validateRecord(RuleExecutionPayload.Record record) {
        RuleExecutionStatus status = parseStatus(record.status());
        if (status == null) {
            throw reject("rule_execution record status is unsupported");
        }
        if (record.ruleVersion() == null || record.ruleVersion() < 1) {
            throw reject("rule_execution record rule_version is invalid");
        }
        if (record.findingCount() == null || record.findingCount() < 0) {
            throw reject("rule_execution record finding_count is invalid");
        }
        String reason = record.reason();
        switch (status) {
            case CHECKED -> {
                if (reason != null) {
                    throw reject("CHECKED records must not carry a reason");
                }
            }
            case SKIPPED -> {
                if (!SKIPPED_REASONS.contains(reason)) {
                    throw reject("SKIPPED reason is unsupported");
                }
            }
            case FAILED -> {
                if (!FAILURE_REASONS.contains(reason)) {
                    throw reject("FAILED reason is unsupported");
                }
            }
            case BUDGET_EXCLUDED -> {
                if (!BUDGET_REASONS.contains(reason)) {
                    throw reject("BUDGET_EXCLUDED reason is unsupported");
                }
            }
            default -> throw reject("rule_execution record status is "
                    + "unsupported");
        }
    }

    private void validateExclusions(RuleExecutionPayload payload,
                                    RuleSnapshotResponse snapshot) {
        Set<String> seen = new HashSet<>();
        for (RuleExecutionPayload.Exclusion exclusion : payload.excluded()) {
            if (exclusion == null || exclusion.ruleKey() == null
                    || exclusion.ruleKey().isBlank()
                    || exclusion.ruleVersion() == null
                    || exclusion.ruleVersion() < 1
                    || exclusion.sourceRuleSetId() == null) {
                throw reject("rule_execution.excluded contains an invalid "
                        + "entry");
            }
            if (!EXCLUSION_REASONS.contains(exclusion.reason())) {
                throw reject("rule_execution exclusion reason is unsupported");
            }
            // REV 3.2 D1: identity is (rule_key, rule_version, reason).
            if (!seen.add(exclusion.ruleKey() + "#"
                    + exclusion.ruleVersion() + "#" + exclusion.reason())) {
                throw reject("rule_execution.excluded contains a duplicate "
                        + "triple");
            }
            if (snapshot != null
                    && !RuleExclusionReason.SHADOWED.equals(
                    exclusion.reason())
                    && snapshot.items().stream().anyMatch(item ->
                    item.ruleKey().equals(exclusion.ruleKey()))) {
                throw reject("non-SHADOWED exclusion overlaps an included "
                        + "winner: " + exclusion.ruleKey());
            }
            if (!BUDGET_REASONS.contains(exclusion.reason())
                    && !RuleExclusionReason.SHADOWED.equals(
                    exclusion.reason())
                    && payload.records().stream().anyMatch(record ->
                    record.ruleKey().equals(exclusion.ruleKey()))) {
                throw reject("excluded rule must not have an execution "
                        + "record: " + exclusion.ruleKey());
            }
            if (BUDGET_REASONS.contains(exclusion.reason())
                    && payload.records().stream().noneMatch(record ->
                    record.ruleKey().equals(exclusion.ruleKey())
                            && parseStatus(record.status())
                            == RuleExecutionStatus.BUDGET_EXCLUDED)) {
                throw reject("budget exclusion requires a BUDGET_EXCLUDED "
                        + "record: " + exclusion.ruleKey());
            }
        }
        if (snapshot != null) {
            Set<String> expected = new HashSet<>();
            for (RulePayloadExclusion exclusion : snapshot.excluded()) {
                expected.add(exclusion.ruleKey() + "#"
                        + exclusion.ruleVersion() + "#" + exclusion.reason());
            }
            Set<String> actual = new HashSet<>();
            for (RuleExecutionPayload.Exclusion exclusion : payload.excluded()) {
                actual.add(exclusion.ruleKey() + "#"
                        + exclusion.ruleVersion() + "#" + exclusion.reason());
            }
            if (!expected.equals(actual)) {
                throw reject("rule_execution.excluded does not match the "
                        + "task snapshot");
            }
        }
    }

    private void validateCoverage(RuleExecutionTaskStatus status,
                                  RuleSnapshotResponse snapshot,
                                  RuleExecutionPayload payload,
                                  Map<String, RuleExecutionPayload.Record>
                                          byKey) {
        if (status != RuleExecutionTaskStatus.COMPLETE
                && status != RuleExecutionTaskStatus.PARTIAL) {
            if (!payload.records().isEmpty()) {
                throw reject("UNAVAILABLE/NOT_APPLICABLE execution must not "
                        + "contain records");
            }
            return;
        }
        Set<String> expectedKeys = new HashSet<>();
        for (cn.codesentinel.rule.RulePayloadItem item : snapshot.items()) {
            expectedKeys.add(item.ruleKey());
            RuleExecutionPayload.Record record = byKey.get(item.ruleKey());
            if (record == null) {
                throw reject("missing execution record for rule "
                        + item.ruleKey());
            }
            if (record.ruleVersion() != item.ruleVersion()) {
                throw reject("execution record version mismatch for rule "
                        + item.ruleKey());
            }
        }
        for (RuleExecutionPayload.Record record : payload.records()) {
            RuleExecutionStatus recordStatus = parseStatus(record.status());
            if (!expectedKeys.contains(record.ruleKey())
                    && recordStatus != RuleExecutionStatus.BUDGET_EXCLUDED) {
                throw reject("execution record for unknown rule "
                        + record.ruleKey());
            }
            if (recordStatus == RuleExecutionStatus.BUDGET_EXCLUDED
                    && (snapshot == null || snapshot.excluded().stream()
                    .noneMatch(exclusion ->
                            exclusion.ruleKey().equals(record.ruleKey())
                                    && exclusion.ruleVersion()
                                    == record.ruleVersion()
                                    && BUDGET_REASONS.contains(
                                    exclusion.reason())))) {
                throw reject("BUDGET_EXCLUDED record has no matching budget "
                        + "exclusion: " + record.ruleKey());
            }
        }
    }

    private void validateTotals(RuleExecutionPayload payload,
                                RuleExecutionTaskStatus status) {
        RuleExecutionPayload.Totals totals = payload.totals();
        if (totals == null || totals.checkedCount() == null
                || totals.skippedCount() == null
                || totals.failedCount() == null
                || totals.budgetExcludedCount() == null) {
            throw reject("rule_execution.totals is required");
        }
        int checked = count(payload.records(), RuleExecutionStatus.CHECKED);
        int skipped = count(payload.records(), RuleExecutionStatus.SKIPPED);
        int failed = count(payload.records(), RuleExecutionStatus.FAILED);
        int excluded = count(payload.records(),
                RuleExecutionStatus.BUDGET_EXCLUDED);
        if (totals.checkedCount() != checked
                || totals.skippedCount() != skipped
                || totals.failedCount() != failed
                || totals.budgetExcludedCount() != excluded) {
            throw reject("rule_execution totals do not match the records");
        }
        if (status == RuleExecutionTaskStatus.COMPLETE
                && (failed > 0 || excluded > 0)) {
            throw reject("COMPLETE execution must not contain failures or "
                    + "budget exclusions");
        }
        if (status == RuleExecutionTaskStatus.PARTIAL
                && failed == 0 && excluded == 0) {
            throw reject("PARTIAL execution requires a failure or budget "
                    + "exclusion");
        }
    }

    private static Map<String, Integer> customFindingCounts(
            List<ReviewResultFinding> findings) {
        Map<String, Integer> counts = new HashMap<>();
        for (ReviewResultFinding finding : findings) {
            if ("CUSTOM".equalsIgnoreCase(finding.ruleSource())
                    && finding.ruleVersion() != null) {
                counts.merge(key(finding.ruleId(), finding.ruleVersion()), 1,
                        Integer::sum);
            }
        }
        return counts;
    }

    private static String key(String ruleKey, Integer version) {
        return ruleKey + "#" + version;
    }

    private static int count(List<RuleExecutionPayload.Record> records,
                             RuleExecutionStatus status) {
        return (int) records.stream()
                .filter(record -> parseStatus(record.status()) == status)
                .count();
    }

    private static int nullValue(Integer value) {
        return value == null ? 0 : value;
    }

    private static RuleExecutionStatus parseStatus(String value) {
        if (value == null) {
            return null;
        }
        try {
            return RuleExecutionStatus.valueOf(
                    value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    private static ReviewResultRejectedException reject(String reason) {
        return new ReviewResultRejectedException(422, reason);
    }

    public record ReviewerReportRef(long reportId) {
    }

    public record RuleExecutionSummary(RuleExecutionTaskStatus status,
                                       int checkedCount, int failedCount,
                                       int excludedCount, Long snapshotId) {
    }

    public record ValidatedExecution(RuleExecutionTaskStatus status,
                                     Long snapshotId,
                                     RuleSnapshotResponse snapshot,
                                     List<RuleExecutionPayload.Record> records,
                                     List<RuleExecutionPayload.Exclusion>
                                             excluded) {

        public ValidatedExecution {
            records = records == null ? List.of() : List.copyOf(records);
            excluded = excluded == null ? List.of() : List.copyOf(excluded);
        }

        /**
         * REV 3.2 D2/D6: the rule path can only force a degradation; it can
         * never forbid an overall DEGRADED caused by context or static
         * analysis. A COMPLETE rule execution with a READY snapshot allows
         * both COMPLETED and DEGRADED review results.
         */
        public boolean requiresDegradedReview() {
            if (status == RuleExecutionTaskStatus.PARTIAL
                    || status == RuleExecutionTaskStatus.UNAVAILABLE) {
                return true;
            }
            return snapshot != null && RuleSnapshotStatus.DEGRADED.name()
                    .equals(snapshot.status());
        }

        /** Kept for callers/tests that need the rule-derived minimum. */
        public String expectedReviewStatus() {
            return requiresDegradedReview() ? "DEGRADED" : "COMPLETED";
        }

        public boolean allowsReviewStatus(String reviewStatus) {
            if ("DEGRADED".equals(reviewStatus)) {
                return true;
            }
            return "COMPLETED".equals(reviewStatus) && !requiresDegradedReview();
        }

        List<RuleExecutionPayload.Record> recordsOrDefault() {
            return records;
        }
    }
}
