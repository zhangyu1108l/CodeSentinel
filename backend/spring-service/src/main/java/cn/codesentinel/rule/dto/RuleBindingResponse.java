package cn.codesentinel.rule.dto;

/**
 * Current repository binding (REV 3 §13.4 #13).
 */
public record RuleBindingResponse(
        long id,
        long repositoryId,
        String owner,
        String repo,
        long ruleSetId,
        String ruleSetName,
        int priority,
        boolean enabled) {
}
