package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.rule.dto.RuleSetDetailResponse;
import cn.codesentinel.rule.dto.RuleSetItemsRequest;
import cn.codesentinel.rule.dto.RuleSetRequest;
import cn.codesentinel.rule.dto.RuleSetResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RuleSetServiceTest {

    private static final long SET_ID = 12L;

    private RuleSetRepository ruleSetRepository;
    private RuleSetItemRepository itemRepository;
    private RuleDefinitionRepository definitionRepository;
    private RuleSetService service;

    @BeforeEach
    void setUp() {
        ruleSetRepository = mock(RuleSetRepository.class);
        itemRepository = mock(RuleSetItemRepository.class);
        definitionRepository = mock(RuleDefinitionRepository.class);
        service = new RuleSetService(ruleSetRepository, itemRepository,
                definitionRepository,
                new ReviewRulesProperties(true, "token", 50, 500, 2_000, 200,
                        8_000, 10, 3, 1,
                        new ReviewRulesProperties.PatternSettings(false)));
    }

    @Test
    void shouldCreateRuleSet() {
        when(ruleSetRepository.findByName("backend")).thenReturn(
                Optional.empty());
        when(ruleSetRepository.saveAndFlush(any(RuleSet.class)))
                .thenAnswer(invocation -> {
                    RuleSet ruleSet = invocation.getArgument(0);
                    ReflectionTestUtils.setField(ruleSet, "id", SET_ID);
                    return ruleSet;
                });

        RuleSetResponse response = service.create(new RuleSetRequest(
                "backend", "project", "Backend rules"));

        assertEquals(SET_ID, response.id());
        assertEquals("PROJECT", response.scope());
        assertEquals("ACTIVE", response.status());
        assertEquals(0, response.revision());
    }

    @Test
    void shouldRejectDuplicateNameAndInvalidScope() {
        when(ruleSetRepository.findByName("backend"))
                .thenReturn(Optional.of(ruleSet(1)));

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.create(new RuleSetRequest("backend",
                        "project", null)));
        assertEquals(409, error.status());

        when(ruleSetRepository.findByName("frontend"))
                .thenReturn(Optional.empty());
        error = assertThrows(RuleApiException.class,
                () -> service.create(new RuleSetRequest("frontend",
                        "repository", null)));
        assertEquals(422, error.status());
    }

    @Test
    void shouldRejectTeamScopeWithExplicitErrorCode() {
        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.create(new RuleSetRequest("team", "team",
                        null)));

        assertEquals(422, error.status());
        assertEquals("invalid_scope", error.code());
        verify(ruleSetRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldAllowGlobalScope() {
        when(ruleSetRepository.findByName("global"))
                .thenReturn(Optional.empty());
        when(ruleSetRepository.saveAndFlush(any(RuleSet.class)))
                .thenAnswer(invocation -> {
                    RuleSet ruleSet = invocation.getArgument(0);
                    ReflectionTestUtils.setField(ruleSet, "id", SET_ID);
                    return ruleSet;
                });

        RuleSetResponse response = service.create(new RuleSetRequest(
                "global", "GLOBAL", "Organization baseline"));

        assertEquals("GLOBAL", response.scope());
    }

    @Test
    void shouldReplaceItemsAndIncrementRevision() {
        RuleSet ruleSet = ruleSet(1);
        when(ruleSetRepository.findByIdForUpdate(SET_ID))
                .thenReturn(Optional.of(ruleSet));
        RuleDefinition first = definition(1L, "PROJ-A-001", 1);
        RuleDefinition second = definition(2L, "PROJ-B-002", 2);
        when(definitionRepository.findById(1L)).thenReturn(Optional.of(first));
        when(definitionRepository.findFirstByRuleKeyOrderByVersionDesc(
                "PROJ-A-001")).thenReturn(Optional.of(first));
        when(definitionRepository.findById(2L))
                .thenReturn(Optional.of(second));
        when(itemRepository.findByRuleSetIdOrderByPositionAscIdAsc(SET_ID))
                .thenReturn(List.of());
        when(ruleSetRepository.saveAndFlush(ruleSet)).thenReturn(ruleSet);

        RuleSetDetailResponse response = service.replaceItems(SET_ID,
                new RuleSetItemsRequest(1, List.of(
                        new RuleSetItemsRequest.Item("PROJ-A-001", null,
                                null, true),
                        new RuleSetItemsRequest.Item(null, 2L, "CRITICAL",
                                false))));

        assertEquals(2, response.ruleSet().revision());
        assertEquals(0, response.items().size());
        verify(itemRepository).deleteByRuleSetId(SET_ID);
        verify(itemRepository).saveAll(any());
    }

    @Test
    void shouldRejectStaleRevision() {
        when(ruleSetRepository.findByIdForUpdate(SET_ID))
                .thenReturn(Optional.of(ruleSet(3)));

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.replaceItems(SET_ID,
                        new RuleSetItemsRequest(2, List.of())));
        assertEquals(409, error.status());
        verify(itemRepository, never()).deleteByRuleSetId(any());
    }

    @Test
    void shouldRejectDuplicateRuleKeysInOneSet() {
        when(ruleSetRepository.findByIdForUpdate(SET_ID))
                .thenReturn(Optional.of(ruleSet(1)));
        RuleDefinition definition = definition(1L, "PROJ-A-001", 1);
        when(definitionRepository.findById(1L))
                .thenReturn(Optional.of(definition));

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.replaceItems(SET_ID,
                        new RuleSetItemsRequest(1, List.of(
                                new RuleSetItemsRequest.Item(null, 1L, null,
                                        true),
                                new RuleSetItemsRequest.Item(null, 1L, null,
                                        true)))));
        assertEquals(422, error.status());
    }

    @Test
    void shouldRejectTooManyItems() {
        when(ruleSetRepository.findByIdForUpdate(SET_ID))
                .thenReturn(Optional.of(ruleSet(1)));
        List<RuleSetItemsRequest.Item> items = new java.util.ArrayList<>();
        for (int index = 0; index < 4; index++) {
            items.add(new RuleSetItemsRequest.Item("R-" + index, null, null,
                    true));
        }

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.replaceItems(SET_ID,
                        new RuleSetItemsRequest(1, items)));
        assertEquals(422, error.status());
    }

    @Test
    void shouldRejectUnknownRuleDefinition() {
        when(ruleSetRepository.findByIdForUpdate(SET_ID))
                .thenReturn(Optional.of(ruleSet(1)));
        when(definitionRepository.findById(1L)).thenReturn(Optional.empty());

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.replaceItems(SET_ID,
                        new RuleSetItemsRequest(1, List.of(
                                new RuleSetItemsRequest.Item(null, 1L, null,
                                        true)))));
        assertEquals(404, error.status());
    }

    @Test
    void shouldFilterListByScopeAndStatus() {
        RuleSet active = ruleSet(0);
        RuleSet disabled = ruleSet(1);
        ReflectionTestUtils.setField(disabled, "status",
                RuleSetStatus.ARCHIVED);
        when(ruleSetRepository.findAllByOrderByIdAsc())
                .thenReturn(List.of(active, disabled));

        assertTrue(service.list(null, "archived", 1, 20).items().size() == 1);
        assertEquals("ARCHIVED",
                service.list(null, "archived", 1, 20).items().get(0).status());
        assertEquals(2, service.list(null, null, 1, 20).items().size());
    }

    private static RuleSet ruleSet(int revision) {
        RuleSet ruleSet = new RuleSet("backend", RuleScope.PROJECT,
                null, RuleSetStatus.ACTIVE);
        ReflectionTestUtils.setField(ruleSet, "id", SET_ID);
        for (int index = 0; index < revision; index++) {
            ruleSet.incrementRevision();
        }
        return ruleSet;
    }

    private static RuleDefinition definition(long id, String ruleKey,
                                             int version) {
        RuleDefinition definition = new RuleDefinition(ruleKey, version,
                RuleCategory.SECURITY, RuleSeverity.HIGH, "JAVA", "[]",
                RuleDetectionType.PROMPT, "title-" + ruleKey,
                "description-" + ruleKey, null, null, "[]",
                RuleStatus.ACTIVE);
        ReflectionTestUtils.setField(definition, "id", id);
        return definition;
    }
}
