package cn.codesentinel.controller;

import cn.codesentinel.review.ReviewPageResponse;
import cn.codesentinel.rule.RuleApiException;
import cn.codesentinel.rule.RuleApiGuard;
import cn.codesentinel.rule.RuleDefinitionService;
import cn.codesentinel.rule.RuleExecutionService;
import cn.codesentinel.rule.dto.RuleDefinitionResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RuleController.class)
class RuleControllerTest {

    private static final String TOKEN_HEADER = "X-Internal-Token";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private RuleDefinitionService definitionService;

    @MockBean
    private RuleExecutionService executionService;

    @MockBean
    private RuleApiGuard guard;

    @Test
    void shouldRejectMissingTokenBeforeCallingTheService() throws Exception {
        doThrow(new RuleApiException(401, "unauthorized",
                "invalid or missing internal token"))
                .when(guard).check(isNull());

        mockMvc.perform(post("/api/rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("unauthorized"));

        verify(definitionService, never()).create(any());
    }

    @Test
    void shouldReturn503WhenFeatureIsDisabled() throws Exception {
        doThrow(RuleApiException.disabled()).when(guard).check("token");

        mockMvc.perform(get("/api/rules").header(TOKEN_HEADER, "token"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("rules_disabled"));
    }

    @Test
    void shouldCreateRuleAndReturnCamelCaseBody() throws Exception {
        doNothing().when(guard).check("token");
        when(definitionService.create(any())).thenReturn(response());

        mockMvc.perform(post("/api/rules")
                        .header(TOKEN_HEADER, "token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rule_key": "PROJ-AUTH-001",
                                  "category": "SECURITY",
                                  "severity": "HIGH",
                                  "languages": ["JAVA"],
                                  "path_globs": ["**/*Controller.java"],
                                  "detection_type": "PROMPT",
                                  "title": "Controllers must authorize",
                                  "description": "Every handler must check.",
                                  "instruction": "Flag missing checks.",
                                  "references": ["PROJECT-SEC-3"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ruleKey").value("PROJ-AUTH-001"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void shouldMapValidationFailureToSafeErrorBody() throws Exception {
        doNothing().when(guard).check("token");
        when(definitionService.create(any())).thenThrow(
                RuleApiException.invalid("category", "unsupported"));

        mockMvc.perform(post("/api/rules")
                        .header(TOKEN_HEADER, "token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("invalid_rule"))
                .andExpect(jsonPath("$.field").value("category"))
                .andExpect(jsonPath("$.reason").value("unsupported"));
    }

    @Test
    void shouldListRules() throws Exception {
        doNothing().when(guard).check("token");
        when(definitionService.list(null, null, null, null, 1, 20))
                .thenReturn(new ReviewPageResponse<>(List.of(response()), 1,
                        20, 1, 1, false));

        mockMvc.perform(get("/api/rules").header(TOKEN_HEADER, "token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].ruleKey")
                        .value("PROJ-AUTH-001"))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    private static RuleDefinitionResponse response() {
        return new RuleDefinitionResponse(1L, "PROJ-AUTH-001", 1,
                "SECURITY", "HIGH", List.of("JAVA"),
                List.of("**/*Controller.java"), "PROMPT",
                "Controllers must authorize", "Every handler must check.",
                "Flag missing checks.", null, List.of("PROJECT-SEC-3"),
                "ACTIVE", null);
    }
}
