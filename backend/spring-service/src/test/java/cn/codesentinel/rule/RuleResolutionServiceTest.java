package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.gitrepo.TrackedRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RuleResolutionServiceTest {

    private static final long REPOSITORY_ID = 77L;
    private static final long SET_PRIMARY = 10L;
    private static final long SET_SECONDARY = 20L;

    private RuleRepositoryBindingRepository bindingRepository;
    private RuleSetRepository ruleSetRepository;
    private RuleSetItemRepository itemRepository;
    private RuleDefinitionRepository definitionRepository;
    private RuleResolutionService service;

    @BeforeEach
    void setUp() {
        bindingRepository = mock(RuleRepositoryBindingRepository.class);
        ruleSetRepository = mock(RuleSetRepository.class);
        itemRepository = mock(RuleSetItemRepository.class);
        definitionRepository = mock(RuleDefinitionRepository.class);
        service = new RuleResolutionService(bindingRepository,
                ruleSetRepository, itemRepository, definitionRepository,
                properties(50, 8_000, 10), new ObjectMapper());
    }

    @Test
    void shouldResolveEmptyRepositoryAsReady() {
        when(bindingRepository
                .findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
                        REPOSITORY_ID)).thenReturn(List.of());

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertTrue(resolution.items().isEmpty());
        assertTrue(resolution.exclusions().isEmpty());
        assertEquals("READY", resolution.status());
        assertEquals(RuleCanonicalizer.hash(List.of()), resolution.hash());
    }

    @Test
    void shouldPreferFirstOccurrenceByPriorityAndMarkShadowed() {
        RuleDefinition definition = definition(1L, "PROJ-AUTH-001", 1,
                RuleSeverity.HIGH);
        RuleSet primary = ruleSet(SET_PRIMARY, 1);
        RuleSet secondary = ruleSet(SET_SECONDARY, 20);
        when(bindingRepository
                .findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
                        REPOSITORY_ID)).thenReturn(List.of(
                binding(SET_PRIMARY, 10), binding(SET_SECONDARY, 20)));
        when(ruleSetRepository.findById(SET_PRIMARY))
                .thenReturn(Optional.of(primary));
        when(ruleSetRepository.findById(SET_SECONDARY))
                .thenReturn(Optional.of(secondary));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(
                SET_PRIMARY)).thenReturn(List.of(
                new RuleSetItem(SET_PRIMARY, 1L, "PROJ-AUTH-001", 0,
                        RuleSeverity.CRITICAL, true)));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(
                SET_SECONDARY)).thenReturn(List.of(
                new RuleSetItem(SET_SECONDARY, 1L, "PROJ-AUTH-001", 0,
                        null, true)));
        when(definitionRepository.findById(1L))
                .thenReturn(Optional.of(definition));

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertEquals(1, resolution.ruleCount());
        assertEquals(RuleSeverity.CRITICAL,
                resolution.items().get(0).severity());
        assertEquals(SET_PRIMARY,
                resolution.items().get(0).sourceRuleSetId());
        assertEquals(1, resolution.excludedCount());
        assertEquals("SHADOWED",
                resolution.exclusions().get(0).reason());
        assertEquals(SET_PRIMARY,
                resolution.exclusions().get(0).sourceRuleSetId());
        assertEquals("READY", resolution.status());
    }

    @Test
    void shouldResolveDeprecatedDefinitionButIgnoreDisabledItemsAndArchivedSets() {
        RuleSet inactiveSet = ruleSet(SET_PRIMARY, 1);
        inactiveSet.incrementRevision();
        ReflectionTestUtils.setField(inactiveSet, "status",
                RuleSetStatus.ARCHIVED);
        RuleDefinition deprecated = definition(1L, "PROJ-DEPRECATED-001", 1,
                RuleSeverity.HIGH);
        deprecated.setStatus(RuleStatus.DEPRECATED);
        when(bindingRepository
                .findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
                        REPOSITORY_ID)).thenReturn(List.of(
                binding(SET_PRIMARY, 10), binding(SET_SECONDARY, 20)));
        when(ruleSetRepository.findById(SET_PRIMARY))
                .thenReturn(Optional.of(inactiveSet));
        when(ruleSetRepository.findById(SET_SECONDARY))
                .thenReturn(Optional.of(ruleSet(SET_SECONDARY, 1)));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(
                SET_SECONDARY)).thenReturn(List.of(
                new RuleSetItem(SET_SECONDARY, 2L, "PROJ-DISABLED-001", 0,
                        null, false),
                new RuleSetItem(SET_SECONDARY, 1L,
                        deprecated.getRuleKey(), 1, null, true)));
        when(definitionRepository.findById(1L))
                .thenReturn(Optional.of(deprecated));

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertEquals(1, resolution.ruleCount());
        assertEquals("PROJ-DEPRECATED-001",
                resolution.items().get(0).ruleKey());
        assertEquals("READY", resolution.status());
        assertTrue(resolution.exclusions().isEmpty());
    }

    @Test
    void shouldResolveActiveAndDeprecatedDefinitionsWithStoredVersions() {
        RuleDefinition active = definition(1L, "PROJ-ACTIVE-001", 2,
                RuleSeverity.HIGH);
        RuleDefinition deprecated = definition(2L, "PROJ-DEPRECATED-001", 3,
                RuleSeverity.LOW);
        deprecated.setStatus(RuleStatus.DEPRECATED);
        when(bindingRepository
                .findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
                        REPOSITORY_ID)).thenReturn(List.of(
                binding(SET_PRIMARY, 10)));
        when(ruleSetRepository.findById(SET_PRIMARY))
                .thenReturn(Optional.of(ruleSet(SET_PRIMARY, 1)));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(
                SET_PRIMARY)).thenReturn(List.of(
                new RuleSetItem(SET_PRIMARY, active.getId(),
                        active.getRuleKey(), 0, null, true),
                new RuleSetItem(SET_PRIMARY, deprecated.getId(),
                        deprecated.getRuleKey(), 1, RuleSeverity.CRITICAL,
                        true)));
        when(definitionRepository.findById(active.getId()))
                .thenReturn(Optional.of(active));
        when(definitionRepository.findById(deprecated.getId()))
                .thenReturn(Optional.of(deprecated));

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertEquals(2, resolution.ruleCount());
        assertTrue(resolution.exclusions().isEmpty());
        assertEquals("READY", resolution.status());
        RuleResolutionService.ResolvedRule activeRule = resolution.items()
                .stream().filter(item -> item.ruleKey().equals(
                        "PROJ-ACTIVE-001")).findFirst().orElseThrow();
        assertEquals(2, activeRule.ruleVersion());
        assertEquals("title-PROJ-ACTIVE-001", activeRule.title());
        assertEquals(RuleSeverity.HIGH, activeRule.severity());
        RuleResolutionService.ResolvedRule deprecatedRule = resolution.items()
                .stream().filter(item -> item.ruleKey().equals(
                        "PROJ-DEPRECATED-001")).findFirst().orElseThrow();
        assertEquals(3, deprecatedRule.ruleVersion());
        assertEquals("description-PROJ-DEPRECATED-001",
                deprecatedRule.description());
        assertEquals(RuleSeverity.CRITICAL, deprecatedRule.severity());
        assertEquals(RuleStatus.DEPRECATED, deprecated.getStatus());
    }

    @Test
    void shouldExcludeRulesBeyondTheConfiguredCountAndDegrade() {
        service = new RuleResolutionService(bindingRepository,
                ruleSetRepository, itemRepository, definitionRepository,
                properties(1, 8_000, 10), new ObjectMapper());
        stubTwoActiveRules();

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertEquals(1, resolution.ruleCount());
        assertEquals(1, resolution.excludedCount());
        assertEquals("RULE_COUNT_EXCEEDED",
                resolution.exclusions().get(0).reason());
        assertEquals("DEGRADED", resolution.status());
    }

    @Test
    void shouldExcludeRulesBeyondTheTotalTextBudgetAndDegrade() {
        service = new RuleResolutionService(bindingRepository,
                ruleSetRepository, itemRepository, definitionRepository,
                properties(50, 100, 10), new ObjectMapper());
        stubTwoActiveRules();

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertEquals(1, resolution.ruleCount());
        assertEquals("PROJ-A-001", resolution.items().get(0).ruleKey());
        assertEquals("title-PROJ-A-001",
                resolution.items().get(0).title());
        assertEquals("description-PROJ-A-001",
                resolution.items().get(0).description());
        assertEquals("instruction",
                resolution.items().get(0).instruction());
        assertEquals("PROJ-B-002",
                resolution.exclusions().get(0).ruleKey());
        assertEquals("TOTAL_TEXT_EXCEEDED",
                resolution.exclusions().get(0).reason());
        assertEquals("DEGRADED", resolution.status());
    }

    @Test
    void shouldApplyCountBudgetInWinnerOrderNotPayloadOrder() {
        service = new RuleResolutionService(bindingRepository,
                ruleSetRepository, itemRepository, definitionRepository,
                properties(1, 8_000, 10), new ObjectMapper());
        when(bindingRepository
                .findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
                        REPOSITORY_ID)).thenReturn(List.of(
                binding(SET_PRIMARY, 10), binding(SET_SECONDARY, 20)));
        when(ruleSetRepository.findById(SET_PRIMARY))
                .thenReturn(Optional.of(ruleSet(SET_PRIMARY, 1)));
        when(ruleSetRepository.findById(SET_SECONDARY))
                .thenReturn(Optional.of(ruleSet(SET_SECONDARY, 1)));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(
                SET_PRIMARY)).thenReturn(List.of(
                new RuleSetItem(SET_PRIMARY, 1L, "PROJ-Z-001", 0, null, true)));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(
                SET_SECONDARY)).thenReturn(List.of(
                new RuleSetItem(SET_SECONDARY, 2L, "PROJ-A-001", 0, null,
                        true)));
        when(definitionRepository.findById(1L)).thenReturn(Optional.of(
                definition(1L, "PROJ-Z-001", 1, RuleSeverity.HIGH)));
        when(definitionRepository.findById(2L)).thenReturn(Optional.of(
                definition(2L, "PROJ-A-001", 1, RuleSeverity.LOW)));

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertEquals(1, resolution.ruleCount());
        assertEquals("PROJ-Z-001", resolution.items().get(0).ruleKey());
        assertEquals("PROJ-A-001",
                resolution.exclusions().get(0).ruleKey());
        assertEquals("RULE_COUNT_EXCEEDED",
                resolution.exclusions().get(0).reason());
        assertEquals("DEGRADED", resolution.status());
    }

    @Test
    void shouldExcludeRuleWithTooManyPathGlobs() {
        service = new RuleResolutionService(bindingRepository,
                ruleSetRepository, itemRepository, definitionRepository,
                properties(50, 8_000, 1), new ObjectMapper());
        RuleDefinition definition = new RuleDefinition("PROJ-AUTH-001", 1,
                RuleCategory.SECURITY, RuleSeverity.HIGH, "JAVA",
                "[\"a/**\",\"b/**\"]", RuleDetectionType.PROMPT, "title",
                "description", "instruction", null, "[]",
                RuleStatus.ACTIVE);
        ReflectionTestUtils.setField(definition, "id", 1L);
        when(bindingRepository
                .findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
                        REPOSITORY_ID)).thenReturn(List.of(
                binding(SET_PRIMARY, 10)));
        when(ruleSetRepository.findById(SET_PRIMARY))
                .thenReturn(Optional.of(ruleSet(SET_PRIMARY, 1)));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(
                SET_PRIMARY)).thenReturn(List.of(
                new RuleSetItem(SET_PRIMARY, 1L, "PROJ-AUTH-001", 0,
                        null, true)));
        when(definitionRepository.findById(1L))
                .thenReturn(Optional.of(definition));

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertTrue(resolution.items().isEmpty());
        assertEquals("LIMIT_EXCEEDED",
                resolution.exclusions().get(0).reason());
        assertEquals("DEGRADED", resolution.status());
    }

    @Test
    void shouldExcludeStructurallyInvalidStoredRule() {
        RuleDefinition definition = new RuleDefinition("bad key", 1,
                RuleCategory.SECURITY, RuleSeverity.HIGH, "JAVA", "[]",
                RuleDetectionType.PROMPT, "title", "description", null, null,
                "[]", RuleStatus.ACTIVE);
        ReflectionTestUtils.setField(definition, "id", 1L);
        when(bindingRepository
                .findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
                        REPOSITORY_ID)).thenReturn(List.of(
                binding(SET_PRIMARY, 10)));
        when(ruleSetRepository.findById(SET_PRIMARY))
                .thenReturn(Optional.of(ruleSet(SET_PRIMARY, 1)));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(
                SET_PRIMARY)).thenReturn(List.of(
                new RuleSetItem(SET_PRIMARY, 1L, "bad key", 0, null, true)));
        when(definitionRepository.findById(1L))
                .thenReturn(Optional.of(definition));

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertTrue(resolution.items().isEmpty());
        assertEquals("INVALID_RULE",
                resolution.exclusions().get(0).reason());
        assertTrue(resolution.degraded());
        assertEquals("DEGRADED", resolution.status());
    }

    @Test
    void shouldTreatPromptRuleWithoutInstructionAsInvalidAndDegrade() {
        RuleDefinition definition = new RuleDefinition("PROJ-AUTH-001", 1,
                RuleCategory.SECURITY, RuleSeverity.HIGH, "JAVA", "[]",
                RuleDetectionType.PROMPT, "title", "description", null, null,
                "[]", RuleStatus.ACTIVE);
        ReflectionTestUtils.setField(definition, "id", 1L);
        stubSingleDefinition(definition);

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertTrue(resolution.items().isEmpty());
        assertEquals("INVALID_RULE",
                resolution.exclusions().get(0).reason());
        assertEquals("DEGRADED", resolution.status());
    }

    @Test
    void shouldResolvePatternRuleWhenPatternSwitchEnabled() {
        service = new RuleResolutionService(bindingRepository,
                ruleSetRepository, itemRepository, definitionRepository,
                properties(50, 8_000, 10, true), new ObjectMapper());
        RuleDefinition definition = patternDefinition(1L, "PROJ-PAT-001",
                "execute\\s*\\(.*\\+.*\\)");
        stubSingleDefinition(definition);

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertEquals(1, resolution.ruleCount());
        assertEquals(RuleDetectionType.PATTERN,
                resolution.items().get(0).detectionType());
        assertEquals("execute\\s*\\(.*\\+.*\\)",
                resolution.items().get(0).pattern());
        assertEquals("READY", resolution.status());
    }

    @Test
    void shouldExcludePatternRuleWhenPatternSwitchDisabled() {
        stubSingleDefinition(patternDefinition(1L, "PROJ-PAT-001",
                "execute\\s*\\("));

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertTrue(resolution.items().isEmpty());
        assertEquals("INVALID_RULE",
                resolution.exclusions().get(0).reason());
        assertEquals("DEGRADED", resolution.status());
    }

    @Test
    void shouldExcludePatternRuleWithInvalidDialect() {
        service = new RuleResolutionService(bindingRepository,
                ruleSetRepository, itemRepository, definitionRepository,
                properties(50, 8_000, 10, true), new ObjectMapper());
        stubSingleDefinition(patternDefinition(1L, "PROJ-PAT-001", "a*"));

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertTrue(resolution.items().isEmpty());
        assertEquals("INVALID_RULE",
                resolution.exclusions().get(0).reason());
        assertEquals("DEGRADED", resolution.status());
    }

    @Test
    void shouldTreatUnreadableStoredPathGlobsAsInvalidAndDegrade() {
        RuleDefinition definition = new RuleDefinition("PROJ-AUTH-001", 1,
                RuleCategory.SECURITY, RuleSeverity.HIGH, "JAVA",
                "not-json", RuleDetectionType.PROMPT, "title", "description",
                "instruction", null, "[]", RuleStatus.ACTIVE);
        ReflectionTestUtils.setField(definition, "id", 1L);
        stubSingleDefinition(definition);

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertTrue(resolution.items().isEmpty());
        assertEquals("INVALID_RULE",
                resolution.exclusions().get(0).reason());
        assertEquals("DEGRADED", resolution.status());
    }

    private void stubSingleDefinition(RuleDefinition definition) {
        when(bindingRepository
                .findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
                        REPOSITORY_ID)).thenReturn(List.of(
                binding(SET_PRIMARY, 10)));
        when(ruleSetRepository.findById(SET_PRIMARY))
                .thenReturn(Optional.of(ruleSet(SET_PRIMARY, 1)));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(
                SET_PRIMARY)).thenReturn(List.of(
                new RuleSetItem(SET_PRIMARY, definition.getId(),
                        definition.getRuleKey(), 0, null, true)));
        when(definitionRepository.findById(definition.getId()))
                .thenReturn(Optional.of(definition));
    }

    @Test
    void shouldDeduplicateIdenticalShadowedTriples() {
        RuleDefinition definition = definition(1L, "PROJ-AUTH-001", 1,
                RuleSeverity.HIGH);
        long thirdSet = 30L;
        when(bindingRepository
                .findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
                        REPOSITORY_ID)).thenReturn(List.of(
                binding(SET_PRIMARY, 10), binding(SET_SECONDARY, 20),
                binding(thirdSet, 30)));
        for (long setId : List.of(SET_PRIMARY, SET_SECONDARY, thirdSet)) {
            when(ruleSetRepository.findById(setId))
                    .thenReturn(Optional.of(ruleSet(setId, 1)));
            when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(setId))
                    .thenReturn(List.of(new RuleSetItem(setId, definition.getId(),
                            definition.getRuleKey(), 0, null, true)));
        }
        when(definitionRepository.findById(definition.getId()))
                .thenReturn(Optional.of(definition));

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertEquals(1, resolution.ruleCount());
        assertEquals(1, resolution.excludedCount());
        assertEquals("SHADOWED", resolution.exclusions().get(0).reason());
    }

    @Test
    void shouldKeepShadowedExclusionsWithDifferentVersions() {
        RuleDefinition winner = definition(1L, "PROJ-AUTH-001", 3,
                RuleSeverity.HIGH);
        RuleDefinition first = definition(2L, "PROJ-AUTH-001", 1,
                RuleSeverity.HIGH);
        RuleDefinition second = definition(3L, "PROJ-AUTH-001", 2,
                RuleSeverity.HIGH);
        long thirdSet = 30L;
        when(bindingRepository
                .findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
                        REPOSITORY_ID)).thenReturn(List.of(
                binding(SET_PRIMARY, 10), binding(SET_SECONDARY, 20),
                binding(thirdSet, 30)));
        when(ruleSetRepository.findById(SET_PRIMARY))
                .thenReturn(Optional.of(ruleSet(SET_PRIMARY, 1)));
        when(ruleSetRepository.findById(SET_SECONDARY))
                .thenReturn(Optional.of(ruleSet(SET_SECONDARY, 1)));
        when(ruleSetRepository.findById(thirdSet))
                .thenReturn(Optional.of(ruleSet(thirdSet, 1)));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(
                SET_PRIMARY)).thenReturn(List.of(new RuleSetItem(
                SET_PRIMARY, winner.getId(), winner.getRuleKey(), 0,
                null, true)));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(
                SET_SECONDARY)).thenReturn(List.of(new RuleSetItem(
                SET_SECONDARY, first.getId(), first.getRuleKey(), 0,
                null, true)));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(thirdSet))
                .thenReturn(List.of(new RuleSetItem(thirdSet, second.getId(),
                        second.getRuleKey(), 0, null, true)));
        when(definitionRepository.findById(1L)).thenReturn(Optional.of(winner));
        when(definitionRepository.findById(2L)).thenReturn(Optional.of(first));
        when(definitionRepository.findById(3L)).thenReturn(Optional.of(second));

        RuleResolutionService.Resolution resolution =
                service.resolve(repository());

        assertEquals(1, resolution.ruleCount());
        assertEquals(2, resolution.excludedCount());
        assertEquals(2, resolution.exclusions().stream()
                .filter(item -> "SHADOWED".equals(item.reason())).count());
    }

    @Test
    void shouldProduceStableHashForResolvedItems() {
        stubTwoActiveRules();

        String first = service.resolve(repository()).hash();
        String second = service.resolve(repository()).hash();

        assertEquals(first, second);
    }

    private void stubTwoActiveRules() {
        when(bindingRepository
                .findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
                        REPOSITORY_ID)).thenReturn(List.of(
                binding(SET_PRIMARY, 10)));
        when(ruleSetRepository.findById(SET_PRIMARY))
                .thenReturn(Optional.of(ruleSet(SET_PRIMARY, 1)));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(
                SET_PRIMARY)).thenReturn(List.of(
                new RuleSetItem(SET_PRIMARY, 1L, "PROJ-A-001", 0, null, true),
                new RuleSetItem(SET_PRIMARY, 2L, "PROJ-B-002", 1, null, true)));
        when(definitionRepository.findById(1L)).thenReturn(Optional.of(
                definition(1L, "PROJ-A-001", 1, RuleSeverity.HIGH)));
        when(definitionRepository.findById(2L)).thenReturn(Optional.of(
                definition(2L, "PROJ-B-002", 1, RuleSeverity.LOW)));
    }

    private static ReviewRulesProperties properties(int maxRules,
                                                    int maxTotalChars,
                                                    int maxPathGlobs) {
        return properties(maxRules, maxTotalChars, maxPathGlobs, false);
    }

    private static ReviewRulesProperties properties(int maxRules,
                                                    int maxTotalChars,
                                                    int maxPathGlobs,
                                                    boolean patternEnabled) {
        return new ReviewRulesProperties(true, "token", maxRules, 500, 2_000,
                200, maxTotalChars, maxPathGlobs, 100, 1,
                new ReviewRulesProperties.PatternSettings(patternEnabled));
    }

    private static TrackedRepository repository() {
        TrackedRepository repository = new TrackedRepository("owner", "repo");
        ReflectionTestUtils.setField(repository, "id", REPOSITORY_ID);
        return repository;
    }

    private static RuleSet ruleSet(long id, int revision) {
        RuleSet ruleSet = new RuleSet("set-" + id, RuleScope.PROJECT,
                null, RuleSetStatus.ACTIVE);
        ReflectionTestUtils.setField(ruleSet, "id", id);
        for (int index = 0; index < revision; index++) {
            ruleSet.incrementRevision();
        }
        return ruleSet;
    }

    private static RuleRepositoryBinding binding(long ruleSetId, int priority) {
        return new RuleRepositoryBinding(REPOSITORY_ID, ruleSetId, priority,
                true);
    }

    private static RuleDefinition definition(long id, String ruleKey,
                                             int version,
                                             RuleSeverity severity) {
        RuleDefinition definition = new RuleDefinition(ruleKey, version,
                RuleCategory.SECURITY, severity, "JAVA", "[]",
                RuleDetectionType.PROMPT, "title-" + ruleKey,
                "description-" + ruleKey, "instruction", null, "[]",
                RuleStatus.ACTIVE);
        ReflectionTestUtils.setField(definition, "id", id);
        return definition;
    }

    private static RuleDefinition patternDefinition(long id, String ruleKey,
                                                    String pattern) {
        RuleDefinition definition = new RuleDefinition(ruleKey, 1,
                RuleCategory.SECURITY, RuleSeverity.HIGH, "JAVA", "[]",
                RuleDetectionType.PATTERN, "title-" + ruleKey,
                "description-" + ruleKey, "instruction", pattern, "[]",
                RuleStatus.ACTIVE);
        ReflectionTestUtils.setField(definition, "id", id);
        return definition;
    }
}
