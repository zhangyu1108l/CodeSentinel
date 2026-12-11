package cn.codesentinel.rule.dto;

import cn.codesentinel.rule.RulePayloadExclusion;
import cn.codesentinel.rule.RulePayloadItem;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Frozen task snapshot returned by the internal audit endpoint
 * (REV 3 §13.6 #15). Content comes from the snapshot, never from the
 * current rule tables.
 */
public record RuleSnapshotResponse(
        long taskId,
        long snapshotId,
        long repositoryId,
        int schemaVersion,
        int resolutionPolicyVersion,
        String hash,
        String status,
        int ruleCount,
        int excludedCount,
        LocalDateTime createdAt,
        List<RulePayloadItem> items,
        List<RulePayloadExclusion> excluded) {

    public RuleSnapshotResponse {
        items = items == null ? List.of() : List.copyOf(items);
        excluded = excluded == null ? List.of() : List.copyOf(excluded);
    }
}
