package cn.codesentinel.rule.dto;

import java.util.List;

/**
 * Effective-rule preview item (camelCase preview API).
 */
public record EffectiveRuleItem(
        String ruleKey,
        int ruleVersion,
        String category,
        String severity,
        List<String> languages,
        List<String> pathGlobs,
        String detectionType,
        String title,
        String description,
        String instruction,
        String pattern,
        List<String> references,
        long sourceRuleSetId) {

    public EffectiveRuleItem {
        languages = languages == null ? List.of() : List.copyOf(languages);
        pathGlobs = pathGlobs == null ? List.of() : List.copyOf(pathGlobs);
        references = references == null ? List.of() : List.copyOf(references);
    }
}
