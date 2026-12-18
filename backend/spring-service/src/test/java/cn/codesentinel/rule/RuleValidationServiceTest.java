package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.rule.dto.RuleDefinitionRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RuleValidationServiceTest {

    private final ReviewRulesProperties properties =
            new ReviewRulesProperties(true, "token", 50, 20, 100, 50, 1_000,
                    3, 10, 1,
                    new ReviewRulesProperties.PatternSettings(true));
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
        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.validate(
                        new RuleDefinitionRequest("PROJ-1", "BUG", "HIGH",
                                List.of("JAVA"), List.of(), "PROMPT", "title",
                                "description", "Flag it.", "regex",
                                List.of(), null)));
        assertEquals("pattern", error.field());
        assertEquals("unsupported", error.reason());
    }

    @Test
    void shouldAcceptValidPatternRuleWhenSwitchEnabled() {
        RuleValidationService.NormalizedRule rule = service.validate(
                patternRequest("execute\\s*\\(.*\\+.*\\)"));

        assertEquals(RuleDetectionType.PATTERN, rule.detectionType());
        assertEquals("execute\\s*\\(.*\\+.*\\)", rule.pattern());
    }

    @Test
    void shouldRejectPatternRuleWhenSwitchDisabled() {
        RuleValidationService disabled = new RuleValidationService(
                new ReviewRulesProperties(true, "token", 50, 20, 100, 50,
                        1_000, 3, 10, 1,
                        new ReviewRulesProperties.PatternSettings(false)));

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> disabled.validate(
                        patternRequest("execute\\s*\\(")));

        assertEquals(422, error.status());
        assertEquals("invalid_rule", error.code());
        assertEquals("detection_type", error.field());
        assertEquals("pattern_disabled", error.reason());
    }

    @Test
    void shouldRejectMissingOrInvalidPatternDialect() {
        assertPatternRejected(null, "empty");
        assertPatternRejected("x".repeat(201), "too_long");
        assertPatternRejected("foo\nbar", "newline");
        assertPatternRejected("foo(?=bar)", "lookaround");
        assertPatternRejected("a*", "zero_width");
        assertPatternRejected("(a+)+", "nested_quantifier");
        assertPatternRejected("[a&&b]", "character_class_operation");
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
    void shouldValidatePathGlobsAgainstSharedVectors() throws Exception {
        JsonNode root = new ObjectMapper().readTree(Files.readString(
                Path.of("..", "..", "test-vectors",
                        "repo-path-vectors.json"),
                StandardCharsets.UTF_8));
        JsonNode cases = root.get("cases");
        assertEquals(59, cases.size());

        for (JsonNode vector : cases) {
            String name = vector.get("name").asText();
            String path = vector.get("path").asText();
            boolean valid = vector.get("valid").asBoolean();
            RuleDefinitionRequest request = request("PROJ-1", "title",
                    List.of("JAVA"), List.of(path));
            if (valid) {
                RuleValidationService.NormalizedRule rule =
                        service.validate(request);
                assertEquals(
                        Normalizer.normalize(path, Normalizer.Form.NFC),
                        rule.pathGlobs().get(0),
                        "normalized path mismatch for " + name);
            } else {
                RuleApiException error = assertThrows(
                        RuleApiException.class,
                        () -> service.validate(request),
                        "expected reject for " + name);
                assertEquals(422, error.status(), name);
                assertEquals("path_globs", error.field(), name);
            }
        }
    }

    @Test
    void shouldRejectMoreGlobsThanConfigured() {
        assertThrows(RuleApiException.class, () -> service.validate(
                request("PROJ-1", "title", List.of("JAVA"),
                        List.of("a/**", "b/**", "c/**", "d/**"))));
    }

    @Test
    void shouldRejectUnsafeUnicodeCategoryRuleText() {
        List<String> unsafeCharacters = new ArrayList<>();
        for (int codePoint : new int[] {
                0x0000, 0x0001, 0x0009, 0x000D, 0x007F, 0x0080, 0x0085,
                0x009F, 0x061C, 0x200E, 0x200F, 0x202E, 0x2066, 0x200B,
                0x200C, 0x200D, 0x2060, 0x00AD, 0xFEFF, 0x2028, 0x2029,
                0xE0001}) {
            unsafeCharacters.add(
                    new String(Character.toChars(codePoint)));
        }
        unsafeCharacters.add(String.valueOf((char) 0xD800));

        for (String unsafe : unsafeCharacters) {
            RuleApiException error = assertThrows(RuleApiException.class,
                    () -> service.validate(request("PROJ-1",
                            "before" + unsafe + "after", List.of("JAVA"),
                            List.of())));
            assertEquals(422, error.status());
            assertEquals("title", error.field());
        }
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
    void shouldRejectPatternCandidateBoundariesInPromptText() {
        RuleValidationService boundaryService = new RuleValidationService(
                new ReviewRulesProperties(true, "token", 50, 500, 2_000,
                        200, 8_000, 10, 100, 1,
                        new ReviewRulesProperties.PatternSettings(true)));
        List<String> tokens = List.of(
                "<pattern_candidates>", "</pattern_candidates>",
                "<PATTERN_CANDIDATES>", "</Pattern_Candidates>");
        for (String token : tokens) {
            for (String field : List.of("title", "description",
                    "instruction")) {
                RuleApiException error = assertThrows(
                        RuleApiException.class,
                        () -> boundaryService.validate(
                                promptRequestWithField(field, token)),
                        field + " should reject " + token);
                assertEquals(422, error.status());
                assertEquals("invalid_rule", error.code());
                assertEquals(field, error.field());
                assertEquals("prompt_boundary", error.reason());
            }
        }
    }

    @Test
    void shouldPreserveValidUnicodeAndMultilinePromptText() {
        String unicodeTitle = "\u7528\u6237 \uD83D\uDE80 caf\u00E9";
        RuleValidationService.NormalizedRule rule = service.validate(
                request("PROJ-1", unicodeTitle, List.of("JAVA"),
                        List.of()));
        assertEquals(unicodeTitle, rule.title());

        RuleValidationService.NormalizedRule multiline = service.validate(
                promptRequest("title", "First line\n\nSecond line",
                        "Flag it."));
        assertEquals("First line\n\nSecond line",
                multiline.description());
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

    private void assertPatternRejected(String pattern, String reason) {
        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.validate(patternRequest(pattern)));
        assertEquals(422, error.status());
        assertEquals("invalid_rule", error.code());
        assertEquals("pattern", error.field());
        assertEquals(reason, error.reason());
    }

    private static RuleDefinitionRequest promptRequestWithField(
            String field, String value) {
        String title = "title";
        String description = "description";
        String instruction = "Flag it.";
        if ("title".equals(field)) {
            title = value;
        } else if ("description".equals(field)) {
            description = value;
        } else {
            instruction = value;
        }
        return promptRequest(title, description, instruction);
    }

    private static RuleDefinitionRequest promptRequest(
            String title, String description, String instruction) {
        return new RuleDefinitionRequest("PROJ-1", "SECURITY", "HIGH",
                List.of("JAVA"), List.of(), "PROMPT", title, description,
                instruction, null, List.of("PROJECT-SEC-3"), null);
    }

    private static RuleDefinitionRequest patternRequest(String pattern) {
        return new RuleDefinitionRequest("PROJ-PAT-001", "BUG", "HIGH",
                List.of("JAVA"), List.of("**/*.java"), "PATTERN",
                "SQL concatenation",
                "External input concatenated into SQL.",
                "Flag SQL use.", pattern, List.of("CWE-89"), null);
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
