package cn.codesentinel.rule;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Safe error body of the rule management API (REV 3 §9.5 / §13.8).
 * Never contains rule text, SQL or a stack trace.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RuleError(String error, String field, String reason) {

    public RuleError(String error) {
        this(error, null, null);
    }
}
