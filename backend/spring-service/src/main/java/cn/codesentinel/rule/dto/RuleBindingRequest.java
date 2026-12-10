package cn.codesentinel.rule.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Binding upsert request (REV 3 §13.4 #11). A null priority applies the
 * scope default (PROJECT 100 / TEAM 200 / GLOBAL 300).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RuleBindingRequest(
        @JsonProperty("priority") Integer priority,
        @JsonProperty("enabled") Boolean enabled) {
}
