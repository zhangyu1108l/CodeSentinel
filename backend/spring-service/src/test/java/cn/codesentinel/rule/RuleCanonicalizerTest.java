package cn.codesentinel.rule;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Cross-language canonical hash contract (REV 3 §8.4). The vectors are
 * shared with the Python implementation through
 * {@code test-vectors/custom-rules/hash-vectors.json}.
 */
class RuleCanonicalizerTest {

    private static final Path VECTORS =
            Path.of("..", "..", "test-vectors", "custom-rules",
                    "hash-vectors.json");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldReproduceEverySharedHashVector() throws Exception {
        assertTrue(Files.exists(VECTORS),
                "shared hash vector file is missing: " + VECTORS);
        JsonNode root = objectMapper.readTree(VECTORS.toFile());
        assertEquals("v1", root.path("format_version").asText());
        JsonNode vectors = root.path("vectors");
        assertTrue(vectors.isArray() && !vectors.isEmpty());

        for (JsonNode vector : vectors) {
            List<RulePayloadItem> items = new ArrayList<>();
            for (JsonNode item : vector.path("items")) {
                items.add(toItem(item));
            }
            assertEquals(vector.path("canonical").asText(),
                    RuleCanonicalizer.canonical(items),
                    "canonical mismatch: " + vector.path("name").asText());
            assertArrayEquals(
                    vector.path("canonical").asText()
                            .getBytes(StandardCharsets.UTF_8),
                    RuleCanonicalizer.canonical(items)
                            .getBytes(StandardCharsets.UTF_8),
                    "canonical byte mismatch: "
                            + vector.path("name").asText());
            assertEquals(vector.path("hash").asText(),
                    RuleCanonicalizer.hash(items),
                    "hash mismatch: " + vector.path("name").asText());
        }
    }

    @Test
    void shouldSortByRuleKeyBeforeHashing() {
        RulePayloadItem first = item("A-RULE", "first");
        RulePayloadItem second = item("B-RULE", "second");

        assertEquals(RuleCanonicalizer.hash(List.of(first, second)),
                RuleCanonicalizer.hash(List.of(second, first)));
    }

    @Test
    void shouldEscapeBackslashNewlineAndTabOnly() {
        assertEquals("a\\\\b\\nc\\td",
                RuleCanonicalizer.escape("a\\b\nc\td"));
    }

    @Test
    void shouldCountBudgetLengthWithNfcAndEightSeparators() {
        RulePayloadItem item = new RulePayloadItem("RULE-1", 1, "BUG",
                "LOW", List.of(), List.of(), "PROMPT", "title",
                "description", null, null, List.of());

        // rule_key 6 + title 5 + description 11 + instruction 0 + 8
        assertEquals(30, RuleCanonicalizer.budgetLength(item));
    }

    @Test
    void shouldNormalizeToNfc() {
        String decomposed = "Cafe\u0301";
        assertEquals("Caf\u00e9", RuleCanonicalizer.normalize(decomposed));
    }

    private static RulePayloadItem item(String ruleKey, String title) {
        return new RulePayloadItem(ruleKey, 1, "BUG", "LOW",
                List.of("JAVA"), List.of(), "PROMPT", title, "description",
                null, null, List.of());
    }

    private static RulePayloadItem toItem(JsonNode node) {
        return new RulePayloadItem(
                node.path("rule_key").asText(),
                node.path("rule_version").asInt(),
                node.path("category").asText(),
                node.path("severity").asText(),
                strings(node.path("languages")),
                strings(node.path("path_globs")),
                node.path("detection_type").asText(),
                node.path("title").asText(),
                node.path("description").asText(),
                node.path("instruction").isNull()
                        ? null : node.path("instruction").asText(),
                node.path("pattern").isNull()
                        ? null : node.path("pattern").asText(),
                strings(node.path("references")));
    }

    private static List<String> strings(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(value -> values.add(value.asText()));
        return List.copyOf(values);
    }
}
