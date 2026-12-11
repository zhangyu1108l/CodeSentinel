package cn.codesentinel.rule.dto;

/**
 * One rule set member. {@code ruleVersion} is the definition version
 * currently referenced, not a mutable set version.
 */
public record RuleSetItemResponse(
        long id,
        String ruleKey,
        long ruleDefinitionId,
        int ruleVersion,
        int position,
        String severityOverride,
        boolean enabled) {
}
