package cn.codesentinel.prcontext;

import cn.codesentinel.rule.RuleCanonicalizer;
import cn.codesentinel.rule.RulePayload;
import cn.codesentinel.rule.RulePayloadItem;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 13.0-B transport contract: PrContext already carries the frozen
 * PATTERN fields; the DTO must keep serializing them with the snake_case
 * names consumed by the Python gate.
 */
class PrContextResponseTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldSerializePatternRuleTransportFields() throws Exception {
        RulePayloadItem pattern = new RulePayloadItem("P-001", 2, "BUG",
                "HIGH", List.of("JAVA"), List.of("**/*.java"), "PATTERN",
                "SQL concatenation", "description", "instruction",
                "execute\\s*\\(", List.of("CWE-89"));
        RulePayloadItem prompt = new RulePayloadItem("A-001", 1, "SECURITY",
                "HIGH", List.of("JAVA"), List.of(), "PROMPT", "title",
                "description", "instruction", null, List.of());
        List<RulePayloadItem> items = List.of(prompt, pattern);
        RulePayload payload = new RulePayload(1, 42L, 5L, "owner/repo",
                RuleCanonicalizer.hash(items), "READY", null, 0, List.of(),
                items);
        PrContextResponse response = new PrContextResponse(5L, "owner",
                "repo", 7, "abc123", "title", "open", "main", "feature",
                List.of(), true, payload);

        JsonNode json = objectMapper.readTree(
                objectMapper.writeValueAsString(response));
        JsonNode transported = json.path("rules").path("items");
        JsonNode patternNode = transported.get(1);
        JsonNode promptNode = transported.get(0);

        assertEquals(1, json.path("rules").path("schema_version").asInt());
        assertEquals("PATTERN", patternNode.path("detection_type").asText());
        assertEquals("execute\\s*\\(", patternNode.path("pattern").asText());
        assertEquals("PROMPT", promptNode.path("detection_type").asText());
        assertTrue(promptNode.has("pattern"));
        assertTrue(promptNode.path("pattern").isNull());
        assertFalse(patternNode.path("pattern").isNull());
    }
}
