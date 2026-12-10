package cn.codesentinel.rule.dto;

import java.util.List;

/**
 * Effective-rule preview response (REV 3 §13.5). Same content as the
 * future task snapshot, so preview cannot diverge from execution.
 */
public record EffectiveRulesResponse(
        String repository,
        long repositoryId,
        int schemaVersion,
        int resolutionPolicyVersion,
        String hash,
        String status,
        int ruleCount,
        int excludedCount,
        List<EffectiveRuleItem> items,
        List<EffectiveRuleExclusion> excluded) {

    public EffectiveRulesResponse {
        items = items == null ? List.of() : List.copyOf(items);
        excluded = excluded == null ? List.of() : List.copyOf(excluded);
    }
}
