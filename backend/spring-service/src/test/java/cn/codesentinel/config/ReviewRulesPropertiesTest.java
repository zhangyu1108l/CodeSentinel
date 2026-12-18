package cn.codesentinel.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 13.0-B: the nested {@code review.rules.pattern.enabled} switch
 * must bind and must default to false when absent.
 */
class ReviewRulesPropertiesTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(
                    TestConfig.class);

    @Test
    void shouldDefaultPatternSwitchToFalse() {
        runner.run(context -> {
            ReviewRulesProperties properties = context.getBean(
                    ReviewRulesProperties.class);
            assertFalse(properties.patternEnabled());
            assertFalse(properties.pattern().enabled());
        });
    }

    @Test
    void shouldBindNestedPatternSwitch() {
        runner.withPropertyValues("review.rules.pattern.enabled=true")
                .run(context -> {
                    ReviewRulesProperties properties = context.getBean(
                            ReviewRulesProperties.class);
                    assertTrue(properties.patternEnabled());
                    assertTrue(properties.pattern().enabled());
                });
    }

    @EnableConfigurationProperties(ReviewRulesProperties.class)
    static class TestConfig {
    }
}
