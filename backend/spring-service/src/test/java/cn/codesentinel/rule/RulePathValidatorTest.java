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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shared Java/Python repository-relative path contract (Phase 13.0-J).
 * The same vectors are consumed by Python's {@code is_repo_relative_path}
 * tests, so a valid/invalid mismatch is a cross-language regression.
 */
class RulePathValidatorTest {

    private static final Path VECTORS =
            Path.of("..", "..", "test-vectors", "repo-path-vectors.json");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldReproduceEverySharedRepoPathVector() throws Exception {
        JsonNode root = objectMapper.readTree(Files.readString(VECTORS,
                StandardCharsets.UTF_8));
        assertEquals(1, root.get("version").asInt());
        JsonNode cases = root.get("cases");
        assertNotNull(cases);
        assertTrue(cases.size() >= 50,
                "path vectors must cover valid and invalid categories");

        for (JsonNode vector : cases) {
            String name = vector.get("name").asText();
            String path = vector.get("path").asText();
            boolean expectedValid = vector.get("valid").asBoolean();
            assertEquals(expectedValid,
                    RulePathValidator.isRepositoryRelativePath(path),
                    "valid mismatch for " + name);
        }
    }

    @Test
    void shouldRejectNullPath() {
        assertFalse(RulePathValidator.isRepositoryRelativePath(null));
    }
}
