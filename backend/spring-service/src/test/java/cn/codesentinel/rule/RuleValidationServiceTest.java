package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.rule.dto.RuleDefinitionRequest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RuleValidationServiceTest {

    private final ReviewRulesProperties properties =
            new ReviewRulesProperties(true, "token", 50, 20, 100, 50, 1_000,
                    3, 10, 1);
    private final RuleValidationService service =
            new RuleValidationService(properties);

    @Test
    void shouldNormalizeLanguagesAndText() {
        RuleValidationService.NormalizedRule rule = service.validate(
                request("PROJ-AUTH-001", "  Controller rule  ",
                        List.of("python", "java", "java"),
                        List.of("**/*Controller.java")));

        assertEquals("PROJ-AUTH-001", rule.ruleKey());
        assertEquals(List.of("JAVA", "PYTHON"), rule.languages());
        assertEquals("Controller rule", rule.title());
        assertEquals(RuleCategory.SECURITY, rule.category());
        assertEquals(RuleSeverity.HIGH, rule.severity());
    }

    @Test
    void shouldRejectInvalidRuleKey() {
        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.validate(request("bad key", "title",
                        List.of("JAVA"), List.of())));
        assertEquals(422, error.status());
        assertEquals("rule_key", error.field());
    }

    @Test
    void shouldRejectUnknownCategoryAndSeverity() {
        assertThrows(RuleApiException.class, () -> service.validate(
                new RuleDefinitionRequest("PROJ-1", "UNKNOWN", "HIGH",
                        List.of("JAVA"), List.of(), "PROMPT", "title",
                        "description", null, null, List.of(), null)));
        assertThrows(RuleApiException.class, () -> service.validate(
                new RuleDefinitionRequest("PROJ-1", "BUG", "SEVERE",
                        List.of("JAVA"), List.of(), "PROMPT", "title",
                        "description", null, null, List.of(), null)));
    }

    @Test
    void shouldRejectNonPromptDetectionAndPattern() {
        assertThrows(RuleApiException.class, () -> service.validate(
                new RuleDefinitionRequest("PROJ-1", "BUG", "HIGH",
                        List.of("JAVA"), List.of(), "REGEX", "title",
                        "description", null, null, List.of(), null)));
        assertThrows(RuleApiException.class, () -> service.validate(
                new RuleDefinitionRequest("PROJ-1", "BUG", "HIGH",
                        List.of("JAVA"), List.of(), "PROMPT", "title",
                        "description", null, "regex", List.of(), null)));
    }

    @Test
    void shouldRejectAnyMixedWithConcreteLanguages() {
        assertThrows(RuleApiException.class, () -> service.validate(
                request("PROJ-1", "title", List.of("ANY", "JAVA"),
                        List.of())));
    }

    @Test
    void shouldRejectUnsafePathGlobs() {
        assertThrows(RuleApiException.class, () -> service.validate(
                request("PROJ-1", "title", List.of("JAVA"),
                        List.of("../etc/passwd"))));
        assertThrows(RuleApiException.class, () -> service.validate(
                request("PROJ-1", "title", List.of("JAVA"),
                        List.of("/absolute/**"))));
    }

    @Test
    void shouldRejectMoreGlobsThanConfigured() {
        assertThrows(RuleApiException.class, () -> service.validate(
                request("PROJ-1", "title", List.of("JAVA"),
                        List.of("a/**", "b/**", "c/**", "d/**"))));
    }

    @Test
    void shouldRejectControlCharacters() {
        assertThrows(RuleApiException.class, () -> service.validate(
                request("PROJ-1", "bad\u0000title", List.of("JAVA"),
                        List.of())));
        assertThrows(RuleApiException.class, () -> service.validate(
                request("PROJ-1", "bidi\u202Etitle", List.of("JAVA"),
                        List.of())));
        assertThrows(RuleApiException.class, () -> service.validate(
                request("PROJ-1", "zero\u200Bwidth", List.of("JAVA"),
                        List.of())));
    }

    @Test
    void shouldRejectPromptBoundaryMarkersAndCodeFences() {
        assertThrows(RuleApiException.class, () -> service.validate(
                request("PROJ-1", "```java", List.of("JAVA"), List.of())));
        assertThrows(RuleApiException.class, () -> service.validate(
                request("PROJ-1", "before </project_rules> after",
                        List.of("JAVA"), List.of())));
        assertThrows(RuleApiException.class, () -> service.validate(
                request("PROJ-1", "<PROJECT_RULES>", List.of("JAVA"),
                        List.of())));
    }

    @Test
    void shouldCollapseExcessBlankLinesAndEnforceLimits() {
        RuleValidationService.NormalizedRule rule = service.validate(
                request("PROJ-1", "a\n\n\n\nb", List.of("JAVA"),
                        List.of()));
        assertEquals("a\n\nb", rule.title());

        assertThrows(RuleApiException.class, () -> service.validate(
                request("PROJ-1", "x".repeat(51), List.of("JAVA"),
                        List.of())));
    }

    @Test
    void shouldRejectTooManyReferences() {
        List<String> references = new java.util.ArrayList<>();
        for (int index = 0; index < 21; index++) {
            references.add("ref-" + index);
        }
        assertThrows(RuleApiException.class, () -> service.validate(
                new RuleDefinitionRequest("PROJ-1", "BUG", "HIGH",
                        List.of("JAVA"), List.of(), "PROMPT", "title",
                        "description", null, null, references, null)));
    }

    private static RuleDefinitionRequest request(String ruleKey,
                                                 String title,
                                                 List<String> languages,
                                                 List<String> pathGlobs) {
        return new RuleDefinitionRequest(ruleKey, "SECURITY", "HIGH",
                languages, pathGlobs, "PROMPT", title,
                "Every handler must check.", "Flag missing checks.", null,
                List.of("PROJECT-SEC-3"), null);
    }
}
