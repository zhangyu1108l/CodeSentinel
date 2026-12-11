package cn.codesentinel.rule.dto;

import cn.codesentinel.rule.RulePayloadExclusion;

import java.util.List;

/**
 * Per-rule execution records plus the task-level summary (REV 3 §13.6 #16).
 */
public record RuleExecutionResponse(
        long taskId,
        Long snapshotId,
        String status,
        int checkedCount,
        int skippedCount,
        int failedCount,
        int budgetExcludedCount,
        List<Record> records,
        List<RulePayloadExclusion> excluded) {

    public RuleExecutionResponse {
        records = records == null ? List.of() : List.copyOf(records);
        excluded = excluded == null ? List.of() : List.copyOf(excluded);
    }

    public record Record(
            String ruleKey,
            int ruleVersion,
            String status,
            String reason,
            int findingCount,
            Integer durationMs) {
    }
}
