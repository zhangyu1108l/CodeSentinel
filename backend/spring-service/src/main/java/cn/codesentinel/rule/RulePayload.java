package cn.codesentinel.rule;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Frozen rule execution input (REV 3 §8.5). The same shape is stored in
 * {@code rule_snapshot.payload_json} and returned by PrContext.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record RulePayload(
        @JsonProperty("schema_version") int schemaVersion,
        @JsonProperty("snapshot_id") long snapshotId,
        @JsonProperty("task_id") long taskId,
        @JsonProperty("repository") String repository,
        @JsonProperty("hash") String hash,
        @JsonProperty("status") String status,
        @JsonProperty("reason") String reason,
        @JsonProperty("excluded_count") int excludedCount,
        @JsonProperty("excluded") List<RulePayloadExclusion> excluded,
        @JsonProperty("items") List<RulePayloadItem> items) {

    public RulePayload {
        excluded = excluded == null ? List.of() : List.copyOf(excluded);
        items = items == null ? List.of() : List.copyOf(items);
    }

    public RulePayload withUnavailable(String unavailableReason) {
        return new RulePayload(schemaVersion, snapshotId, taskId, repository,
                hash, RuleSnapshotStatus.UNAVAILABLE.name(), unavailableReason,
                excludedCount, excluded, items);
    }

    /**
     * REV 3.2 D3: an UNAVAILABLE view must never echo items or excluded,
     * even when the stored payload was parseable. Server-side audit may
     * keep the original object; the result path always uses this view.
     */
    public RulePayload withClearedUnavailableView() {
        return new RulePayload(schemaVersion, snapshotId, taskId, repository,
                hash, RuleSnapshotStatus.UNAVAILABLE.name(), reason, 0,
                List.of(), List.of());
    }
}
