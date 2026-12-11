package cn.codesentinel.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Custom rule feature configuration (Phase 12.2 / REV 3 §9.4).
 *
 * <p>{@code enabled} defaults to false so deploying the code without the
 * DDL or without a configured internal token cannot change production
 * behaviour. The limits mirror the accepted design and are enforced by
 * both the write path and the resolution budget.
 */
@ConfigurationProperties(prefix = "review.rules")
public record ReviewRulesProperties(
        boolean enabled,
        String internalToken,
        int maxRules,
        int maxInstructionChars,
        int maxDescriptionChars,
        int maxTitleChars,
        int maxTotalChars,
        int maxPathGlobs,
        int maxSetItems,
        int resolutionPolicyVersion) {

    public static final int SCHEMA_VERSION = 1;

    private static final int DEFAULT_MAX_RULES = 50;
    private static final int DEFAULT_MAX_INSTRUCTION_CHARS = 500;
    private static final int DEFAULT_MAX_DESCRIPTION_CHARS = 2_000;
    private static final int DEFAULT_MAX_TITLE_CHARS = 200;
    private static final int DEFAULT_MAX_TOTAL_CHARS = 8_000;
    private static final int DEFAULT_MAX_PATH_GLOBS = 10;
    private static final int DEFAULT_MAX_SET_ITEMS = 100;
    private static final int DEFAULT_RESOLUTION_POLICY_VERSION = 1;

    public ReviewRulesProperties {
        internalToken = internalToken == null ? "" : internalToken;
        maxRules = maxRules > 0 ? maxRules : DEFAULT_MAX_RULES;
        maxInstructionChars = maxInstructionChars > 0
                ? maxInstructionChars : DEFAULT_MAX_INSTRUCTION_CHARS;
        maxDescriptionChars = maxDescriptionChars > 0
                ? maxDescriptionChars : DEFAULT_MAX_DESCRIPTION_CHARS;
        maxTitleChars = maxTitleChars > 0
                ? maxTitleChars : DEFAULT_MAX_TITLE_CHARS;
        maxTotalChars = maxTotalChars > 0
                ? maxTotalChars : DEFAULT_MAX_TOTAL_CHARS;
        maxPathGlobs = maxPathGlobs > 0
                ? maxPathGlobs : DEFAULT_MAX_PATH_GLOBS;
        maxSetItems = maxSetItems > 0
                ? maxSetItems : DEFAULT_MAX_SET_ITEMS;
        resolutionPolicyVersion = resolutionPolicyVersion > 0
                ? resolutionPolicyVersion
                : DEFAULT_RESOLUTION_POLICY_VERSION;
    }
}
