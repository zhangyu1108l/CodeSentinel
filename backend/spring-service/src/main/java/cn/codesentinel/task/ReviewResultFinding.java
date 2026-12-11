package cn.codesentinel.task;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * One finding of the AI review result transport payload (Phase 9.5.3B1),
 * extended in Phase 12.2 with the optional rule attribution fields.
 *
 * <p>Field names and types mirror the Python {@code ReviewFinding} model
 * with snake_case JSON keys. {@code rule_source} is null for historical /
 * AI findings, {@code CUSTOM} for a finding attributed to a frozen rule
 * snapshot item. The nullable component types are intentional: a missing
 * JSON field must be detectable during validation instead of silently
 * becoming a default value.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReviewResultFinding(
        @JsonProperty("category") String category,
        @JsonProperty("severity") String severity,
        @JsonProperty("confidence") Double confidence,
        @JsonProperty("rule_id") String ruleId,
        @JsonProperty("title") String title,
        @JsonProperty("file_path") String filePath,
        @JsonProperty("start_line") Integer startLine,
        @JsonProperty("end_line") Integer endLine,
        @JsonProperty("description") String description,
        @JsonProperty("reason") String reason,
        @JsonProperty("suggestion") String suggestion,
        @JsonProperty("references") List<String> references,
        @JsonProperty("rule_source") String ruleSource,
        @JsonProperty("rule_version") Integer ruleVersion) {

    /**
     * Backwards-compatible constructor used by Phase 9/10 code and tests
     * that predate rule attribution.
     */
    public ReviewResultFinding(String category, String severity,
                               Double confidence, String ruleId, String title,
                               String filePath, Integer startLine,
                               Integer endLine, String description,
                               String reason, String suggestion,
                               List<String> references) {
        this(category, severity, confidence, ruleId, title, filePath,
                startLine, endLine, description, reason, suggestion,
                references, null, null);
    }
}
