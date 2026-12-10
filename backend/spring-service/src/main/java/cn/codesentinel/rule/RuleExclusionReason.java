package cn.codesentinel.rule;

/**
 * Exclusion reasons stored in {@code rule_snapshot.exclusions_json}.
 * These are finite codes and never carry source text.
 */
public final class RuleExclusionReason {

    public static final String SHADOWED = "SHADOWED";
    public static final String LIMIT_EXCEEDED = "LIMIT_EXCEEDED";
    public static final String RULE_COUNT_EXCEEDED = "RULE_COUNT_EXCEEDED";
    public static final String TOTAL_TEXT_EXCEEDED = "TOTAL_TEXT_EXCEEDED";
    public static final String INVALID_RULE = "INVALID_RULE";

    private RuleExclusionReason() {
    }
}
