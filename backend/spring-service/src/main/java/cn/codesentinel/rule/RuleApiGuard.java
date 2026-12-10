package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.security.InternalTokenMatcher;
import org.springframework.stereotype.Component;

/**
 * Shared fail-closed gate of the rule management API (REV 3 §13.1).
 * Authentication is checked before the feature gate: an unauthenticated
 * caller always receives 401, never 503.
 */
@Component
public class RuleApiGuard {

    private final ReviewRulesProperties properties;

    public RuleApiGuard(ReviewRulesProperties properties) {
        this.properties = properties;
    }

    public void check(String providedToken) {
        if (!InternalTokenMatcher.matches(properties.internalToken(),
                providedToken)) {
            throw new RuleApiException(401, "unauthorized",
                    "invalid or missing internal token");
        }
        if (!properties.enabled()) {
            throw RuleApiException.disabled();
        }
    }
}
