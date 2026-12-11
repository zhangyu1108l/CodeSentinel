package cn.codesentinel.rule.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Raw per-rule execution payload returned by the Python service
 * (REV 3 §10.7 / §16.5). Nullable numeric fields make a missing field
 * detectable instead of silently defaulting.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RuleExecutionPayload(
        @JsonProperty("schema_version") Integer schemaVersion,
        @JsonProperty("snapshot_id") Long snapshotId,
        @JsonProperty("status") String status,
        @JsonProperty("totals") Totals totals,
        @JsonProperty("excluded") List<Exclusion> excluded,
        @JsonProperty("records") List<Record> records) {

    public RuleExecutionPayload {
        excluded = excluded == null ? List.of() : List.copyOf(excluded);
        records = records == null ? List.of() : List.copyOf(records);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Totals(
            @JsonProperty("checked_count") Integer checkedCount,
            @JsonProperty("skipped_count") Integer skippedCount,
            @JsonProperty("failed_count") Integer failedCount,
            @JsonProperty("budget_excluded_count") Integer budgetExcludedCount) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Exclusion(
            @JsonProperty("rule_key") String ruleKey,
            @JsonProperty("rule_version") Integer ruleVersion,
            @JsonProperty("source_rule_set_id") Long sourceRuleSetId,
            @JsonProperty("reason") String reason) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Record(
            @JsonProperty("rule_key") String ruleKey,
            @JsonProperty("rule_version") Integer ruleVersion,
            @JsonProperty("status") String status,
            @JsonProperty("reason") String reason,
            @JsonProperty("finding_count") Integer findingCount,
            @JsonProperty("duration_ms") Integer durationMs) {
    }
}
