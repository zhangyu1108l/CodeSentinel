package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.review.ReviewPageResponse;
import cn.codesentinel.rule.dto.RuleDefinitionRequest;
import cn.codesentinel.rule.dto.RuleDefinitionResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RuleDefinitionServiceTest {

    private RuleDefinitionRepository repository;
    private RuleDefinitionService service;

    @BeforeEach
    void setUp() {
        repository = mock(RuleDefinitionRepository.class);
        ReviewRulesProperties properties = new ReviewRulesProperties(true,
                "token", 50, 500, 2_000, 200, 8_000, 10, 100, 1,
                new ReviewRulesProperties.PatternSettings(true));
        service = new RuleDefinitionService(repository,
                new RuleValidationService(properties), new ObjectMapper());
    }

    @Test
    void shouldCreateFirstVersionAsActive() {
        when(repository.existsByRuleKey("PROJ-AUTH-001")).thenReturn(false);
        when(repository.saveAndFlush(any(RuleDefinition.class)))
                .thenAnswer(invocation -> {
                    RuleDefinition definition = invocation.getArgument(0);
                    ReflectionTestUtils.setField(definition, "id", 1L);
                    return definition;
                });

        RuleDefinitionResponse response = service.create(request("PROJ-AUTH-001",
                null));

        assertEquals(1, response.version());
        assertEquals("ACTIVE", response.status());
        assertEquals("PROJ-AUTH-001", response.ruleKey());
        assertEquals(List.of("JAVA"), response.languages());
        assertEquals("PROMPT", response.detectionType());
        assertNull(response.pattern());
    }

    @Test
    void shouldPersistPatternForPatternRule() {
        when(repository.existsByRuleKey("PROJ-PAT-001")).thenReturn(false);
        when(repository.saveAndFlush(any(RuleDefinition.class)))
                .thenAnswer(invocation -> {
                    RuleDefinition definition = invocation.getArgument(0);
                    ReflectionTestUtils.setField(definition, "id", 2L);
                    return definition;
                });

        RuleDefinitionResponse response = service.create(
                patternRequest("execute\\s*\\(.*\\+.*\\)"));

        assertEquals("PATTERN", response.detectionType());
        assertEquals("execute\\s*\\(.*\\+.*\\)", response.pattern());
        org.mockito.ArgumentCaptor<RuleDefinition> captor =
                org.mockito.ArgumentCaptor.forClass(RuleDefinition.class);
        verify(repository).saveAndFlush(captor.capture());
        assertEquals("execute\\s*\\(.*\\+.*\\)",
                captor.getValue().getPattern());
    }

    @Test
    void shouldRejectDuplicateRuleKey() {
        when(repository.existsByRuleKey("PROJ-AUTH-001")).thenReturn(true);

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.create(request("PROJ-AUTH-001", null)));
        assertEquals(409, error.status());
    }

    @Test
    void shouldAppendNextVersionWithExpectedRevision() {
        RuleDefinition latest = definition(1L, "PROJ-AUTH-001", 2,
                RuleStatus.ACTIVE);
        when(repository.findFirstByRuleKeyOrderByVersionDesc("PROJ-AUTH-001"))
                .thenReturn(Optional.of(latest));
        when(repository.saveAndFlush(any(RuleDefinition.class)))
                .thenAnswer(invocation -> {
                    RuleDefinition definition = invocation.getArgument(0);
                    ReflectionTestUtils.setField(definition, "id", 3L);
                    return definition;
                });

        RuleDefinitionResponse response = service.appendVersion(
                "PROJ-AUTH-001", request("PROJ-AUTH-001", 2));

        assertEquals(3, response.version());
        assertEquals("ACTIVE", response.status());
    }

    @Test
    void shouldRejectAppendWhenExpectedVersionIsStale() {
        when(repository.findFirstByRuleKeyOrderByVersionDesc("PROJ-AUTH-001"))
                .thenReturn(Optional.of(definition(1L, "PROJ-AUTH-001", 2,
                        RuleStatus.ACTIVE)));

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.appendVersion("PROJ-AUTH-001",
                        request("PROJ-AUTH-001", 1)));
        assertEquals(409, error.status());
    }

    @Test
    void shouldRejectAppendForUnknownRule() {
        when(repository.findFirstByRuleKeyOrderByVersionDesc("PROJ-AUTH-001"))
                .thenReturn(Optional.empty());

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.appendVersion("PROJ-AUTH-001",
                        request("PROJ-AUTH-001", 1)));
        assertEquals(404, error.status());
    }

    @Test
    void shouldRejectAppendWithDifferentRuleKey() {
        when(repository.findFirstByRuleKeyOrderByVersionDesc("PROJ-AUTH-001"))
                .thenReturn(Optional.of(definition(1L, "PROJ-AUTH-001", 1,
                        RuleStatus.ACTIVE)));

        RuleApiException error = assertThrows(RuleApiException.class,
                () -> service.appendVersion("PROJ-AUTH-001",
                        request("OTHER-001", 1)));
        assertEquals(422, error.status());
    }

    @Test
    void shouldChangeStatusOfEveryVersion() {
        RuleDefinition version2 = definition(2L, "PROJ-AUTH-001", 2,
                RuleStatus.ACTIVE);
        RuleDefinition version1 = definition(1L, "PROJ-AUTH-001", 1,
                RuleStatus.ACTIVE);
        when(repository.findByRuleKeyOrderByVersionDesc("PROJ-AUTH-001"))
                .thenReturn(List.of(version2, version1));

        RuleDefinitionResponse response = service.changeStatus(
                "PROJ-AUTH-001", "deprecated");

        assertEquals("DEPRECATED", response.status());
        assertEquals(RuleStatus.DEPRECATED, version2.getStatus());
        assertEquals(RuleStatus.DEPRECATED, version1.getStatus());
        verify(repository).saveAll(List.of(version2, version1));
    }

    @Test
    void shouldListLatestVersionOnlyAndFilter() {
        RuleDefinition latestA = definition(2L, "PROJ-A", 2, RuleStatus.ACTIVE);
        RuleDefinition firstA = definition(1L, "PROJ-A", 1, RuleStatus.ACTIVE);
        RuleDefinition b = definition(3L, "PROJ-B", 1, RuleStatus.ACTIVE);
        ReflectionTestUtils.setField(latestA, "category", RuleCategory.BUG);
        ReflectionTestUtils.setField(firstA, "category", RuleCategory.BUG);
        ReflectionTestUtils.setField(b, "category", RuleCategory.SECURITY);
        when(repository.findAllByOrderByRuleKeyAscVersionDesc())
                .thenReturn(List.of(latestA, firstA, b));

        ReviewPageResponse<RuleDefinitionResponse> page = service.list(
                null, "BUG", null, null, 1, 20);

        assertEquals(1, page.items().size());
        assertEquals("PROJ-A", page.items().get(0).ruleKey());
        assertEquals(2, page.items().get(0).version());
    }

    private static RuleDefinitionRequest request(String ruleKey,
                                                 Integer expectedVersion) {
        return new RuleDefinitionRequest(ruleKey, "SECURITY", "HIGH",
                List.of("JAVA"), List.of("**/*Controller.java"), "PROMPT",
                "Controllers must authorize", "Every handler must check.",
                "Flag missing checks.", null, List.of("PROJECT-SEC-3"),
                expectedVersion);
    }

    private static RuleDefinitionRequest patternRequest(String pattern) {
        return new RuleDefinitionRequest("PROJ-PAT-001", "SECURITY", "HIGH",
                List.of("JAVA"), List.of("**/*.java"), "PATTERN",
                "SQL concatenation", "External input concatenated into SQL.",
                "Flag concatenated SQL execution.", pattern, List.of("CWE-89"),
                null);
    }

    private static RuleDefinition definition(long id, String ruleKey,
                                             int version, RuleStatus status) {
        RuleDefinition definition = new RuleDefinition(ruleKey, version,
                RuleCategory.SECURITY, RuleSeverity.HIGH, "JAVA",
                "[\"**/*Controller.java\"]", RuleDetectionType.PROMPT,
                "Controllers must authorize", "Every handler must check.",
                "Flag missing checks.", null, "[\"PROJECT-SEC-3\"]", status);
        ReflectionTestUtils.setField(definition, "id", id);
        return definition;
    }
}
