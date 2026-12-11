package cn.codesentinel.rule.dto;

import java.util.List;

/**
 * Rule set header plus its current members (REV 3 §13.3 #9).
 */
public record RuleSetDetailResponse(
        RuleSetResponse ruleSet,
        List<RuleSetItemResponse> items) {

    public RuleSetDetailResponse {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
