package cn.codesentinel.rule.dto;

import java.util.List;

/**
 * A rule key with its complete immutable version list (newest first).
 */
public record RuleDefinitionDetailResponse(
        RuleDefinitionResponse latest,
        List<RuleDefinitionResponse> versions) {

    public RuleDefinitionDetailResponse {
        versions = versions == null ? List.of() : List.copyOf(versions);
    }
}
