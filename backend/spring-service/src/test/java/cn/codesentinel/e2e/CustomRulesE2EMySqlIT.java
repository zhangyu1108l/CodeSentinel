package cn.codesentinel.e2e;

import cn.codesentinel.github.FileContent;
import cn.codesentinel.github.GithubAuthService;
import cn.codesentinel.github.GithubFileContentClient;
import cn.codesentinel.github.GithubIssueCommentClient;
import cn.codesentinel.github.GithubPullRequestClient;
import cn.codesentinel.github.GithubPullRequestFilesClient;
import cn.codesentinel.github.GithubReviewCommentClient;
import cn.codesentinel.github.InstallationToken;
import cn.codesentinel.github.IssueCommentRequest;
import cn.codesentinel.github.IssueCommentResponse;
import cn.codesentinel.github.PullRequest;
import cn.codesentinel.github.PullRequestFile;
import cn.codesentinel.github.ReviewCommentRequest;
import cn.codesentinel.github.ReviewCommentResponse;
import cn.codesentinel.gitrepo.TrackedRepositoryRepository;
import cn.codesentinel.rule.ReviewRuleExecution;
import cn.codesentinel.rule.ReviewRuleExecutionRepository;
import cn.codesentinel.rule.RuleCategory;
import cn.codesentinel.rule.RuleDefinition;
import cn.codesentinel.rule.RuleDefinitionRepository;
import cn.codesentinel.rule.RuleDetectionType;
import cn.codesentinel.rule.RuleRepositoryBindingRepository;
import cn.codesentinel.rule.RuleSetItemRepository;
import cn.codesentinel.rule.RuleSetRepository;
import cn.codesentinel.rule.RuleSeverity;
import cn.codesentinel.rule.RuleSnapshotItemRepository;
import cn.codesentinel.rule.RuleSnapshotRepository;
import cn.codesentinel.rule.RuleStatus;
import cn.codesentinel.task.ReviewCommentRepository;
import cn.codesentinel.task.ReviewFindingRepository;
import cn.codesentinel.task.ReviewReport;
import cn.codesentinel.task.ReviewReportRepository;
import cn.codesentinel.task.ReviewResultDelivery;
import cn.codesentinel.task.ReviewResultDeliveryRepository;
import cn.codesentinel.task.ReviewTask;
import cn.codesentinel.task.ReviewTaskOutboxRepository;
import cn.codesentinel.task.ReviewTaskRepository;
import cn.codesentinel.task.ReviewTaskService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.MySQLContainer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 12.6-B end-to-end integration tests for the custom rules contract
 * (REV 3.2): rule versioning, GLOBAL/PROJECT resolution, task snapshot
 * freeze and reuse, PrContext snapshot delivery, result reception with
 * {@code rule_execution}, attribution validation, execution persistence,
 * result idempotency and first-receipt publication.
 *
 * <p>Real Spring Boot wiring and a real disposable MySQL 8.0.46
 * (Testcontainers) are used; every external GitHub boundary is mocked, so
 * no real GitHub request is possible. Rule definitions and bindings are
 * created through the public management API, tasks through
 * {@link ReviewTaskService#createTask} (the unauthenticated webhook
 * controller is deliberately out of scope), results and audits through
 * HTTP.
 */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.generate_statistics=false",
        "review.rules.enabled=true",
        "review.rules.internal-token=e2e-rules-token",
        "review.result.internal-token=e2e-result-token",
        "review.history.internal-token=e2e-history-token",
        "review.context.internal-token=e2e-context-token",
        "review.outbox.enabled=false"
})
@AutoConfigureMockMvc
@Tag("mysql-it")
class CustomRulesE2EMySqlIT {

    private static final String OWNER = "e2e-owner";
    private static final String REPO = "e2e-custom-rules";
    private static final String COMMIT_SHA = "0123456789abcdef0123456789abcdef01234567";
    private static final String TOKEN_HEADER = "X-Internal-Token";
    private static final String RULES_TOKEN = "e2e-rules-token";
    private static final String RESULT_TOKEN = "e2e-result-token";
    private static final String HISTORY_TOKEN = "e2e-history-token";
    private static final String CONTEXT_TOKEN = "e2e-context-token";
    private static final String MAIN_PATH = "src/main/java/com/example/Main.java";
    private static final String MISSING_PATH =
            "src/main/java/com/example/Missing.java";
    private static final String MAIN_PATCH = String.join("\n",
            "@@ -1,2 +1,3 @@",
            " public class Main {",
            "+    // added line",
            "     public static void main(String[] args) {}");

    private static final AtomicLong COMMENT_IDS = new AtomicLong(8_000);
    private static final AtomicLong TASK_SHAS = new AtomicLong(1);

    /**
     * Singleton container per class: the Spring TestContext cache needs
     * stable JDBC properties, and the init scripts recreate the same
     * schema the mysql-it profile uses. It is fully independent of the
     * development database configured by {@code .env}.
     */
    private static final MySQLContainer<?> MYSQL =
            new MySQLContainer<>("mysql:8.0.46")
                    .withDatabaseName("codesentinel_e2e")
                    .withUsername("it")
                    .withPassword("it")
                    .withInitScripts("db/review_task.sql",
                            "db/review_history.sql",
                            "db/review_result_delivery.sql",
                            "db/custom_rules.sql",
                            "db/custom_rules_alter.sql");

    static {
        MYSQL.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name",
                () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private ReviewTaskService reviewTaskService;
    @Autowired
    private ReviewTaskRepository taskRepository;
    @Autowired
    private ReviewTaskOutboxRepository outboxRepository;
    @Autowired
    private ReviewResultDeliveryRepository deliveryRepository;
    @Autowired
    private ReviewReportRepository reportRepository;
    @Autowired
    private ReviewFindingRepository findingRepository;
    @Autowired
    private ReviewCommentRepository commentRepository;
    @Autowired
    private RuleDefinitionRepository definitionRepository;
    @Autowired
    private RuleSetRepository ruleSetRepository;
    @Autowired
    private RuleSetItemRepository setItemRepository;
    @Autowired
    private RuleRepositoryBindingRepository bindingRepository;
    @Autowired
    private RuleSnapshotRepository snapshotRepository;
    @Autowired
    private RuleSnapshotItemRepository snapshotItemRepository;
    @Autowired
    private ReviewRuleExecutionRepository executionRepository;
    @Autowired
    private TrackedRepositoryRepository trackedRepositoryRepository;

    @MockBean
    private GithubAuthService authService;
    @MockBean
    private GithubPullRequestClient pullRequestClient;
    @MockBean
    private GithubPullRequestFilesClient pullRequestFilesClient;
    @MockBean
    private GithubFileContentClient fileContentClient;
    @MockBean
    private GithubIssueCommentClient issueCommentClient;
    @MockBean
    private GithubReviewCommentClient reviewCommentClient;

    @BeforeEach
    void resetDatabaseAndGithubBoundary() {
        commentRepository.deleteAllInBatch();
        findingRepository.deleteAllInBatch();
        reportRepository.deleteAllInBatch();
        deliveryRepository.deleteAllInBatch();
        executionRepository.deleteAllInBatch();
        snapshotItemRepository.deleteAllInBatch();
        snapshotRepository.deleteAllInBatch();
        outboxRepository.deleteAllInBatch();
        bindingRepository.deleteAllInBatch();
        setItemRepository.deleteAllInBatch();
        ruleSetRepository.deleteAllInBatch();
        definitionRepository.deleteAllInBatch();
        trackedRepositoryRepository.deleteAllInBatch();
        taskRepository.deleteAllInBatch();

        COMMENT_IDS.set(8_000);

        InstallationToken token = new InstallationToken(
                "e2e-installation-token", "2099-01-01T00:00:00Z");
        when(authService.getInstallationToken()).thenReturn(token);
        when(pullRequestClient.getPullRequest(anyString(), anyString(),
                anyInt(), any(InstallationToken.class)))
                .thenReturn(new PullRequest(1, "E2E pull request", "open",
                        new PullRequest.Head(COMMIT_SHA, "feature"),
                        new PullRequest.Base("main")));
        when(pullRequestFilesClient.getChangedFiles(anyString(), anyString(),
                anyInt(), any(InstallationToken.class)))
                .thenReturn(List.of(new PullRequestFile(MAIN_PATH, null,
                        "modified", 1, 0, 1, MAIN_PATCH,
                        "https://example.invalid/blob")));
        when(fileContentClient.getFileContent(anyString(), anyString(),
                anyString(), anyString(), any(InstallationToken.class),
                anyLong()))
                .thenReturn(new FileContent(MAIN_PATH, "class Main {}\n",
                        null));
        when(issueCommentClient.createComment(anyString(), anyString(),
                anyInt(), any(IssueCommentRequest.class),
                any(InstallationToken.class)))
                .thenReturn(new IssueCommentResponse(9_001L, "summary",
                        "https://example.invalid/comment/9001"));
        when(reviewCommentClient.createComment(anyString(), anyString(),
                anyInt(), any(ReviewCommentRequest.class),
                any(InstallationToken.class)))
                .thenAnswer(invocation -> new ReviewCommentResponse(
                        COMMENT_IDS.incrementAndGet(), "inline",
                        "https://example.invalid/review-comment"));
    }

    // ------------------------------------------------------------------
    // 1. Rule definitions are append-only and stale appends conflict.
    // ------------------------------------------------------------------

    @Test
    void shouldVersionRuleDefinitionsAndRejectStaleAppend() throws Exception {
        long definitionId = createRule("E2E-SEC-001", "HIGH",
                "v1 title", "v1 description");

        JsonNode appended = appendRuleVersion("E2E-SEC-001",
                "v2 title", "v2 description", "CRITICAL", 1, 201);
        assertEquals(2, appended.get("version").asInt());
        assertTrue(appended.get("id").asLong() > definitionId);

        JsonNode conflict = appendRuleVersion("E2E-SEC-001",
                "stale title", "stale description", "HIGH", 1, 409);
        assertNotNull(conflict);

        JsonNode detail = getJson("/api/rules/{ruleKey}", RULES_TOKEN,
                "E2E-SEC-001");
        assertEquals(2, detail.get("latest").get("version").asInt());
        assertEquals("v2 title", detail.get("latest").get("title").asText());
        assertEquals(2, detail.get("versions").size());
    }

    // ------------------------------------------------------------------
    // 2. GLOBAL and PROJECT sets merge; PROJECT wins the shared key.
    // ------------------------------------------------------------------

    @Test
    void shouldMergeGlobalAndProjectRulesWithProjectWinning()
            throws Exception {
        long sharedId = createRule("E2E-AUTH-001", "MEDIUM",
                "shared title", "shared description");
        long globalOnlyId = createRule("E2E-GLOBAL-001", "MEDIUM",
                "global only", "global only description");
        long projectOnlyId = createRule("E2E-PROJ-001", "LOW",
                "project only", "project only description");

        long globalSetId = createRuleSet("e2e-global", "GLOBAL");
        replaceItems(globalSetId, 0, List.of(
                ruleSetItem(sharedId, "E2E-AUTH-001", null),
                ruleSetItem(globalOnlyId, "E2E-GLOBAL-001", null)));

        long projectSetId = createRuleSet("e2e-project", "PROJECT");
        replaceItems(projectSetId, 0, List.of(
                ruleSetItem(sharedId, "E2E-AUTH-001", "CRITICAL"),
                ruleSetItem(projectOnlyId, "E2E-PROJ-001", null)));

        bind(projectSetId, 100);
        bind(globalSetId, 300);

        ReviewTask task = newTask();
        JsonNode snapshot = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, task.getId());

        assertEquals("READY", snapshot.get("status").asText());
        assertEquals(3, snapshot.get("ruleCount").asInt());
        assertEquals(1, snapshot.get("excludedCount").asInt());

        JsonNode shared = snapshotItemByKey(snapshot.get("items"),
                "E2E-AUTH-001");
        assertEquals("CRITICAL", shared.get("severity").asText());
        assertEquals(1, shared.get("rule_version").asInt());
        JsonNode globalOnly = snapshotItemByKey(snapshot.get("items"),
                "E2E-GLOBAL-001");
        assertEquals("MEDIUM", globalOnly.get("severity").asText());
        JsonNode projectOnly = snapshotItemByKey(snapshot.get("items"),
                "E2E-PROJ-001");
        assertEquals("LOW", projectOnly.get("severity").asText());

        JsonNode shadowed = snapshotExclusionByKey(snapshot.get("excluded"),
                "E2E-AUTH-001");
        assertEquals("SHADOWED", shadowed.get("reason").asText());
        assertEquals(projectSetId,
                shadowed.get("source_rule_set_id").asLong());

        JsonNode preview = getJson(
                "/api/repositories/{owner}/{repo}/effective-rules",
                RULES_TOKEN, OWNER, REPO);
        assertEquals(snapshot.get("hash").asText(),
                preview.get("hash").asText());
        assertEquals(3, preview.get("ruleCount").asInt());
    }

    // ------------------------------------------------------------------
    // 3. A task snapshot is frozen against later rule catalog changes.
    // ------------------------------------------------------------------

    @Test
    void shouldFreezeTaskSnapshotAgainstLaterRuleChanges() throws Exception {
        long definitionId = createRule("E2E-FREEZE-001", "HIGH",
                "frozen v1", "frozen description");
        long setId = createRuleSet("e2e-freeze", "PROJECT");
        replaceItems(setId, 0, List.of(
                ruleSetItem(definitionId, "E2E-FREEZE-001", null)));
        bind(setId, 100);

        ReviewTask task = newTask();
        JsonNode frozen = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, task.getId());
        long snapshotId = frozen.get("snapshotId").asLong();
        String frozenHash = frozen.get("hash").asText();
        JsonNode frozenItem = snapshotItemByKey(frozen.get("items"),
                "E2E-FREEZE-001");
        assertEquals(1, frozenItem.get("rule_version").asInt());
        assertEquals("HIGH", frozenItem.get("severity").asText());
        assertEquals("frozen v1", frozenItem.get("title").asText());

        JsonNode appended = appendRuleVersion("E2E-FREEZE-001",
                "live v2", "live description", "CRITICAL", 1, 201);
        replaceItems(setId, 1, List.of(ruleSetItem(
                appended.get("id").asLong(), "E2E-FREEZE-001", null)));

        JsonNode preview = getJson(
                "/api/repositories/{owner}/{repo}/effective-rules",
                RULES_TOKEN, OWNER, REPO);
        JsonNode liveItem = previewItemByKey(preview.get("items"),
                "E2E-FREEZE-001");
        assertEquals(2, liveItem.get("ruleVersion").asInt());
        assertEquals("CRITICAL", liveItem.get("severity").asText());

        JsonNode stillFrozen = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, task.getId());
        assertEquals(snapshotId, stillFrozen.get("snapshotId").asLong());
        assertEquals(frozenHash, stillFrozen.get("hash").asText());
        JsonNode frozenAfter = snapshotItemByKey(stillFrozen.get("items"),
                "E2E-FREEZE-001");
        assertEquals(1, frozenAfter.get("rule_version").asInt());
        assertEquals("HIGH", frozenAfter.get("severity").asText());
        assertEquals("frozen v1", frozenAfter.get("title").asText());
    }

    // ------------------------------------------------------------------
    // 4. PrContext serves the frozen snapshot, never current rules.
    // ------------------------------------------------------------------

    @Test
    void shouldServeFrozenSnapshotInPrContext() throws Exception {
        long definitionId = createRule("E2E-CONTEXT-001", "HIGH",
                "context v1", "context description");
        long setId = createRuleSet("e2e-context", "PROJECT");
        replaceItems(setId, 0, List.of(
                ruleSetItem(definitionId, "E2E-CONTEXT-001", null)));
        bind(setId, 100);

        ReviewTask task = newTask();
        JsonNode frozen = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, task.getId());

        JsonNode appended = appendRuleVersion("E2E-CONTEXT-001",
                "context v2", "context description", "LOW", 1, 201);
        replaceItems(setId, 1, List.of(ruleSetItem(
                appended.get("id").asLong(), "E2E-CONTEXT-001", null)));

        JsonNode context = getJson("/api/tasks/{taskId}/pr-context",
                CONTEXT_TOKEN, task.getId());

        assertTrue(context.get("rulesEnabled").asBoolean());
        JsonNode rules = context.get("rules");
        assertNotNull(rules);
        assertEquals("READY", rules.get("status").asText());
        assertEquals(frozen.get("snapshotId").asLong(),
                rules.get("snapshot_id").asLong());
        JsonNode item = snapshotItemByKey(rules.get("items"),
                "E2E-CONTEXT-001");
        assertEquals(1, item.get("rule_version").asInt());
        assertEquals("HIGH", item.get("severity").asText());
        assertEquals("context v1", item.get("title").asText());

        JsonNode files = context.get("files");
        assertEquals(1, files.size());
        assertEquals(MAIN_PATH, files.get(0).get("path").asText());
        assertTrue(files.get(0).get("content_available").asBoolean());
        assertEquals("class Main {}\n",
                files.get(0).get("content").asText());

        verify(pullRequestClient, times(1)).getPullRequest(
                anyString(), anyString(), anyInt(),
                any(InstallationToken.class));
        verify(pullRequestFilesClient, times(1)).getChangedFiles(
                anyString(), anyString(), anyInt(),
                any(InstallationToken.class));
        verify(fileContentClient, times(1)).getFileContent(
                anyString(), anyString(), anyString(), anyString(),
                any(InstallationToken.class), anyLong());
    }

    // ------------------------------------------------------------------
    // 5. Re-creating the same task reuses its frozen snapshot.
    // ------------------------------------------------------------------

    @Test
    void shouldReuseFrozenSnapshotForDuplicateTaskCreation()
            throws Exception {
        long definitionId = createRule("E2E-RETRY-001", "HIGH",
                "retry v1", "retry description");
        long setId = createRuleSet("e2e-retry", "PROJECT");
        replaceItems(setId, 0, List.of(
                ruleSetItem(definitionId, "E2E-RETRY-001", null)));
        bind(setId, 100);

        ReviewTask first = newTask();
        long snapshotId = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, first.getId()).get("snapshotId").asLong();

        replaceItems(setId, 1, List.of(
                ruleSetItem(definitionId, "E2E-RETRY-001", "LOW")));

        ReviewTask duplicate = reviewTaskService.createTask(
                first.getOwner(), first.getRepo(), first.getPrNumber(),
                first.getCommitSha());

        assertEquals(first.getId(), duplicate.getId());
        assertEquals(1, taskRepository.count());
        assertEquals(1, snapshotRepository.count());
        assertEquals(1, outboxRepository.count());

        JsonNode afterRetry = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, duplicate.getId());
        assertEquals(snapshotId, afterRetry.get("snapshotId").asLong());
        JsonNode frozen = snapshotItemByKey(afterRetry.get("items"),
                "E2E-RETRY-001");
        assertEquals("HIGH", frozen.get("severity").asText());

        JsonNode preview = getJson(
                "/api/repositories/{owner}/{repo}/effective-rules",
                RULES_TOKEN, OWNER, REPO);
        JsonNode live = previewItemByKey(preview.get("items"),
                "E2E-RETRY-001");
        assertEquals("LOW", live.get("severity").asText());
    }

    // ------------------------------------------------------------------
    // 6. Budget exclusions are PARTIAL/BUDGET_EXCLUDED, never FAILED.
    // ------------------------------------------------------------------

    @Test
    void shouldAcceptBudgetExclusionAsPartialNotFailed() throws Exception {
        long okId = createRule("E2E-OK-001", "HIGH",
                "ok rule", "ok description");
        RuleDefinition longRule = definitionRepository.saveAndFlush(
                new RuleDefinition("E2E-LONG-001", 1, RuleCategory.QUALITY,
                        RuleSeverity.MEDIUM, "JAVA", "[]",
                        RuleDetectionType.PROMPT, "too long",
                        "y".repeat(2_001), "instruction", null, "[]",
                        RuleStatus.ACTIVE));
        long setId = createRuleSet("e2e-budget", "PROJECT");
        replaceItems(setId, 0, List.of(
                ruleSetItem(okId, "E2E-OK-001", null),
                ruleSetItem(longRule.getId(), "E2E-LONG-001", null)));
        bind(setId, 100);

        ReviewTask task = newTask();
        JsonNode snapshot = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, task.getId());
        long snapshotId = snapshot.get("snapshotId").asLong();
        assertEquals("DEGRADED", snapshot.get("status").asText());
        assertEquals(1, snapshot.get("ruleCount").asInt());
        assertNotNull(snapshotItemByKey(snapshot.get("items"),
                "E2E-OK-001"));
        JsonNode budget = snapshotExclusionByKey(snapshot.get("excluded"),
                "E2E-LONG-001");
        assertEquals("LIMIT_EXCEEDED", budget.get("reason").asText());
        assertEquals(setId, budget.get("source_rule_set_id").asLong());

        ObjectNode finding = customFinding("E2E-OK-001", 1, "HIGH",
                MAIN_PATH, 2, 2, "budget scenario finding");
        ObjectNode execution = executionPayload(snapshotId, "PARTIAL",
                List.of(record("E2E-OK-001", 1, "CHECKED", null, 1, 5),
                        record("E2E-LONG-001", 1, "BUDGET_EXCLUDED",
                                "LIMIT_EXCEEDED", 0, 0)),
                List.of(exclusion("E2E-LONG-001", 1, setId,
                        "LIMIT_EXCEEDED")));

        postResult(task, "DEGRADED", List.of(finding), execution, 202);
        assertNotNull(deliveryRepository
                .findByTaskIdAndCommitSha(task.getId(), task.getCommitSha())
                .orElseThrow());

        ReviewReport report = reportRepository.findByTaskId(task.getId())
                .orElseThrow();
        assertEquals("PARTIAL", report.getRuleExecutionStatus());
        assertEquals(snapshotId, report.getRuleSnapshotId());
        assertEquals(1, report.getRulesCheckedCount());
        assertEquals(0, report.getRulesFailedCount());
        assertEquals(1, report.getRulesExcludedCount());

        List<ReviewRuleExecution> rows = executionRepository
                .findByTaskIdOrderByRuleKeyAsc(task.getId());
        assertEquals(2, rows.size());
        assertEquals(0, rows.stream()
                .filter(row -> row.getStatus().name().equals("FAILED"))
                .count());
        assertEquals(1, rows.stream()
                .filter(row -> row.getStatus().name()
                        .equals("BUDGET_EXCLUDED"))
                .count());

        JsonNode audit = getJson("/api/tasks/{taskId}/rule-execution",
                HISTORY_TOKEN, task.getId());
        assertEquals("PARTIAL", audit.get("status").asText());
        assertEquals(1, audit.get("checkedCount").asInt());
        assertEquals(0, audit.get("failedCount").asInt());
        assertEquals(1, audit.get("budgetExcludedCount").asInt());
        assertEquals("BUDGET_EXCLUDED",
                executionRecordByKey(audit.get("records"), "E2E-LONG-001")
                        .get("status").asText());

        // The same budget exclusion reported as FAILED is not a legal
        // rule_execution: it would turn a normal budget outcome into a
        // failure and is rejected before duplicate handling.
        ObjectNode invalid = executionPayload(snapshotId, "PARTIAL",
                List.of(record("E2E-OK-001", 1, "CHECKED", null, 1, 5),
                        record("E2E-LONG-001", 1, "FAILED",
                                "INTERNAL_ERROR", 0, 0)),
                List.of(exclusion("E2E-LONG-001", 1, setId,
                        "LIMIT_EXCEEDED")));
        JsonNode rejected = postResult(task, "DEGRADED", List.of(finding),
                invalid, 422);
        assertTrue(rejected.get("error").asText()
                .contains("budget exclusion requires a BUDGET_EXCLUDED"));
    }

    // ------------------------------------------------------------------
    // 7. rule_execution is persisted and auditable end to end.
    // ------------------------------------------------------------------

    @Test
    void shouldPersistRuleExecutionAndExposeAudit() throws Exception {
        Fixture fixture = singleRuleFixture("E2E-AUDIT-001", "HIGH");
        ReviewTask task = newTask();
        long snapshotId = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, task.getId()).get("snapshotId").asLong();

        ObjectNode finding = customFinding("E2E-AUDIT-001", 1, "HIGH",
                MAIN_PATH, 2, 2, "audit finding");
        ObjectNode execution = executionPayload(snapshotId, "COMPLETE",
                List.of(record("E2E-AUDIT-001", 1, "CHECKED", null, 1, 12)),
                List.of());

        JsonNode receipt = postResult(task, "COMPLETED", List.of(finding),
                execution, 202);
        assertEquals("PUBLISHED", receipt.get("publish_status").asText());
        assertFalse(receipt.get("duplicate").asBoolean());

        ReviewResultDelivery delivery = deliveryRepository
                .findByTaskIdAndCommitSha(task.getId(), task.getCommitSha())
                .orElseThrow();
        assertNotNull(delivery.getRuleExecutionJson());
        assertTrue(delivery.getRuleExecutionJson()
                .contains("\"status\":\"COMPLETE\""));

        List<ReviewRuleExecution> rows = executionRepository
                .findByTaskIdOrderByRuleKeyAsc(task.getId());
        assertEquals(1, rows.size());
        ReviewRuleExecution row = rows.get(0);
        assertEquals("E2E-AUDIT-001", row.getRuleKey());
        assertEquals(1, row.getRuleVersion());
        assertEquals("CHECKED", row.getStatus().name());
        assertNull(row.getReason());
        assertEquals(1, row.getFindingCount());
        assertEquals(12, row.getDurationMs());
        assertEquals(snapshotId, row.getSnapshotId());
        JsonNode preview = getJson(
                "/api/repositories/{owner}/{repo}/effective-rules",
                RULES_TOKEN, OWNER, REPO);
        assertEquals(fixture.setId(), previewItemByKey(preview.get("items"),
                "E2E-AUDIT-001").get("sourceRuleSetId").asLong());

        ReviewReport report = reportRepository.findByTaskId(task.getId())
                .orElseThrow();
        assertEquals("COMPLETE", report.getRuleExecutionStatus());
        assertEquals(1, report.getRulesCheckedCount());
        assertEquals(0, report.getRulesFailedCount());
        assertEquals(0, report.getRulesExcludedCount());

        JsonNode audit = getJson("/api/tasks/{taskId}/rule-execution",
                HISTORY_TOKEN, task.getId());
        assertEquals("COMPLETE", audit.get("status").asText());
        assertEquals(1, audit.get("checkedCount").asInt());
        assertEquals("CHECKED",
                executionRecordByKey(audit.get("records"), "E2E-AUDIT-001")
                        .get("status").asText());

        JsonNode statistics = getJson("/api/rules/statistics",
                RULES_TOKEN);
        JsonNode statsRow = null;
        for (JsonNode candidate : statistics) {
            if ("E2E-AUDIT-001".equals(candidate.get("ruleKey").asText())) {
                statsRow = candidate;
            }
        }
        assertNotNull(statsRow);
        assertEquals(1, statsRow.get("executionCount").asInt());
        assertEquals(1, statsRow.get("findingCount").asInt());
    }

    // ------------------------------------------------------------------
    // 8. CUSTOM attribution key/version/severity is server-validated.
    // ------------------------------------------------------------------

    @Test
    void shouldRejectInvalidCustomFindingAttribution() throws Exception {
        singleRuleFixture("E2E-ATTR-001", "HIGH");
        ReviewTask task = newTask();
        long snapshotId = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, task.getId()).get("snapshotId").asLong();

        ObjectNode wrongVersion = customFinding("E2E-ATTR-001", 2, "HIGH",
                MAIN_PATH, 2, 2, "wrong version");
        JsonNode versionError = postResult(task, "COMPLETED",
                List.of(wrongVersion), zeroExecution(snapshotId), 422);
        assertTrue(versionError.get("error").asText()
                .contains("rule_version"));

        ObjectNode wrongSeverity = customFinding("E2E-ATTR-001", 1, "LOW",
                MAIN_PATH, 2, 2, "wrong severity");
        JsonNode severityError = postResult(task, "COMPLETED",
                List.of(wrongSeverity), zeroExecution(snapshotId), 422);
        assertTrue(severityError.get("error").asText()
                .contains("severity"));

        ObjectNode unknownKey = customFinding("E2E-NOPE-001", 1, "HIGH",
                MAIN_PATH, 2, 2, "unknown key");
        JsonNode unknownError = postResult(task, "COMPLETED",
                List.of(unknownKey), zeroExecution(snapshotId), 422);
        assertTrue(unknownError.get("error").asText()
                .contains("does not exist"));

        ObjectNode poisonedAi = aiFinding("E2E-ATTR-001", MAIN_PATH, 2, 2,
                "AI finding occupying a custom key");
        JsonNode sourceError = postResult(task, "COMPLETED",
                List.of(poisonedAi), zeroExecution(snapshotId), 422);
        assertTrue(sourceError.get("error").asText()
                .contains("must not occupy"));

        ObjectNode missingVersion = customFinding("E2E-ATTR-001", null,
                "HIGH", MAIN_PATH, 2, 2, "missing version");
        JsonNode missingVersionError = postResult(task, "COMPLETED",
                List.of(missingVersion), zeroExecution(snapshotId), 422);
        assertTrue(missingVersionError.get("error").asText()
                .contains("rule_version"));

        assertEquals(0, deliveryRepository.count());
        verifyNoInteractions(issueCommentClient);
        verifyNoInteractions(reviewCommentClient);

        ObjectNode valid = customFinding("E2E-ATTR-001", 1, "HIGH",
                MAIN_PATH, 2, 2, "valid attribution");
        postResult(task, "COMPLETED", List.of(valid),
                executionPayload(snapshotId, "COMPLETE",
                        List.of(record("E2E-ATTR-001", 1, "CHECKED", null,
                                1, 7)),
                        List.of()), 202);
    }

    // ------------------------------------------------------------------
    // 9. Identical re-delivery is idempotent and never republishes.
    // ------------------------------------------------------------------

    @Test
    void shouldTreatIdenticalResultAsIdempotentDuplicate() throws Exception {
        singleRuleFixture("E2E-IDEM-001", "HIGH");
        ReviewTask task = newTask();
        long snapshotId = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, task.getId()).get("snapshotId").asLong();

        ObjectNode finding = customFinding("E2E-IDEM-001", 1, "HIGH",
                MAIN_PATH, 2, 2, "idempotent finding");
        ObjectNode execution = executionPayload(snapshotId, "COMPLETE",
                List.of(record("E2E-IDEM-001", 1, "CHECKED", null, 1, 4)),
                List.of());

        postResult(task, "COMPLETED", List.of(finding), execution, 202);
        JsonNode duplicate = postResult(task, "COMPLETED",
                List.of(finding), execution, 200);
        assertTrue(duplicate.get("duplicate").asBoolean());
        assertEquals("PUBLISHED", duplicate.get("publish_status").asText());

        verify(issueCommentClient, times(1)).createComment(
                anyString(), anyString(), anyInt(),
                any(IssueCommentRequest.class),
                any(InstallationToken.class));
        verify(reviewCommentClient, times(1)).createComment(
                anyString(), anyString(), anyInt(),
                any(ReviewCommentRequest.class),
                any(InstallationToken.class));

        assertEquals(1, deliveryRepository.count());
        assertEquals(1, reportRepository.count());
        assertEquals(1, commentRepository.count());
        assertEquals(1, executionRepository.count());

        ObjectNode conflicting = customFinding("E2E-IDEM-001", 1, "HIGH",
                MAIN_PATH, 2, 2, "changed finding");
        JsonNode conflict = postResult(task, "COMPLETED",
                List.of(conflicting), execution, 409);
        assertTrue(conflict.get("error").asText()
                .contains("different result already exists"));

        verify(issueCommentClient, times(1)).createComment(
                anyString(), anyString(), anyInt(),
                any(IssueCommentRequest.class),
                any(InstallationToken.class));
        verify(reviewCommentClient, times(1)).createComment(
                anyString(), anyString(), anyInt(),
                any(ReviewCommentRequest.class),
                any(InstallationToken.class));
    }

    // ------------------------------------------------------------------
    // 10. First receipt publishes summary and inline comments.
    // ------------------------------------------------------------------

    @Test
    void shouldPublishSummaryAndInlineCommentsOnFirstReceipt()
            throws Exception {
        singleRuleFixture("E2E-PUB-001", "HIGH");
        ReviewTask task = newTask();
        long snapshotId = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, task.getId()).get("snapshotId").asLong();

        ObjectNode custom = customFinding("E2E-PUB-001", 1, "HIGH",
                MAIN_PATH, 2, 2, "custom finding");
        ObjectNode ai = aiFinding("AI-PUB-001", MAIN_PATH, 3, 3,
                "ai finding");
        ObjectNode execution = executionPayload(snapshotId, "COMPLETE",
                List.of(record("E2E-PUB-001", 1, "CHECKED", null, 1, 6)),
                List.of());

        JsonNode receipt = postResult(task, "COMPLETED",
                List.of(custom, ai), execution, 202);
        assertEquals("PUBLISHED", receipt.get("publish_status").asText());

        ArgumentCaptor<IssueCommentRequest> summaryCaptor =
                ArgumentCaptor.forClass(IssueCommentRequest.class);
        verify(issueCommentClient, times(1)).createComment(
                anyString(), anyString(), anyInt(), summaryCaptor.capture(),
                any(InstallationToken.class));
        String summary = summaryCaptor.getValue().body();
        assertTrue(summary.contains("本次审查共发现 2 个问题"));
        assertTrue(summary.contains("HIGH"));
        assertTrue(summary.contains("Security"));

        ArgumentCaptor<ReviewCommentRequest> inlineCaptor =
                ArgumentCaptor.forClass(ReviewCommentRequest.class);
        verify(reviewCommentClient, times(2)).createComment(
                anyString(), anyString(), anyInt(), inlineCaptor.capture(),
                any(InstallationToken.class));
        List<ReviewCommentRequest> requests =
                new ArrayList<>(inlineCaptor.getAllValues());
        assertEquals(2, requests.size());
        assertTrue(requests.stream().allMatch(request ->
                MAIN_PATH.equals(request.path())
                        && task.getCommitSha().equals(request.commitId())
                        && "RIGHT".equals(request.side())));
        assertTrue(requests.stream().anyMatch(request ->
                request.line() == 2));
        assertTrue(requests.stream().anyMatch(request ->
                request.line() == 3));

        ReviewResultDelivery delivery = deliveryRepository
                .findByTaskIdAndCommitSha(task.getId(), task.getCommitSha())
                .orElseThrow();
        assertEquals("PUBLISHED", delivery.getPublishStatus().name());
        assertNotNull(delivery.getPublishOutcomeJson());

        ReviewReport report = reportRepository.findByTaskId(task.getId())
                .orElseThrow();
        assertEquals("PUBLISHED", report.getPublishStatus().name());
        assertEquals(2, report.getFindingCount());
        assertEquals(2, report.getPublishedCommentCount());
        assertEquals(9_001L, report.getSummaryCommentId());
        assertNotNull(report.getPublishedAt());
        assertEquals(2, findingRepository.count());
        assertEquals(2, commentRepository.count());
        assertTrue(commentRepository.findAll().stream()
                .allMatch(comment -> comment.getGithubCommentId() != null));
    }

    // ------------------------------------------------------------------
    // 11. Findings that cannot be placed on the diff are skipped.
    // ------------------------------------------------------------------

    @Test
    void shouldSkipNonCommentableFindingsAndKeepPublishedOnes()
            throws Exception {
        singleRuleFixture("E2E-SKIP-001", "HIGH");
        ReviewTask task = newTask();
        long snapshotId = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, task.getId()).get("snapshotId").asLong();

        ObjectNode commentable = customFinding("E2E-SKIP-001", 1, "HIGH",
                MAIN_PATH, 2, 2, "commentable");
        ObjectNode pathMissing = aiFinding("AI-SKIP-001", MISSING_PATH,
                1, 1, "path not in pr");
        ObjectNode lineMissing = aiFinding("AI-SKIP-002", MAIN_PATH,
                10, 10, "line not in diff");
        ObjectNode execution = executionPayload(snapshotId, "COMPLETE",
                List.of(record("E2E-SKIP-001", 1, "CHECKED", null, 1, 5)),
                List.of());

        JsonNode receipt = postResult(task, "COMPLETED",
                List.of(commentable, pathMissing, lineMissing), execution,
                202);
        assertEquals("PARTIAL", receipt.get("publish_status").asText());

        ArgumentCaptor<ReviewCommentRequest> captor =
                ArgumentCaptor.forClass(ReviewCommentRequest.class);
        verify(reviewCommentClient, times(1)).createComment(
                anyString(), anyString(), anyInt(), captor.capture(),
                any(InstallationToken.class));
        assertEquals(2, captor.getValue().line());
        assertEquals(MAIN_PATH, captor.getValue().path());

        ReviewResultDelivery delivery = deliveryRepository
                .findByTaskIdAndCommitSha(task.getId(), task.getCommitSha())
                .orElseThrow();
        JsonNode outcome = objectMapper.readTree(
                delivery.getPublishOutcomeJson());
        assertEquals("PARTIAL", outcome.get("status").asText());
        assertEquals("PUBLISHED",
                outcome.get("summary").get("status").asText());
        JsonNode comments = outcome.get("comments");
        assertEquals(3, comments.size());
        assertEquals("PUBLISHED", comments.get(0).get("status").asText());
        assertEquals("SKIPPED", comments.get(1).get("status").asText());
        assertEquals("path_not_in_pr",
                comments.get(1).get("reason").asText());
        assertEquals("SKIPPED", comments.get(2).get("status").asText());
        assertEquals("not_in_diff", comments.get(2).get("reason").asText());

        ReviewReport report = reportRepository.findByTaskId(task.getId())
                .orElseThrow();
        assertEquals("PARTIAL", report.getPublishStatus().name());
        assertEquals(1, report.getPublishedCommentCount());
        assertNotNull(report.getSummaryCommentId());
        assertEquals(1, commentRepository.count());
    }

    // ------------------------------------------------------------------
    // 12. Rules-enabled tasks require a matching rule_execution payload.
    // ------------------------------------------------------------------

    @Test
    void shouldRequireMatchingRuleExecutionForRulesEnabledTask()
            throws Exception {
        singleRuleFixture("E2E-REQ-001", "HIGH");
        ReviewTask task = newTask();
        long snapshotId = getJson("/api/tasks/{taskId}/rules",
                HISTORY_TOKEN, task.getId()).get("snapshotId").asLong();
        ObjectNode finding = customFinding("E2E-REQ-001", 1, "HIGH",
                MAIN_PATH, 2, 2, "required execution");

        ObjectNode requestWithoutExecution = resultBody(task.getCommitSha(),
                "COMPLETED", List.of(finding));
        JsonNode missing = postRawResult(task, requestWithoutExecution, 422);
        assertTrue(missing.get("error").asText()
                .contains("rule_execution is required"));

        ObjectNode wrongSnapshot = executionPayload(snapshotId + 1,
                "COMPLETE", List.of(record("E2E-REQ-001", 1, "CHECKED",
                        null, 1, 3)), List.of());
        JsonNode mismatch = postResult(task, "COMPLETED", List.of(finding),
                wrongSnapshot, 422);
        assertTrue(mismatch.get("error").asText()
                .contains("does not match the task"));

        ObjectNode unavailable = executionPayload(snapshotId, "UNAVAILABLE",
                List.of(), List.of());
        JsonNode unavailableError = postResult(task, "DEGRADED",
                List.of(finding), unavailable, 422);
        assertTrue(unavailableError.get("error").asText()
                .contains("UNAVAILABLE"));

        ObjectNode valid = executionPayload(snapshotId, "COMPLETE",
                List.of(record("E2E-REQ-001", 1, "CHECKED", null, 1, 3)),
                List.of());
        postResult(task, "COMPLETED", List.of(finding), valid, 202);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private ReviewTask newTask() {
        String sha = String.format("e2e%037d", TASK_SHAS.getAndIncrement());
        return reviewTaskService.createTask(OWNER, REPO, 42, sha);
    }

    private Fixture singleRuleFixture(String ruleKey, String severity)
            throws Exception {
        long definitionId = createRule(ruleKey, severity,
                ruleKey + " title", ruleKey + " description");
        long setId = createRuleSet("e2e-" + ruleKey.toLowerCase(),
                "PROJECT");
        replaceItems(setId, 0, List.of(
                ruleSetItem(definitionId, ruleKey, null)));
        bind(setId, 100);
        return new Fixture(definitionId, setId);
    }

    private long createRule(String ruleKey, String severity, String title,
                            String description) throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("rule_key", ruleKey);
        body.put("category", "SECURITY");
        body.put("severity", severity);
        ArrayNode languages = body.putArray("languages");
        languages.add("JAVA");
        body.putArray("path_globs");
        body.put("detection_type", "PROMPT");
        body.put("title", title);
        body.put("description", description);
        body.put("instruction", "Check the code carefully.");
        body.putArray("references").add("PROJECT-SEC-3");
        JsonNode response = postJson("/api/rules", RULES_TOKEN, body, 201);
        assertEquals(1, response.get("version").asInt());
        return response.get("id").asLong();
    }

    private JsonNode appendRuleVersion(String ruleKey, String title,
                                       String description, String severity,
                                       int expectedLatestVersion,
                                       int expectedStatus) throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("rule_key", ruleKey);
        body.put("category", "SECURITY");
        body.put("severity", severity);
        body.putArray("languages").add("JAVA");
        body.putArray("path_globs");
        body.put("detection_type", "PROMPT");
        body.put("title", title);
        body.put("description", description);
        body.put("instruction", "Check the code carefully.");
        body.putArray("references").add("PROJECT-SEC-3");
        body.put("expected_latest_version", expectedLatestVersion);
        return postJson("/api/rules/{ruleKey}/versions", RULES_TOKEN, body,
                expectedStatus, ruleKey);
    }

    private long createRuleSet(String name, String scope) throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("name", name);
        body.put("scope", scope);
        body.put("description", "e2e rule set");
        JsonNode response = postJson("/api/rule-sets", RULES_TOKEN, body,
                201);
        return response.get("id").asLong();
    }

    private ObjectNode ruleSetItem(long definitionId, String ruleKey,
                                   String severityOverride) {
        ObjectNode item = objectMapper.createObjectNode();
        item.put("rule_key", ruleKey);
        item.put("rule_definition_id", definitionId);
        if (severityOverride == null) {
            item.putNull("severity_override");
        } else {
            item.put("severity_override", severityOverride);
        }
        item.put("enabled", true);
        return item;
    }

    private void replaceItems(long setId, int expectedRevision,
                              List<ObjectNode> items) throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("expected_revision", expectedRevision);
        ArrayNode array = body.putArray("items");
        items.forEach(array::add);
        putJson("/api/rule-sets/{id}/items", RULES_TOKEN, body, 200,
                setId);
    }

    private void bind(long setId, int priority) throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("priority", priority);
        body.put("enabled", true);
        putJson("/api/repositories/{owner}/{repo}/rule-sets/{id}",
                RULES_TOKEN, body, 200, OWNER, REPO, setId);
    }

    private ObjectNode customFinding(String ruleKey, Integer ruleVersion,
                                     String severity, String path,
                                     int startLine, int endLine,
                                     String title) {
        ObjectNode finding = finding("SECURITY", severity, ruleKey, title,
                path, startLine, endLine);
        finding.put("rule_source", "CUSTOM");
        if (ruleVersion != null) {
            finding.put("rule_version", ruleVersion);
        }
        return finding;
    }

    private ObjectNode aiFinding(String ruleId, String path, int startLine,
                                 int endLine, String title) {
        return finding("BUG", "MEDIUM", ruleId, title, path, startLine,
                endLine);
    }

    private ObjectNode finding(String category, String severity,
                               String ruleId, String title, String path,
                               int startLine, int endLine) {
        ObjectNode finding = objectMapper.createObjectNode();
        finding.put("category", category);
        finding.put("severity", severity);
        finding.put("confidence", 0.9);
        finding.put("rule_id", ruleId);
        finding.put("title", title);
        finding.put("file_path", path);
        finding.put("start_line", startLine);
        finding.put("end_line", endLine);
        finding.put("description", title + " description");
        finding.put("reason", title + " reason");
        finding.put("suggestion", title + " suggestion");
        finding.putArray("references").add("CWE-89");
        return finding;
    }

    private ObjectNode zeroExecution(long snapshotId) {
        return executionPayload(snapshotId, "COMPLETE",
                List.of(record("E2E-ATTR-001", 1, "CHECKED", null, 0, 1)),
                List.of());
    }

    private ObjectNode executionPayload(long snapshotId, String status,
                                        List<ObjectNode> records,
                                        List<ObjectNode> excluded) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("schema_version", 1);
        payload.put("snapshot_id", snapshotId);
        payload.put("status", status);

        int checked = 0;
        int skipped = 0;
        int failed = 0;
        int budgetExcluded = 0;
        for (ObjectNode record : records) {
            switch (record.get("status").asText()) {
                case "CHECKED" -> checked++;
                case "SKIPPED" -> skipped++;
                case "FAILED" -> failed++;
                case "BUDGET_EXCLUDED" -> budgetExcluded++;
                default -> throw new IllegalArgumentException(
                        "unsupported record status");
            }
        }
        ObjectNode totals = payload.putObject("totals");
        totals.put("checked_count", checked);
        totals.put("skipped_count", skipped);
        totals.put("failed_count", failed);
        totals.put("budget_excluded_count", budgetExcluded);

        ArrayNode excludedArray = payload.putArray("excluded");
        excluded.forEach(excludedArray::add);
        ArrayNode recordsArray = payload.putArray("records");
        records.forEach(recordsArray::add);
        return payload;
    }

    private ObjectNode record(String ruleKey, int ruleVersion, String status,
                              String reason, int findingCount,
                              int durationMs) {
        ObjectNode record = objectMapper.createObjectNode();
        record.put("rule_key", ruleKey);
        record.put("rule_version", ruleVersion);
        record.put("status", status);
        if (reason == null) {
            record.putNull("reason");
        } else {
            record.put("reason", reason);
        }
        record.put("finding_count", findingCount);
        record.put("duration_ms", durationMs);
        return record;
    }

    private ObjectNode exclusion(String ruleKey, int ruleVersion,
                                 long sourceRuleSetId, String reason) {
        ObjectNode exclusion = objectMapper.createObjectNode();
        exclusion.put("rule_key", ruleKey);
        exclusion.put("rule_version", ruleVersion);
        exclusion.put("source_rule_set_id", sourceRuleSetId);
        exclusion.put("reason", reason);
        return exclusion;
    }

    private ObjectNode resultBody(String commitSha, String status,
                                  List<ObjectNode> findings) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("commit_sha", commitSha);
        body.put("status", status);
        ArrayNode array = body.putArray("findings");
        findings.forEach(array::add);
        return body;
    }

    private JsonNode postResult(ReviewTask task, String status,
                                List<ObjectNode> findings,
                                ObjectNode execution, int expectedStatus)
            throws Exception {
        ObjectNode body = resultBody(task.getCommitSha(), status, findings);
        if (execution != null) {
            body.set("rule_execution", execution);
        }
        return postRawResult(task, body, expectedStatus);
    }

    private JsonNode postRawResult(ReviewTask task, ObjectNode body,
                                   int expectedStatus) throws Exception {
        MvcResult result = mockMvc.perform(post(
                        "/api/tasks/{taskId}/result", task.getId())
                        .header(TOKEN_HEADER, RESULT_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().is(expectedStatus))
                .andReturn();
        return readJson(result);
    }

    private JsonNode postJson(String url, String token, Object body,
                              int expectedStatus, Object... uriVars)
            throws Exception {
        MvcResult result = mockMvc.perform(post(url, uriVars)
                        .header(TOKEN_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().is(expectedStatus))
                .andReturn();
        return readJson(result);
    }

    private JsonNode putJson(String url, String token, Object body,
                             int expectedStatus, Object... uriVars)
            throws Exception {
        MvcResult result = mockMvc.perform(put(url, uriVars)
                        .header(TOKEN_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().is(expectedStatus))
                .andReturn();
        return readJson(result);
    }

    private JsonNode getJson(String url, String token, Object... uriVars)
            throws Exception {
        MvcResult result = mockMvc.perform(get(url, uriVars)
                        .header(TOKEN_HEADER, token))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(result);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        String content = result.getResponse().getContentAsString();
        return content == null || content.isBlank()
                ? null
                : objectMapper.readTree(content);
    }

    private static JsonNode snapshotItemByKey(JsonNode items,
                                              String ruleKey) {
        for (JsonNode item : items) {
            if (ruleKey.equals(item.get("rule_key").asText())) {
                return item;
            }
        }
        throw new AssertionError("snapshot rule item not found: " + ruleKey);
    }

    private static JsonNode snapshotExclusionByKey(JsonNode exclusions,
                                                   String ruleKey) {
        for (JsonNode exclusion : exclusions) {
            if (ruleKey.equals(exclusion.get("rule_key").asText())) {
                return exclusion;
            }
        }
        throw new AssertionError(
                "snapshot rule exclusion not found: " + ruleKey);
    }

    private static JsonNode previewItemByKey(JsonNode items,
                                             String ruleKey) {
        for (JsonNode item : items) {
            if (ruleKey.equals(item.get("ruleKey").asText())) {
                return item;
            }
        }
        throw new AssertionError("preview rule item not found: " + ruleKey);
    }

    private static JsonNode executionRecordByKey(JsonNode records,
                                                 String ruleKey) {
        for (JsonNode record : records) {
            if (ruleKey.equals(record.get("ruleKey").asText())) {
                return record;
            }
        }
        throw new AssertionError("execution record not found: " + ruleKey);
    }

    private record Fixture(long definitionId, long setId) {
    }
}
