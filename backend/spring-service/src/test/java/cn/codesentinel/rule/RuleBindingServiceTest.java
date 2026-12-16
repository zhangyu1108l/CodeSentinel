package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.gitrepo.RepositoryResolver;
import cn.codesentinel.gitrepo.TrackedRepository;
import cn.codesentinel.rule.dto.EffectiveRulesResponse;
import cn.codesentinel.rule.dto.RuleBindingRequest;
import cn.codesentinel.rule.dto.RuleBindingResponse;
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

class RuleBindingServiceTest {

    private static final long REPOSITORY_ID = 77L;
    private static final long SET_ID = 12L;

    private RuleRepositoryBindingRepository bindingRepository;
    private RuleSetRepository ruleSetRepository;
    private RepositoryResolver repositoryResolver;
    private RuleResolutionService resolutionService;
    private RuleBindingService service;

    @BeforeEach
    void setUp() {
        bindingRepository = mock(RuleRepositoryBindingRepository.class);
        ruleSetRepository = mock(RuleSetRepository.class);
        repositoryResolver = mock(RepositoryResolver.class);
        resolutionService = mock(RuleResolutionService.class);
        service = new RuleBindingService(bindingRepository, ruleSetRepository,
                repositoryResolver, resolutionService,
                new ReviewRulesProperties(true, "token", 50, 500, 2_000, 200,
                        8_000, 10, 100, 1,
                        new ReviewRulesProperties.PatternSettings(false)));
    }

    @Test
    void shouldCreateBindingWithScopeDefaultPriority() {
        when(ruleSetRepository.findById(SET_ID))
                .thenReturn(Optional.of(ruleSet()));
        when(repositoryResolver.resolve("owner", "repo"))
                .thenReturn(repository());
        when(bindingRepository.findByRepositoryIdAndRuleSetId(
                REPOSITORY_ID, SET_ID)).thenReturn(Optional.empty());
        when(bindingRepository.saveAndFlush(any(RuleRepositoryBinding.class)))
                .thenAnswer(invocation -> {
                    RuleRepositoryBinding binding = invocation.getArgument(0);
                    ReflectionTestUtils.setField(binding, "id", 5L);
                    return binding;
                });

        RuleBindingResponse response = service.upsert("owner", "repo", SET_ID,
                null);

        assertEquals(5L, response.id());
        assertEquals(100, response.priority());
        assertTrue(response.enabled());
        assertEquals("backend", response.ruleSetName());
    }

    @Test
    void shouldUpdateExistingBindingInPlace() {
        RuleRepositoryBinding binding = new RuleRepositoryBinding(
                REPOSITORY_ID, SET_ID, 100, true);
        ReflectionTestUtils.setField(binding, "id", 5L);
        when(ruleSetRepository.findById(SET_ID))
                .thenReturn(Optional.of(ruleSet()));
        when(repositoryResolver.resolve("owner", "repo"))
                .thenReturn(repository());
        when(bindingRepository.findByRepositoryIdAndRuleSetId(
                REPOSITORY_ID, SET_ID)).thenReturn(Optional.of(binding));
        when(bindingRepository.saveAndFlush(binding)).thenReturn(binding);

        RuleBindingResponse response = service.upsert("owner", "repo", SET_ID,
                new RuleBindingRequest(7, false));

        assertEquals(7, response.priority());
        assertEquals(false, response.enabled());
        assertEquals(7, binding.getPriority());
    }

    @Test
    void shouldRejectInactiveSetAndNegativePriority() {
        RuleSet ruleSet = ruleSet();
        ReflectionTestUtils.setField(ruleSet, "status",
                RuleSetStatus.ARCHIVED);
        when(ruleSetRepository.findById(SET_ID))
                .thenReturn(Optional.of(ruleSet));
        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.upsert("owner", "repo", SET_ID, null));
        assertEquals(409, error.status());

        when(ruleSetRepository.findById(SET_ID))
                .thenReturn(Optional.of(ruleSet()));
        error = assertThrows(RuleApiException.class,
                () -> service.upsert("owner", "repo", SET_ID,
                        new RuleBindingRequest(-1, true)));
        assertEquals(409, error.status());
    }

    @Test
    void shouldRejectTeamRuleSetAndOutOfRangePriority() {
        RuleSet team = new RuleSet("team", RuleScope.TEAM, null,
                RuleSetStatus.ACTIVE);
        ReflectionTestUtils.setField(team, "id", SET_ID);
        when(ruleSetRepository.findById(SET_ID)).thenReturn(Optional.of(team));

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.upsert("owner", "repo", SET_ID, null));
        assertEquals(422, error.status());
        assertEquals("invalid_scope", error.code());

        when(ruleSetRepository.findById(SET_ID))
                .thenReturn(Optional.of(ruleSet()));
        error = assertThrows(RuleApiException.class,
                () -> service.upsert("owner", "repo", SET_ID,
                        new RuleBindingRequest(1_000, true)));
        assertEquals(409, error.status());
    }

    @Test
    void shouldRejectUnknownRuleSet() {
        when(ruleSetRepository.findById(SET_ID)).thenReturn(Optional.empty());

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.upsert("owner", "repo", SET_ID, null));
        assertEquals(404, error.status());
    }

    @Test
    void shouldUnbindOnlyRegisteredRepositories() {
        when(repositoryResolver.find("owner", "repo")).thenReturn(null);
        service.unbind("owner", "repo", SET_ID);
        verify(bindingRepository, never()).deleteBinding(any(), any());

        when(repositoryResolver.find("owner", "repo"))
                .thenReturn(repository());
        service.unbind("owner", "repo", SET_ID);
        verify(bindingRepository).deleteBinding(REPOSITORY_ID, SET_ID);
    }

    @Test
    void shouldListOnlyRegisteredRepositoryBindings() {
        when(repositoryResolver.find("owner", "repo")).thenReturn(null);
        assertTrue(service.list("owner", "repo").isEmpty());

        when(repositoryResolver.find("owner", "repo"))
                .thenReturn(repository());
        RuleRepositoryBinding binding = new RuleRepositoryBinding(
                REPOSITORY_ID, SET_ID, 100, true);
        ReflectionTestUtils.setField(binding, "id", 5L);
        when(bindingRepository
                .findByRepositoryIdOrderByPriorityAscRuleSetIdAsc(
                        REPOSITORY_ID)).thenReturn(List.of(binding));
        when(ruleSetRepository.findById(SET_ID))
                .thenReturn(Optional.of(ruleSet()));

        List<RuleBindingResponse> responses = service.list("owner", "repo");
        assertEquals(1, responses.size());
        assertEquals(5L, responses.get(0).id());
    }

    @Test
    void shouldRejectPreviewForUnregisteredRepository() {
        when(repositoryResolver.find("owner", "repo")).thenReturn(null);

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.effectiveRules("owner", "repo"));
        assertEquals(404, error.status());
        verify(repositoryResolver, never()).resolve(any(), any());
    }

    @Test
    void shouldExposeDeterministicEffectiveRulesWithoutCreatingRepository() {
        when(repositoryResolver.find("owner", "repo"))
                .thenReturn(repository());
        when(resolutionService.resolve(any())).thenReturn(
                new RuleResolutionService.Resolution(List.of(), List.of(),
                        RuleCanonicalizer.hash(List.of()), "READY"));

        EffectiveRulesResponse response = service.effectiveRules("owner",
                "repo");

        assertEquals("owner/repo", response.repository());
        assertEquals(REPOSITORY_ID, response.repositoryId());
        assertEquals(1, response.schemaVersion());
        assertEquals("READY", response.status());
        assertEquals(0, response.ruleCount());
        verify(repositoryResolver, never()).resolve(any(), any());
    }

    private static RuleSet ruleSet() {
        RuleSet ruleSet = new RuleSet("backend", RuleScope.PROJECT, null,
                RuleSetStatus.ACTIVE);
        ReflectionTestUtils.setField(ruleSet, "id", SET_ID);
        return ruleSet;
    }

    private static TrackedRepository repository() {
        TrackedRepository repository = new TrackedRepository("owner", "repo");
        ReflectionTestUtils.setField(repository, "id", REPOSITORY_ID);
        return repository;
    }
}
