package cn.codesentinel.rule.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Create-rule / append-version request (REV 3 §13.2). snake_case is the
 * documented transport shape; camelCase aliases keep the endpoint
 * tolerant for the internal dashboard tooling.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RuleDefinitionRequest(
        @JsonProperty("rule_key") @JsonAlias("ruleKey") String ruleKey,
        @JsonProperty("category") @JsonAlias("category") String category,
        @JsonProperty("severity") @JsonAlias("severity") String severity,
        @JsonProperty("languages") @JsonAlias("languages") List<String> languages,
        @JsonProperty("path_globs") @JsonAlias("pathGlobs") List<String> pathGlobs,
        @JsonProperty("detection_type") @JsonAlias("detectionType")
        String detectionType,
        @JsonProperty("title") @JsonAlias("title") String title,
        @JsonProperty("description") @JsonAlias("description")
        String description,
        @JsonProperty("instruction") @JsonAlias("instruction")
        String instruction,
        @JsonProperty("pattern") @JsonAlias("pattern") String pattern,
        @JsonProperty("references") @JsonAlias("references")
        List<String> references,
        @JsonProperty("expected_latest_version")
        @JsonAlias("expectedLatestVersion") Integer expectedLatestVersion) {
}
