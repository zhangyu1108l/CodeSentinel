package cn.codesentinel.rule.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Full membership replacement (REV 3 §13.3 #10): the caller supplies
 * the complete ordered list, never incremental adds/removes.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RuleSetItemsRequest(
        @JsonProperty("expected_revision")
        @com.fasterxml.jackson.annotation.JsonAlias("expectedRevision")
        Integer expectedRevision,
        @JsonProperty("items") List<Item> items) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(
            @JsonProperty("rule_key")
            @com.fasterxml.jackson.annotation.JsonAlias("ruleKey")
            String ruleKey,
            @JsonProperty("rule_definition_id")
            @com.fasterxml.jackson.annotation.JsonAlias("ruleDefinitionId")
            Long ruleDefinitionId,
            @JsonProperty("severity_override")
            @com.fasterxml.jackson.annotation.JsonAlias("severityOverride")
            String severityOverride,
            @JsonProperty("enabled") Boolean enabled) {
    }
}
