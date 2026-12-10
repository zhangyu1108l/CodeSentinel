package cn.codesentinel.rule.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Create rule set request (REV 3 §13.3 #7).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RuleSetRequest(
        @JsonProperty("name") String name,
        @JsonProperty("scope") String scope,
        @JsonProperty("description") String description) {
}
