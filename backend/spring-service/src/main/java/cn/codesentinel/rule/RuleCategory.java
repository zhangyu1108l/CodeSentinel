package cn.codesentinel.rule;

import java.util.Locale;

public enum RuleCategory {
    BUG,
    SECURITY,
    PERFORMANCE,
    QUALITY;

    public static RuleCategory parse(String value) {
        if (value == null) {
            return null;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            return null;
        }
    }
}
