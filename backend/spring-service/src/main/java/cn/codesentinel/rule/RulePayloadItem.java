package cn.codesentinel.rule;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * One effective rule inside the frozen snapshot payload (REV 3 §8.5).
 * JSON field names are snake_case because this record is the
 * cross-language execution contract consumed by the Python AI service.
 */
public record RulePayloadItem(
        @JsonProperty("rule_key") String ruleKey,
        @JsonProperty("rule_version") int ruleVersion,
        @JsonProperty("category") String category,
        @JsonProperty("severity") String severity,
        @JsonProperty("languages") List<String> languages,
        @JsonProperty("path_globs") List<String> pathGlobs,
        @JsonProperty("detection_type") String detectionType,
        @JsonProperty("title") String title,
        @JsonProperty("description") String description,
        @JsonProperty("instruction") String instruction,
        @JsonProperty("pattern") String pattern,
        @JsonProperty("references") List<String> references) {

    public RulePayloadItem {
        languages = languages == null ? List.of() : List.copyOf(languages);
        pathGlobs = pathGlobs == null ? List.of() : List.copyOf(pathGlobs);
        references = references == null ? List.of() : List.copyOf(references);
    }

    public static RulePayloadItem from(RuleDefinition definition,
                                       RuleSeverity effectiveSeverity,
                                       List<String> languages,
                                       List<String> pathGlobs,
                                       List<String> references) {
        return new RulePayloadItem(
                definition.getRuleKey(),
                definition.getVersion(),
                definition.getCategory().name(),
                effectiveSeverity.name(),
                languages,
                pathGlobs,
                definition.getDetectionType().name(),
                definition.getTitle(),
                definition.getDescription(),
                definition.getInstruction(),
                definition.getPattern(),
                references);
    }
}
