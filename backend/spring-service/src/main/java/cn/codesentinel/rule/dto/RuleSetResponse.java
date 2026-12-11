package cn.codesentinel.rule.dto;

import java.time.LocalDateTime;

/**
 * Rule set header (camelCase management response).
 */
public record RuleSetResponse(
        long id,
        String name,
        String scope,
        String description,
        int revision,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
