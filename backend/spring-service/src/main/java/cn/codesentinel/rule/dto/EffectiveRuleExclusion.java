package cn.codesentinel.rule.dto;

/**
 * Effective-rule preview exclusion (camelCase preview API).
 */
public record EffectiveRuleExclusion(
        String ruleKey,
        int ruleVersion,
        long sourceRuleSetId,
        String reason) {
}
