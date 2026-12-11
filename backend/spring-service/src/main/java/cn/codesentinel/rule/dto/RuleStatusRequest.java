package cn.codesentinel.rule.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Rule status transition request (REV 3 §13.2 #6). Only content-free
 * lifecycle changes are allowed; rule bodies are immutable per version.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RuleStatusRequest(
        @JsonProperty("status") String status) {
}
