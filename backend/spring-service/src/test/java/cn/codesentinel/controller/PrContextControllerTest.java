package cn.codesentinel.controller;

import cn.codesentinel.github.GithubApiException;
import cn.codesentinel.prcontext.PrContextFile;
import cn.codesentinel.prcontext.PrContextResponse;
import cn.codesentinel.prcontext.PrContextService;
import cn.codesentinel.rule.RulePayload;
import cn.codesentinel.rule.RulePayloadExclusion;
import cn.codesentinel.rule.RulePayloadItem;
import cn.codesentinel.task.TaskNotFoundException;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value = PrContextController.class,
        properties = "review.context.internal-token=test-token")
class PrContextControllerTest {

    private static final String TOKEN_HEADER = "X-Internal-Token";
    private static final String TOKEN = "test-token";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PrContextService prContextService;

    private PrContextResponse response() {
        PrContextFile available = new PrContextFile(
                "src/App.java",
                null,
                "modified",
                3,
                1,
                4,
                "@@ patch @@",
                "https://github.com/owner/repo/blob/abc/src/App.java",
                true,
                false,
                null,
                "class App {}");
        PrContextFile skipped = new PrContextFile(
                "src/Old.java",
                "src/Legacy.java",
                "removed",
                0,
                5,
                5,
                null,
                "https://github.com/owner/repo/blob/abc/src/Old.java",
                false,
                false,
                "removed",
                null);
        return new PrContextResponse(
                7L, "owner", "repo", 42, "abc123",
                "Add review context", "open", "main", "feature/context",
                List.of(available, skipped));
    }

    private PrContextResponse responseWithRules() {
        RulePayloadItem item = new RulePayloadItem(
                "PROJ-AUTH-001", 3, "SECURITY", "HIGH",
                List.of("JAVA"), List.of("**/*Controller.java"), "PROMPT",
                "Controllers must authorize", "Every handler must check.",
                "Flag handlers without a check.", null, List.of("PROJECT-SEC-3"));
        RulePayloadExclusion exclusion = new RulePayloadExclusion(
                "DUP-001", 1, 9L, "SHADOWED");
        RulePayload rules = new RulePayload(
                1, 42L, 7L, "owner/repo", "9f2c",
                "READY", null, 1, List.of(exclusion), List.of(item));
        return new PrContextResponse(
                7L, "owner", "repo", 42, "abc123",
                "Add review context", "open", "main", "feature/context",
                List.of(), true, rules);
    }

    @Test
    void shouldReturnPrContext() throws Exception {
        when(prContextService.buildContext(7L)).thenReturn(response());

        mockMvc.perform(get("/api/tasks/7/pr-context")
                        .header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value(7))
                .andExpect(jsonPath("$.owner").value("owner"))
                .andExpect(jsonPath("$.repo").value("repo"))
                .andExpect(jsonPath("$.prNumber").value(42))
                .andExpect(jsonPath("$.commitSha").value("abc123"))
                .andExpect(jsonPath("$.title").value("Add review context"))
                .andExpect(jsonPath("$.state").value("open"))
                .andExpect(jsonPath("$.baseRef").value("main"))
                .andExpect(jsonPath("$.headRef").value("feature/context"))
                .andExpect(jsonPath("$.files.length()").value(2))
                .andExpect(jsonPath("$.rulesEnabled").value(false))
                .andExpect(jsonPath("$.rules").value(nullValue()));
    }

    @Test
    void shouldExposeFileFieldsAndContentState() throws Exception {
        when(prContextService.buildContext(7L)).thenReturn(response());

        mockMvc.perform(get("/api/tasks/7/pr-context")
                        .header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.files[0].path").value("src/App.java"))
                .andExpect(jsonPath("$.files[0].status").value("modified"))
                .andExpect(jsonPath("$.files[0].additions").value(3))
                .andExpect(jsonPath("$.files[0].deletions").value(1))
                .andExpect(jsonPath("$.files[0].changes").value(4))
                .andExpect(jsonPath("$.files[0].patch").value("@@ patch @@"))
                .andExpect(jsonPath("$.files[0].content_available").value(true))
                .andExpect(jsonPath("$.files[0].content_truncated").value(false))
                .andExpect(jsonPath("$.files[0].content_reason").value(nullValue()))
                .andExpect(jsonPath("$.files[0].content").value("class App {}"))
                .andExpect(jsonPath("$.files[1].previousPath").value("src/Legacy.java"))
                .andExpect(jsonPath("$.files[1].content_available").value(false))
                .andExpect(jsonPath("$.files[1].content_reason").value("removed"))
                .andExpect(jsonPath("$.files[1].content").value(nullValue()))
                .andExpect(jsonPath("$.files[1].patch").value(nullValue()));
    }

    @Test
    void shouldExposeFrozenRulesSnapshot() throws Exception {
        when(prContextService.buildContext(7L)).thenReturn(responseWithRules());

        mockMvc.perform(get("/api/tasks/7/pr-context")
                        .header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rulesEnabled").value(true))
                .andExpect(jsonPath("$.rules.schema_version").value(1))
                .andExpect(jsonPath("$.rules.snapshot_id").value(42))
                .andExpect(jsonPath("$.rules.task_id").value(7))
                .andExpect(jsonPath("$.rules.repository").value("owner/repo"))
                .andExpect(jsonPath("$.rules.hash").value("9f2c"))
                .andExpect(jsonPath("$.rules.status").value("READY"))
                .andExpect(jsonPath("$.rules.reason").value(nullValue()))
                .andExpect(jsonPath("$.rules.excluded_count").value(1))
                .andExpect(jsonPath("$.rules.excluded[0].rule_key").value("DUP-001"))
                .andExpect(jsonPath("$.rules.excluded[0].reason").value("SHADOWED"))
                .andExpect(jsonPath("$.rules.items[0].rule_key").value("PROJ-AUTH-001"))
                .andExpect(jsonPath("$.rules.items[0].rule_version").value(3))
                .andExpect(jsonPath("$.rules.items[0].severity").value("HIGH"))
                .andExpect(jsonPath("$.rules.items[0].languages[0]").value("JAVA"))
                .andExpect(jsonPath("$.rules.items[0].detection_type").value("PROMPT"));
    }

    @Test
    void shouldRejectMissingInternalToken() throws Exception {
        mockMvc.perform(get("/api/tasks/7/pr-context"))
                .andExpect(status().isUnauthorized());

        verify(prContextService, never()).buildContext(7L);
    }

    @Test
    void shouldRejectBlankInternalToken() throws Exception {
        mockMvc.perform(get("/api/tasks/7/pr-context")
                        .header(TOKEN_HEADER, " "))
                .andExpect(status().isUnauthorized());

        verify(prContextService, never()).buildContext(7L);
    }

    @Test
    void shouldRejectWrongInternalToken() throws Exception {
        mockMvc.perform(get("/api/tasks/7/pr-context")
                        .header(TOKEN_HEADER, "wrong-token"))
                .andExpect(status().isUnauthorized());

        verify(prContextService, never()).buildContext(7L);
    }

    @Test
    void shouldPassTaskIdToService() throws Exception {
        when(prContextService.buildContext(7L)).thenReturn(response());

        mockMvc.perform(get("/api/tasks/7/pr-context")
                        .header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isOk());

        verify(prContextService).buildContext(7L);
    }

    @Test
    void shouldReturn404WhenTaskIsMissing() throws Exception {
        when(prContextService.buildContext(99L))
                .thenThrow(new TaskNotFoundException(99L));

        mockMvc.perform(get("/api/tasks/99/pr-context")
                        .header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldFailWhenContextCannotBeBuilt() throws Exception {
        when(prContextService.buildContext(7L))
                .thenThrow(new GithubApiException(404, "Not Found"));

        // No handler for GitHub failures by design: the servlet container
        // turns the propagated exception into a 5xx response, matching the
        // existing project style of not inventing a new error body.
        ServletException thrown = assertThrows(ServletException.class, () ->
                mockMvc.perform(get("/api/tasks/7/pr-context")
                        .header(TOKEN_HEADER, TOKEN)));

        assertInstanceOf(GithubApiException.class, thrown.getCause());
    }
}
