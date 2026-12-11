package cn.codesentinel.rule;

/**
 * Detection strategy of a rule version. PATTERN is reserved for a later
 * phase; Phase 12 only writes and executes PROMPT. A snapshot containing
 * PATTERN is rejected by the consumer as UNAVAILABLE with reason
 * rule_type_unsupported (Python: RULE_TYPE_UNSUPPORTED).
 */
public enum RuleDetectionType {
    PROMPT,
    PATTERN
}
