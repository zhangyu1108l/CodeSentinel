package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.rule.dto.RuleSnapshotResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RuleSnapshotServiceTest {

    private static final long TASK_ID = 5L;
    private static final long SNAPSHOT_ID = 42L;
    private static final String OWNER = "owner";
    private static final String REPO = "repo";

    private RuleSnapshotRepository snapshotRepository;
    private RuleSnapshotItemRepository itemRepository;
    private RuleSnapshotService service;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        snapshotRepository = mock(RuleSnapshotRepository.class);
        itemRepository = mock(RuleSnapshotItemRepository.class);
        service = new RuleSnapshotService(snapshotRepository, itemRepository,
                mock(RuleResolutionService.class),
                new ReviewRulesProperties(true, "token", 50, 500, 2_000, 200,
                        8_000, 10, 100, 1,
                        new ReviewRulesProperties.PatternSettings(true)),
                objectMapper);
    }

    @Test
    void shouldReportMissingSnapshotAsUnavailable() {
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.empty());

        RulePayload payload = service.loadForPrContext(TASK_ID, OWNER, REPO);

        assertEquals("UNAVAILABLE", payload.status());
        assertEquals("snapshot_missing", payload.reason());
        assertEquals(TASK_ID, payload.taskId());
        assertEquals("owner/repo", payload.repository());
        assertEquals(0, payload.snapshotId());
    }

    @Test
    void shouldReturnValidFrozenPayload() {
        RulePayload payload = payload(item("A-001", 1), List.of());
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        RulePayload loaded = service.loadForPrContext(TASK_ID, OWNER, REPO);

        assertEquals("READY", loaded.status());
        assertNull(loaded.reason());
        assertEquals(1, loaded.items().size());
        assertEquals(payload.hash(), loaded.hash());
    }

    @Test
    void shouldRejectUnreadablePayload() {
        RuleSnapshot snapshot = snapshot(payload(item("A-001", 1), List.of()));
        ReflectionTestUtils.setField(snapshot, "payloadJson", "{not json");
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot));

        RulePayload loaded = service.loadForPrContext(TASK_ID, OWNER, REPO);

        assertEquals("invalid_snapshot", loaded.reason());
        assertEquals("UNAVAILABLE", loaded.status());
    }

    @Test
    void shouldRejectHashMismatch() {
        RulePayload payload = new RulePayload(1, SNAPSHOT_ID, TASK_ID,
                "owner/repo", "0000", "READY", null, 0, List.of(),
                List.of(item("A-001", 1)));
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        RulePayload loaded = service.loadForPrContext(TASK_ID, OWNER, REPO);

        assertEquals("snapshot_hash_mismatch", loaded.reason());
    }

    @Test
    void shouldRejectTaskOrRepositoryMismatch() {
        RulePayload wrongTask = new RulePayload(1, SNAPSHOT_ID, 99L,
                "owner/repo", "", "READY", null, 0, List.of(), List.of());
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(wrongTask)));
        assertEquals("task_mismatch",
                service.loadForPrContext(TASK_ID, OWNER, REPO).reason());

        RulePayload wrongRepository = new RulePayload(1, SNAPSHOT_ID, TASK_ID,
                "other/repo", "", "READY", null, 0, List.of(), List.of());
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(wrongRepository)));
        assertEquals("repository_mismatch",
                service.loadForPrContext(TASK_ID, OWNER, REPO).reason());
    }

    @Test
    void shouldRejectUnsupportedSchemaAndRuleType() {
        RulePayload wrongSchema = new RulePayload(2, SNAPSHOT_ID, TASK_ID,
                "owner/repo", RuleCanonicalizer.hash(List.of()), "READY",
                null, 0, List.of(), List.of());
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(wrongSchema)));
        assertEquals("schema_unsupported",
                service.loadForPrContext(TASK_ID, OWNER, REPO).reason());

        RulePayloadItem regexItem = new RulePayloadItem("A-001", 1,
                "SECURITY", "HIGH", List.of("JAVA"), List.of(), "PROMPT",
                "title", "description", "instruction", ".*", List.of());
        RulePayload regexPayload = new RulePayload(1, SNAPSHOT_ID, TASK_ID,
                "owner/repo", RuleCanonicalizer.hash(List.of(regexItem)),
                "READY", null, 0, List.of(), List.of(regexItem));
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(regexPayload)));
        assertEquals("rule_type_unsupported",
                service.loadForPrContext(TASK_ID, OWNER, REPO).reason());
    }

    @Test
    void shouldAcceptPatternSnapshot() {
        RulePayload payload = payload(patternItem("P-001", 1,
                "execute\\s*\\(.*\\+.*\\)"), List.of());
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        RulePayload loaded = service.loadForPrContext(TASK_ID, OWNER, REPO);

        assertEquals("READY", loaded.status());
        assertNull(loaded.reason());
        assertEquals("PATTERN", loaded.items().get(0).detectionType());
        assertEquals("execute\\s*\\(.*\\+.*\\)",
                loaded.items().get(0).pattern());
    }

    @Test
    void shouldAcceptMixedPromptAndPatternSnapshot() {
        RulePayloadItem prompt = item("A-001", 1);
        RulePayloadItem pattern = patternItem("P-001", 1, "[a-z_]+");
        List<RulePayloadItem> items = List.of(prompt, pattern);
        RulePayload payload = new RulePayload(1, SNAPSHOT_ID, TASK_ID,
                "owner/repo", RuleCanonicalizer.hash(items), "READY", null, 0,
                List.of(), items);
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        RulePayload loaded = service.loadForPrContext(TASK_ID, OWNER, REPO);

        assertEquals("READY", loaded.status());
        assertEquals(2, loaded.items().size());
    }

    @Test
    void shouldRejectPatternSnapshotWithoutValidPattern() {
        for (String pattern : new String[]{null, "", "a*", "foo(?=bar)",
                "x".repeat(201)}) {
            RulePayload payload = payload(patternItem("P-001", 1, pattern),
                    List.of());
            when(snapshotRepository.findByTaskId(TASK_ID))
                    .thenReturn(Optional.of(snapshot(payload)));

            RulePayload loaded = service.loadForPrContext(TASK_ID, OWNER,
                    REPO);

            assertEquals("UNAVAILABLE", loaded.status());
            assertEquals("invalid_snapshot", loaded.reason());
        }
    }

    @Test
    void shouldRejectUnknownDetectionType() {
        RulePayloadItem unknown = new RulePayloadItem("U-001", 1, "SECURITY",
                "HIGH", List.of("JAVA"), List.of(), "SEMGREP", "title",
                "description", "instruction", null, List.of());
        RulePayload payload = payload(unknown, List.of());
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        RulePayload loaded = service.loadForPrContext(TASK_ID, OWNER, REPO);

        assertEquals("UNAVAILABLE", loaded.status());
        assertEquals("rule_type_unsupported", loaded.reason());
    }

    @Test
    void shouldAcceptShadowedExclusionForIncludedWinner() {
        RulePayloadItem item = item("A-001", 1);
        RulePayload payload = payload(item,
                List.of(new RulePayloadExclusion("A-001", 1, 10L,
                        "SHADOWED")));
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        RulePayload loaded = service.loadForPrContext(TASK_ID, OWNER, REPO);

        assertEquals("READY", loaded.status());
        assertNull(loaded.reason());
        assertEquals(1, loaded.items().size());
        assertEquals(1, loaded.excluded().size());
    }

    @Test
    void shouldRejectDuplicateShadowedTripleInSnapshot() {
        RulePayloadExclusion shadowed = new RulePayloadExclusion(
                "G-001", 2, 10L, "SHADOWED");
        RulePayload payload = new RulePayload(1, SNAPSHOT_ID, TASK_ID,
                "owner/repo", RuleCanonicalizer.hash(List.of()), "READY",
                null, 2, List.of(shadowed, shadowed), List.of());
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        assertEquals("invalid_snapshot",
                service.loadForPrContext(TASK_ID, OWNER, REPO).reason());
    }

    @Test
    void shouldAcceptDifferentShadowedVersionsInSnapshot() {
        RulePayloadExclusion first = new RulePayloadExclusion(
                "G-001", 1, 10L, "SHADOWED");
        RulePayloadExclusion second = new RulePayloadExclusion(
                "G-001", 2, 10L, "SHADOWED");
        RulePayloadExclusion invalid = new RulePayloadExclusion(
                "G-001", 3, 20L, "INVALID_RULE");
        RulePayload payload = new RulePayload(1, SNAPSHOT_ID, TASK_ID,
                "owner/repo", RuleCanonicalizer.hash(List.of()), "DEGRADED",
                null, 3, List.of(first, second, invalid), List.of());
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        RulePayload loaded = service.loadForPrContext(TASK_ID, OWNER, REPO);

        assertEquals("DEGRADED", loaded.status());
        assertNull(loaded.reason());
        assertEquals(3, loaded.excluded().size());
    }

    @Test
    void shouldRejectResultSnapshotWithBindingMismatch() {
        RulePayloadItem item = item("A-001", 1);
        RulePayload payload = payload(item,
                List.of(new RulePayloadExclusion("A-001", 1, 10L,
                        "SHADOWED")));
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        RuleSnapshotResponse wrongRepository =
                service.getValidatedSnapshotResponse(TASK_ID, "other", "repo");
        assertEquals("UNAVAILABLE", wrongRepository.status());
        assertEquals(List.of(), wrongRepository.excluded());
        assertEquals(List.of(), wrongRepository.items());

        RulePayload wrongTask = new RulePayload(1, SNAPSHOT_ID, 99L,
                "owner/repo", payload.hash(), "READY", null, 0, List.of(),
                List.of(item));
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(wrongTask)));
        RuleSnapshotResponse mismatched =
                service.getValidatedSnapshotResponse(TASK_ID, OWNER, REPO);
        assertEquals("UNAVAILABLE", mismatched.status());
        assertEquals(List.of(), mismatched.excluded());
    }

    @Test
    void shouldClearUntrustedViewOnValidatedResultResponse() {
        RulePayloadItem item = item("A-001", 1);
        RulePayload payload = payload(item,
                List.of(new RulePayloadExclusion("A-001", 1, 10L,
                        "SHADOWED")));
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        RuleSnapshotResponse valid = service.getValidatedSnapshotResponse(
                TASK_ID, OWNER, REPO);
        assertEquals("READY", valid.status());
        assertEquals(1, valid.excluded().size());

        when(snapshotRepository.findByTaskId(TASK_ID)).thenReturn(
                Optional.of(snapshot(new RulePayload(1, SNAPSHOT_ID, TASK_ID,
                        "owner/repo", "0000", "READY", null, 1,
                        List.of(new RulePayloadExclusion("A-001", 1, 10L,
                                "SHADOWED")), List.of(item)))));
        RuleSnapshotResponse invalid = service.getValidatedSnapshotResponse(
                TASK_ID, OWNER, REPO);
        assertEquals("UNAVAILABLE", invalid.status());
        assertEquals(List.of(), invalid.excluded());
        assertEquals(List.of(), invalid.items());
    }

    @Test
    void shouldRejectIncludedRuleThatIsAlsoBudgetExcluded() {
        RulePayloadItem item = item("A-001", 1);
        RulePayload payload = payload(item,
                List.of(new RulePayloadExclusion("A-001", 1, 10L,
                        "TOTAL_TEXT_EXCEEDED")));
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        assertEquals("invalid_snapshot",
                service.loadForPrContext(TASK_ID, OWNER, REPO).reason());
    }

    @Test
    void shouldRejectShadowedExclusionWithoutWinnerOrOtherExclusion() {
        RulePayloadExclusion shadowed = new RulePayloadExclusion("A-001", 1,
                10L, "SHADOWED");
        RulePayload payload = new RulePayload(1, SNAPSHOT_ID, TASK_ID,
                "owner/repo", RuleCanonicalizer.hash(List.of()), "READY",
                null, 1, List.of(shadowed), List.of());
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        assertEquals("invalid_snapshot",
                service.loadForPrContext(TASK_ID, OWNER, REPO).reason());
    }

    @Test
    void shouldAcceptShadowedExclusionWhenWinnerWasAlsoExcluded() {
        RulePayloadExclusion shadowed = new RulePayloadExclusion("A-001", 1,
                10L, "SHADOWED");
        RulePayloadExclusion invalid = new RulePayloadExclusion("A-001", 1,
                20L, "INVALID_RULE");
        RulePayload payload = new RulePayload(1, SNAPSHOT_ID, TASK_ID,
                "owner/repo", RuleCanonicalizer.hash(List.of()), "DEGRADED",
                null, 2, List.of(shadowed, invalid), List.of());
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        RulePayload loaded = service.loadForPrContext(TASK_ID, OWNER, REPO);

        assertEquals("DEGRADED", loaded.status());
        assertNull(loaded.reason());
        assertEquals(2, loaded.excluded().size());
    }

    @Test
    void shouldReturnNullSnapshotResponseWhenAbsent() {
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.empty());

        assertNull(service.getSnapshotResponse(TASK_ID));
    }

    @Test
    void shouldExposeSnapshotResponse() {
        RulePayload payload = payload(item("A-001", 1), List.of());
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot(payload)));

        RuleSnapshotResponse response = service.getSnapshotResponse(TASK_ID);

        assertNotNull(response);
        assertEquals(SNAPSHOT_ID, response.snapshotId());
        assertEquals(1, response.items().size());
        assertEquals(payload.hash(), response.hash());
    }

    @Test
    void shouldDelegateFindItemToSnapshotProjection() {
        RuleSnapshot snapshot = snapshot(payload(item("A-001", 1),
                List.of()));
        when(snapshotRepository.findByTaskId(TASK_ID))
                .thenReturn(Optional.of(snapshot));
        RuleSnapshotItem item = new RuleSnapshotItem(SNAPSHOT_ID, 0, "A-001",
                1, RuleCategory.SECURITY, RuleSeverity.HIGH, "JAVA", "[]",
                RuleDetectionType.PROMPT, "title", "description", null, null,
                "[]", 10L, 1L);
        when(itemRepository.findBySnapshotIdAndRuleKey(SNAPSHOT_ID, "A-001"))
                .thenReturn(Optional.of(item));

        assertSame(item, service.findItem(TASK_ID, "A-001"));
        assertNull(service.findItem(TASK_ID, "B-002"));
    }

    private RuleSnapshot snapshot(RulePayload payload) {
        try {
            RuleSnapshot snapshot = new RuleSnapshot(TASK_ID, 7L, 1, 1,
                    payload.hash(), payload.items().size(),
                    payload.excluded().size(),
                    RuleSnapshotStatus.valueOf(payload.status()), "[]",
                    objectMapper.writeValueAsString(payload));
            ReflectionTestUtils.setField(snapshot, "id", SNAPSHOT_ID);
            return snapshot;
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private static RulePayload payload(RulePayloadItem item,
                                       List<RulePayloadExclusion> excluded) {
        List<RulePayloadItem> items = List.of(item);
        return new RulePayload(1, SNAPSHOT_ID, TASK_ID, "owner/repo",
                RuleCanonicalizer.hash(items), "READY", null,
                excluded.size(), excluded, items);
    }

    private static RulePayloadItem item(String ruleKey, int version) {
        return new RulePayloadItem(ruleKey, version, "SECURITY", "HIGH",
                List.of("JAVA"), List.of(), "PROMPT", "title", "description",
                "instruction", null, List.of());
    }

    private static RulePayloadItem patternItem(String ruleKey, int version,
                                               String pattern) {
        return new RulePayloadItem(ruleKey, version, "SECURITY", "HIGH",
                List.of("JAVA"), List.of(), "PATTERN", "title", "description",
                "instruction", pattern, List.of());
    }
}
