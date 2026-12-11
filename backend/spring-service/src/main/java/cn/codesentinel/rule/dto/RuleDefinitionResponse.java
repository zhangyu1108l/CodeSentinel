package cn.codesentinel.rule.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * One rule definition version (camelCase management response).
 */
public record RuleDefinitionResponse(
        long id,
        String ruleKey,
        int version,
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
        String status,
        LocalDateTime createdAt) {

    public RuleDefinitionResponse {
        languages = languages == null ? List.of() : List.copyOf(languages);
        pathGlobs = pathGlobs == null ? List.of() : List.copyOf(pathGlobs);
        references = references == null ? List.of() : List.copyOf(references);
    }
}
