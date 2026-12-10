package cn.codesentinel.rule;

/**
 * Per-rule execution status (REV 3 §10.7 / §16.3). Budget exclusions are
 * deliberately distinct from execution failures.
 */
public enum RuleExecutionStatus {
    CHECKED,
    SKIPPED,
    FAILED,
    BUDGET_EXCLUDED
}
