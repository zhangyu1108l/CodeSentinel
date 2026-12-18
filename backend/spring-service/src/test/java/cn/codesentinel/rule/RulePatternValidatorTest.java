package cn.codesentinel.rule;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shared portable PATTERN dialect contract (Phase 13.0-B / design §5.6).
 * The same vectors are consumed by the Python gate in Phase 13.0-C, so a
 * {@code valid}/{@code reason} mismatch is a cross-language regression.
 */
class RulePatternValidatorTest {

    private static final Path VECTORS =
            Path.of("..", "..", "test-vectors",
                    "pattern-dialect-vectors.json");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldReproduceEverySharedDialectVector() throws Exception {
        JsonNode root = objectMapper.readTree(Files.readString(VECTORS,
                StandardCharsets.UTF_8));
        JsonNode cases = root.get("cases");
        assertNotNull(cases);
        assertEquals(88, cases.size(),
                "dialect vectors must cover the required categories");

        for (JsonNode vector : cases) {
            String name = vector.get("name").asText();
            JsonNode patternNode = vector.get("pattern");
            String pattern = patternNode.isNull() ? null
                    : patternNode.asText();
            boolean expectedValid = vector.get("valid").asBoolean();
            JsonNode reasonNode = vector.get("reason");
            String expectedReason = reasonNode == null || reasonNode.isNull()
                    ? null : reasonNode.asText();

            RulePatternValidator.Validation result =
                    RulePatternValidator.validate(pattern);
            assertEquals(expectedValid, result.valid(),
                    "valid mismatch for " + name);
            assertEquals(expectedReason, result.reason(),
                    "reason mismatch for " + name);
            if (expectedValid) {
                assertNotNull(result.pattern(), name);
            } else {
                assertNull(result.pattern(), name);
            }
        }
    }

    @Test
    void shouldTrimOuterWhitespaceAndNormalizeUnicode() {
        RulePatternValidator.Validation result =
                RulePatternValidator.validate("  foo\\s+bar  ");

        assertTrue(result.valid());
        assertEquals("foo\\s+bar", result.pattern());
    }

    @Test
    void shouldRejectEmptyAndNullPatterns() {
        assertEquals(RulePatternValidator.REASON_EMPTY,
                RulePatternValidator.validate(null).reason());
        assertEquals(RulePatternValidator.REASON_EMPTY,
                RulePatternValidator.validate("   ").reason());
    }

    @Test
    void shouldNotTreatJavaCompileSuccessAsDialectAdmission() {
        // (?i) compiles in Java but is not part of the portable subset.
        assertFalse(RulePatternValidator.validate("(?i)foo").valid());
        assertEquals(RulePatternValidator.REASON_INLINE_FLAGS,
                RulePatternValidator.validate("(?i)foo").reason());
    }
}
