package cn.codesentinel.rule.dto;

/**
 * Rule-dimension aggregate (REV 3 §13.6 #17).
 */
public record RuleStatisticsResponse(
        String ruleKey,
        long executionCount,
        long findingCount,
        long failedCount,
        long excludedCount) {
}
