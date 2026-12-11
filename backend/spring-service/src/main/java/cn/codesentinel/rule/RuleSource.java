package cn.codesentinel.rule;

import java.util.Locale;

public enum RuleSource {
    AI,
    CUSTOM,
    STATIC;

    public static RuleSource parse(String value) {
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
