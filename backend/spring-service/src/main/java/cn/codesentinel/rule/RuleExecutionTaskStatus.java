package cn.codesentinel.rule;

/**
 * Task-level rule execution summary (REV 3 §10.7 / §16.3). Kept separate
 * from the per-rule {@link RuleExecutionStatus}: a task can be PARTIAL
 * while every recorded rule is individually CHECKED or SKIPPED.
 */
public enum RuleExecutionTaskStatus {
    COMPLETE,
    PARTIAL,
    UNAVAILABLE,
    NOT_APPLICABLE;

    public static RuleExecutionTaskStatus parse(String value) {
        if (value == null) {
            return null;
        }
        try {
            return valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException error) {
            return null;
        }
    }
}
