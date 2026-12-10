package cn.codesentinel.rule;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * One excluded rule of the frozen snapshot (REV 3 §6.2 / §8.5).
 * Exclusions never carry rule text.
 */
public record RulePayloadExclusion(
        @JsonProperty("rule_key") String ruleKey,
        @JsonProperty("rule_version") int ruleVersion,
        @JsonProperty("source_rule_set_id") long sourceRuleSetId,
        @JsonProperty("reason") String reason) {
}
