package cn.codesentinel.rule;

/**
 * One rule management API failure with a safe error code (REV 3 §13.8).
 * The message is diagnostic only and is never returned verbatim.
 */
public class RuleApiException extends RuntimeException {

    private final int status;
    private final String code;
    private final String field;
    private final String reason;

    public RuleApiException(int status, String code, String message) {
        this(status, code, null, null, message);
    }

    public RuleApiException(int status, String code, String field,
                            String reason, String message) {
        super(message);
        this.status = status;
        this.code = code;
        this.field = field;
        this.reason = reason;
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public String field() {
        return field;
    }

    public String reason() {
        return reason;
    }

    public static RuleApiException notFound(String code, String message) {
        return new RuleApiException(404, code, message);
    }

    public static RuleApiException conflict(String code, String message) {
        return new RuleApiException(409, code, message);
    }

    public static RuleApiException invalid(String field, String reason) {
        return new RuleApiException(422, "invalid_rule", field, reason,
                field + " is invalid: " + reason);
    }

    public static RuleApiException disabled() {
        return new RuleApiException(503, "rules_disabled",
                "custom rules are disabled");
    }
}
