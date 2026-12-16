package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RuleApiGuardTest {

    @Test
    void shouldRejectUnauthenticatedCallBeforeFeatureGate() {
        RuleApiGuard guard = new RuleApiGuard(
                new ReviewRulesProperties(false, "secret", 0, 0, 0, 0, 0, 0,
                        0, 0, new ReviewRulesProperties.PatternSettings(
                                false)));

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> guard.check(null));
        assertEquals(401, error.status());
        assertEquals("unauthorized", error.code());

        error = assertThrows(RuleApiException.class,
                () -> guard.check("wrong"));
        assertEquals(401, error.status());
    }

    @Test
    void shouldReturn503WhenAuthenticatedButFeatureDisabled() {
        RuleApiGuard guard = new RuleApiGuard(
                new ReviewRulesProperties(false, "secret", 0, 0, 0, 0, 0, 0,
                        0, 0, new ReviewRulesProperties.PatternSettings(
                                false)));

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> guard.check("secret"));
        assertEquals(503, error.status());
        assertEquals("rules_disabled", error.code());
    }

    @Test
    void shouldAllowAuthenticatedCallWhenEnabled() {
        RuleApiGuard guard = new RuleApiGuard(
                new ReviewRulesProperties(true, "secret", 0, 0, 0, 0, 0, 0,
                        0, 0, new ReviewRulesProperties.PatternSettings(
                                false)));

        assertDoesNotThrow(() -> guard.check("secret"));
    }

    @Test
    void shouldFailClosedWhenNoTokenIsConfigured() {
        RuleApiGuard guard = new RuleApiGuard(
                new ReviewRulesProperties(true, "", 0, 0, 0, 0, 0, 0, 0, 0,
                        new ReviewRulesProperties.PatternSettings(false)));

        assertThrows(RuleApiException.class, () -> guard.check(null));
        assertThrows(RuleApiException.class, () -> guard.check(""));
    }
}
