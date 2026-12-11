package cn.codesentinel.rule;

import cn.codesentinel.gitrepo.TrackedRepository;
import cn.codesentinel.gitrepo.TrackedRepositoryRepository;
import cn.codesentinel.persistence.UniqueKeyViolationClassifier;
import cn.codesentinel.review.ReviewHistoryMySqlTestBase;
import cn.codesentinel.rule.dto.RuleExecutionPayload;
import cn.codesentinel.rule.dto.RuleExecutionResponse;
import cn.codesentinel.task.OutboxStatus;
import cn.codesentinel.task.PublishStatus;
import cn.codesentinel.task.ReviewReport;
import cn.codesentinel.task.ReviewReportRepository;
import cn.codesentinel.task.ReviewTask;
import cn.codesentinel.task.ReviewTaskOutbox;
import cn.codesentinel.task.ReviewTaskOutboxRepository;
import cn.codesentinel.task.ReviewTaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real-MySQL integration tests of the Phase 12.2 custom-rule schema and
 * the snapshot/execution/outbox persistence paths (REV 3 §8 / §12 / §16).
 * The shared container and init scripts come from
 * {@link ReviewHistoryMySqlTestBase}: baseline tables first, then
 * {@code custom_rules.sql} and the single-run ALTERs.
 */
@Import({RuleResolutionService.class, RuleSnapshotService.class,
        RuleExecutionService.class, RuleFindingValidator.class})
class RuleMySqlIT extends ReviewHistoryMySqlTestBase {

    private static final String OWNER = "rule-it-owner";
    private static final String REPO = "rule-it-repo";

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
    @Autowired
    private ReviewTaskRepository taskRepository;
    @Autowired
    private ReviewTaskOutboxRepository outboxRepository;
    @Autowired
    private ReviewReportRepository reportRepository;
    @Autowired
    private RuleSnapshotService snapshotService;
    @Autowired
    private RuleExecutionService executionService;

    @BeforeEach
    void resetRuleTables() {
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
    }

    @Test
    void shouldRejectDuplicateRuleKeyVersion() {
        definitionRepository.saveAndFlush(definition("PROJ-AUTH-001", 1));

        DataIntegrityViolationException error = assertThrows(
                DataIntegrityViolationException.class,
                () -> definitionRepository.saveAndFlush(
                        definition("PROJ-AUTH-001", 1)));

        assertMySqlUniqueViolation(error);
        assertEquals(1, definitionRepository.count());
    }

    @Test
    void shouldRejectDuplicateSetItemAndBinding() {
        RuleSet ruleSet = ruleSetRepository.saveAndFlush(new RuleSet(
                "backend", RuleScope.PROJECT, null, RuleSetStatus.ACTIVE));
        RuleDefinition first = definitionRepository.saveAndFlush(
                definition("PROJ-A-001", 1));
        RuleDefinition second = definitionRepository.saveAndFlush(
                definition("PROJ-B-002", 1));
        setItemRepository.saveAndFlush(new RuleSetItem(ruleSet.getId(),
                first.getId(), first.getRuleKey(), 0, null, true));

        DataIntegrityViolationException itemError = assertThrows(
                DataIntegrityViolationException.class,
                () -> setItemRepository.saveAndFlush(new RuleSetItem(
                        ruleSet.getId(), second.getId(), first.getRuleKey(), 1,
                        null, true)));
        assertMySqlUniqueViolation(itemError);

        TrackedRepository repository = trackedRepositoryRepository
                .saveAndFlush(new TrackedRepository(OWNER, REPO));
        bindingRepository.saveAndFlush(new RuleRepositoryBinding(
                repository.getId(), ruleSet.getId(), 100, true));
        DataIntegrityViolationException bindingError = assertThrows(
                DataIntegrityViolationException.class,
                () -> bindingRepository.saveAndFlush(new RuleRepositoryBinding(
                        repository.getId(), ruleSet.getId(), 200, true)));
        assertMySqlUniqueViolation(bindingError);

        DataIntegrityViolationException repositoryError = assertThrows(
                DataIntegrityViolationException.class,
                () -> trackedRepositoryRepository.saveAndFlush(
                        new TrackedRepository(OWNER, REPO)));
        assertMySqlUniqueViolation(repositoryError);
    }

    @Test
    void shouldCreateSnapshotAndLoadItBack() {
        Fixture fixture = fixture("PROJ-AUTH-001", 3, RuleSeverity.HIGH);
        ReviewTask task = task(nextTaskId());

        RuleSnapshot snapshot = snapshotService.createSnapshot(task,
                fixture.repository());

        assertNotNull(snapshot.getId());
        assertEquals("READY", snapshot.getStatus().name());
        assertEquals(1, snapshot.getRuleCount());
        RulePayload payload = snapshotService.loadForPrContext(task.getId(),
                OWNER, REPO);
        assertEquals("READY", payload.status());
        assertNull(payload.reason());
        assertEquals(snapshot.getId(), payload.snapshotId());
        assertEquals(1, payload.items().size());
        assertEquals("PROJ-AUTH-001", payload.items().get(0).ruleKey());
        RuleSnapshotItem item = snapshotService.findItem(task.getId(),
                "PROJ-AUTH-001");
        assertNotNull(item);
        assertEquals(3, item.getRuleVersion());

        DataIntegrityViolationException error = assertThrows(
                DataIntegrityViolationException.class,
                () -> snapshotService.createSnapshot(task, fixture.repository()));
        assertMySqlUniqueViolation(error);
    }

    @Test
    void shouldResolveActiveAndDeprecatedDefinitionsIntoSnapshot() {
        TrackedRepository repository = trackedRepositoryRepository
                .saveAndFlush(new TrackedRepository(OWNER, REPO));
        RuleDefinition active = definitionRepository.saveAndFlush(
                definition("PROJ-ACTIVE-001", 1));
        RuleDefinition deprecated = definition("PROJ-DEPRECATED-001", 2);
        deprecated.setStatus(RuleStatus.DEPRECATED);
        deprecated = definitionRepository.saveAndFlush(deprecated);
        RuleSet ruleSet = ruleSetRepository.saveAndFlush(new RuleSet(
                "status-resolution", RuleScope.PROJECT, null,
                RuleSetStatus.ACTIVE));
        setItemRepository.saveAndFlush(new RuleSetItem(ruleSet.getId(),
                active.getId(), active.getRuleKey(), 0, null, true));
        setItemRepository.saveAndFlush(new RuleSetItem(ruleSet.getId(),
                deprecated.getId(), deprecated.getRuleKey(), 1,
                RuleSeverity.CRITICAL, true));
        bindingRepository.saveAndFlush(new RuleRepositoryBinding(
                repository.getId(), ruleSet.getId(), 100, true));

        ReviewTask task = task(nextTaskId());
        RuleSnapshot snapshot = snapshotService.createSnapshot(task,
                repository);

        assertEquals(RuleSnapshotStatus.READY, snapshot.getStatus());
        assertEquals(2, snapshot.getRuleCount());
        assertEquals(0, snapshot.getExcludedCount());
        RulePayload payload = snapshotService.loadForPrContext(task.getId(),
                OWNER, REPO);
        assertEquals("READY", payload.status());
        assertEquals(2, payload.items().size());
        assertTrue(payload.excluded().isEmpty());

        RulePayloadItem activeItem = payload.items().stream()
                .filter(item -> item.ruleKey().equals("PROJ-ACTIVE-001"))
                .findFirst().orElseThrow();
        assertEquals(1, activeItem.ruleVersion());
        assertEquals("Controllers must authorize", activeItem.title());
        assertEquals("HIGH", activeItem.severity());
        RulePayloadItem deprecatedItem = payload.items().stream()
                .filter(item -> item.ruleKey().equals("PROJ-DEPRECATED-001"))
                .findFirst().orElseThrow();
        assertEquals(2, deprecatedItem.ruleVersion());
        assertEquals("Every handler must check.",
                deprecatedItem.description());
        assertEquals("CRITICAL", deprecatedItem.severity());

        RuleSnapshotItem deprecatedRow = snapshotService.findItem(task.getId(),
                "PROJ-DEPRECATED-001");
        assertNotNull(deprecatedRow);
        assertEquals(2, deprecatedRow.getRuleVersion());
        assertEquals("Controllers must authorize", deprecatedRow.getTitle());
    }

    @Test
    void shouldBreakSamePriorityTieByRuleSetIdDeterministically() {
        TrackedRepository repository = trackedRepositoryRepository
                .saveAndFlush(new TrackedRepository(OWNER, REPO));
        RuleDefinition shared = definitionRepository.saveAndFlush(
                definition("PROJ-AUTH-001", 1));
        RuleSet first = ruleSetRepository.saveAndFlush(new RuleSet(
                "tie-first", RuleScope.PROJECT, null, RuleSetStatus.ACTIVE));
        RuleSet second = ruleSetRepository.saveAndFlush(new RuleSet(
                "tie-second", RuleScope.PROJECT, null, RuleSetStatus.ACTIVE));
        setItemRepository.saveAndFlush(new RuleSetItem(first.getId(),
                shared.getId(), shared.getRuleKey(), 0, RuleSeverity.CRITICAL,
                true));
        setItemRepository.saveAndFlush(new RuleSetItem(second.getId(),
                shared.getId(), shared.getRuleKey(), 0, RuleSeverity.LOW,
                true));
        bindingRepository.saveAndFlush(new RuleRepositoryBinding(
                repository.getId(), first.getId(), 100, true));
        bindingRepository.saveAndFlush(new RuleRepositoryBinding(
                repository.getId(), second.getId(), 100, true));

        ReviewTask task = task(nextTaskId());
        RuleSnapshot snapshot = snapshotService.createSnapshot(task,
                repository);

        assertEquals(1, snapshot.getRuleCount());
        RuleSnapshotItem winner = snapshotService.findItem(task.getId(),
                "PROJ-AUTH-001");
        assertEquals(first.getId(), winner.getSourceRuleSetId());
        assertEquals(RuleSeverity.CRITICAL, winner.getSeverity());
        RulePayload payload = snapshotService.loadForPrContext(task.getId(),
                OWNER, REPO);
        assertEquals(1, payload.excluded().size());
        assertEquals("SHADOWED", payload.excluded().get(0).reason());
        assertEquals(first.getId(), payload.excluded().get(0)
                .sourceRuleSetId());
    }

    @Test
    void shouldFreezeShadowedAndBudgetExcludedRulesWithFullText() {
        TrackedRepository repository = trackedRepositoryRepository
                .saveAndFlush(new TrackedRepository(OWNER, REPO));
        RuleDefinition shared = definitionRepository.saveAndFlush(
                definition("PROJ-AUTH-001", 1));
        RuleSet global = ruleSetRepository.saveAndFlush(new RuleSet(
                "global-baseline", RuleScope.GLOBAL, null,
                RuleSetStatus.ACTIVE));
        RuleSet project = ruleSetRepository.saveAndFlush(new RuleSet(
                "project-overrides", RuleScope.PROJECT, null,
                RuleSetStatus.ACTIVE));
        setItemRepository.saveAndFlush(new RuleSetItem(global.getId(),
                shared.getId(), shared.getRuleKey(), 0, null, true));
        setItemRepository.saveAndFlush(new RuleSetItem(project.getId(),
                shared.getId(), shared.getRuleKey(), 0, RuleSeverity.CRITICAL,
                true));

        String description = "x".repeat(1_900);
        for (int index = 1; index <= 5; index++) {
            String ruleKey = String.format("PROJ-LONG-%03d", index);
            RuleDefinition longRule = definitionRepository.saveAndFlush(
                    longDefinition(ruleKey, description));
            setItemRepository.saveAndFlush(new RuleSetItem(project.getId(),
                    longRule.getId(), longRule.getRuleKey(), index, null,
                    true));
        }
        bindingRepository.saveAndFlush(new RuleRepositoryBinding(
                repository.getId(), project.getId(), 100, true));
        bindingRepository.saveAndFlush(new RuleRepositoryBinding(
                repository.getId(), global.getId(), 300, true));

        ReviewTask task = task(nextTaskId());
        RuleSnapshot snapshot = snapshotService.createSnapshot(task,
                repository);

        assertEquals(RuleSnapshotStatus.DEGRADED, snapshot.getStatus());
        assertEquals(5, snapshot.getRuleCount());
        assertEquals(2, snapshot.getExcludedCount());
        assertEquals(5, snapshotItemRepository.count());

        RulePayload payload = snapshotService.loadForPrContext(task.getId(),
                OWNER, REPO);
        assertEquals("DEGRADED", payload.status());
        assertEquals(5, payload.items().size());
        assertTrue(payload.excluded().stream().anyMatch(item ->
                item.ruleKey().equals("PROJ-AUTH-001")
                        && item.reason().equals("SHADOWED")
                        && item.sourceRuleSetId() == project.getId()));
        assertTrue(payload.excluded().stream().anyMatch(item ->
                item.ruleKey().equals("PROJ-LONG-005")
                        && item.reason().equals("TOTAL_TEXT_EXCEEDED")));
        assertTrue(payload.items().stream().noneMatch(item ->
                item.ruleKey().equals("PROJ-LONG-005")));

        RulePayloadItem winner = payload.items().stream()
                .filter(item -> item.ruleKey().equals("PROJ-AUTH-001"))
                .findFirst().orElseThrow();
        assertEquals("CRITICAL", winner.severity());
        RuleSnapshotItem winnerRow = snapshotService.findItem(task.getId(),
                "PROJ-AUTH-001");
        assertEquals(project.getId(), winnerRow.getSourceRuleSetId());

        RulePayloadItem includedLongRule = payload.items().stream()
                .filter(item -> item.ruleKey().equals("PROJ-LONG-001"))
                .findFirst().orElseThrow();
        assertEquals(description, includedLongRule.description());
        assertEquals(1_900, includedLongRule.description().length());
        assertTrue(payload.excluded().stream()
                .noneMatch(item -> item.reason().equals("LIMIT_EXCEEDED")));
    }

    @Test
    void shouldCreateDegradedSnapshotForInvalidStoredRule() {
        TrackedRepository repository = trackedRepositoryRepository
                .saveAndFlush(new TrackedRepository(OWNER, REPO));
        RuleDefinition invalid = definitionRepository.saveAndFlush(
                new RuleDefinition("PROJ-AUTH-001", 1, RuleCategory.SECURITY,
                        RuleSeverity.HIGH, "JAVA", "[]",
                        RuleDetectionType.PROMPT, "title", "description", null,
                        null, "[]", RuleStatus.ACTIVE));
        RuleSet ruleSet = ruleSetRepository.saveAndFlush(new RuleSet(
                "invalid-rules", RuleScope.PROJECT, null,
                RuleSetStatus.ACTIVE));
        setItemRepository.saveAndFlush(new RuleSetItem(ruleSet.getId(),
                invalid.getId(), invalid.getRuleKey(), 0, null, true));
        bindingRepository.saveAndFlush(new RuleRepositoryBinding(
                repository.getId(), ruleSet.getId(), 100, true));

        ReviewTask task = task(nextTaskId());
        RuleSnapshot snapshot = snapshotService.createSnapshot(task,
                repository);

        assertEquals(RuleSnapshotStatus.DEGRADED, snapshot.getStatus());
        assertEquals(0, snapshot.getRuleCount());
        assertEquals(1, snapshot.getExcludedCount());
        RulePayload payload = snapshotService.loadForPrContext(task.getId(),
                OWNER, REPO);
        assertEquals("DEGRADED", payload.status());
        assertEquals("INVALID_RULE", payload.excluded().get(0).reason());
        assertTrue(payload.items().isEmpty());
    }

    @Test
    void shouldPersistExecutionIdempotentlyAndExposeStatistics() {
        Fixture fixture = fixture("PROJ-AUTH-001", 1, RuleSeverity.HIGH);
        ReviewTask task = task(nextTaskId());
        RuleSnapshot snapshot = snapshotService.createSnapshot(task,
                fixture.repository());
        ReviewReport report = reportRepository.saveAndFlush(report(task.getId(),
                commitSha(task.getId()), PublishStatus.PENDING, 0, 0, null,
                null));

        RuleExecutionPayload payload = new RuleExecutionPayload(1,
                snapshot.getId(), "COMPLETE",
                new RuleExecutionPayload.Totals(1, 0, 0, 0), List.of(),
                List.of(new RuleExecutionPayload.Record("PROJ-AUTH-001", 1,
                        "CHECKED", null, 0, 12)));
        RuleExecutionService.ValidatedExecution validated =
                executionService.validate(task.getId(), payload, List.of());
        executionService.persist(task.getId(),
                new RuleExecutionService.ReviewerReportRef(report.getId()),
                validated);
        // A retry of the identical receipt is idempotent.
        executionService.persist(task.getId(),
                new RuleExecutionService.ReviewerReportRef(report.getId()),
                validated);

        assertEquals(1, executionRepository.count());
        RuleExecutionResponse response = executionService.getResponse(
                task.getId());
        assertEquals("COMPLETE", response.status());
        assertEquals(1, response.checkedCount());
        assertEquals(1, response.records().size());
        assertEquals(0, response.records().get(0).findingCount());

        ReviewReport stored = reportRepository.findByTaskId(task.getId())
                .orElseThrow();
        assertEquals(snapshot.getId(), stored.getRuleSnapshotId());
        assertEquals("COMPLETE", stored.getRuleExecutionStatus());

        assertTrue(executionService.statistics().stream().anyMatch(row ->
                row.ruleKey().equals("PROJ-AUTH-001")
                        && row.executionCount() == 1));

        RuleExecutionPayload conflicting = new RuleExecutionPayload(1,
                snapshot.getId(), "COMPLETE",
                new RuleExecutionPayload.Totals(0, 1, 0, 0), List.of(),
                List.of(new RuleExecutionPayload.Record("PROJ-AUTH-001", 1,
                        "SKIPPED", "LANGUAGE_MISMATCH", 0, 12)));
        RuleExecutionService.ValidatedExecution conflict =
                executionService.validate(task.getId(), conflicting, List.of());
        assertEquals(409, assertThrows(
                cn.codesentinel.task.ReviewResultRejectedException.class,
                () -> executionService.persist(task.getId(),
                        new RuleExecutionService.ReviewerReportRef(
                                report.getId()), conflict)).getStatus());
    }

    @Test
    void shouldEnforceTaskIdentityUniqueKey() {
        ReviewTask original = new ReviewTask("it-owner", "phase10-6-2", 900001,
                commitSha(nextTaskId()));
        taskRepository.saveAndFlush(original);
        ReviewTask duplicate = new ReviewTask(original.getOwner(),
                original.getRepo(), original.getPrNumber(),
                original.getCommitSha());

        DataIntegrityViolationException error = assertThrows(
                DataIntegrityViolationException.class,
                () -> taskRepository.saveAndFlush(duplicate));
        assertMySqlUniqueViolation(error);
    }

    @Test
    void shouldClaimFailPublishAndRecoverOutboxRows() {
        ReviewTaskOutbox row = outboxRepository.saveAndFlush(
                new ReviewTaskOutbox(1_234L, "{\"taskId\":1234}"));
        LocalDateTime now = LocalDateTime.now();

        assertEquals(1, outboxRepository.claim(row.getId(), now,
                OutboxStatus.PUBLISHING, OutboxStatus.PENDING));
        ReviewTaskOutbox claimed = outboxRepository.findById(row.getId())
                .orElseThrow();
        assertEquals(OutboxStatus.PUBLISHING, claimed.getStatus());
        assertNotNull(claimed.getClaimedAt());
        assertEquals(0, outboxRepository.claim(row.getId(), now,
                OutboxStatus.PUBLISHING, OutboxStatus.PENDING));

        assertEquals(1, outboxRepository.markFailed(row.getId(),
                "RuntimeException", OutboxStatus.PENDING,
                OutboxStatus.PUBLISHING));
        ReviewTaskOutbox failed = outboxRepository.findById(row.getId())
                .orElseThrow();
        assertEquals(OutboxStatus.PENDING, failed.getStatus());
        assertEquals(1, failed.getAttempts());
        assertEquals("RuntimeException", failed.getLastError());
        assertNull(failed.getClaimedAt());

        assertEquals(1, outboxRepository.claim(row.getId(), now,
                OutboxStatus.PUBLISHING, OutboxStatus.PENDING));
        assertEquals(1, outboxRepository.markPublished(row.getId(),
                LocalDateTime.now(), OutboxStatus.PUBLISHED,
                OutboxStatus.PUBLISHING));
        ReviewTaskOutbox published = outboxRepository.findById(row.getId())
                .orElseThrow();
        assertEquals(OutboxStatus.PUBLISHED, published.getStatus());
        assertNotNull(published.getPublishedAt());
        assertNull(published.getClaimedAt());
        assertNull(published.getLastError());
        assertEquals(0, outboxRepository.markFailed(row.getId(), "late",
                OutboxStatus.PENDING, OutboxStatus.PUBLISHING));

        ReviewTaskOutbox stale = outboxRepository.saveAndFlush(
                new ReviewTaskOutbox(5_678L, "{}"));
        outboxRepository.claim(stale.getId(), LocalDateTime.now().minusHours(1),
                OutboxStatus.PUBLISHING, OutboxStatus.PENDING);
        assertEquals(1, outboxRepository.recoverStaleClaims(
                LocalDateTime.now().minusMinutes(30), OutboxStatus.PENDING,
                OutboxStatus.PUBLISHING));
        assertEquals(OutboxStatus.PENDING,
                outboxRepository.findById(stale.getId()).orElseThrow()
                        .getStatus());

        DataIntegrityViolationException error = assertThrows(
                DataIntegrityViolationException.class,
                () -> outboxRepository.saveAndFlush(new ReviewTaskOutbox(
                        1_234L, "{}")));
        assertMySqlUniqueViolation(error);
    }

    private Fixture fixture(String ruleKey, int version, RuleSeverity severity) {
        TrackedRepository repository = trackedRepositoryRepository
                .saveAndFlush(new TrackedRepository(OWNER, REPO));
        RuleDefinition definition = definitionRepository.saveAndFlush(
                definition(ruleKey, version));
        RuleSet ruleSet = ruleSetRepository.saveAndFlush(new RuleSet(
                "backend", RuleScope.PROJECT, null, RuleSetStatus.ACTIVE));
        setItemRepository.saveAndFlush(new RuleSetItem(ruleSet.getId(),
                definition.getId(), definition.getRuleKey(), 0, null, true));
        bindingRepository.saveAndFlush(new RuleRepositoryBinding(
                repository.getId(), ruleSet.getId(),
                ruleSet.getScope().defaultPriority(), true));
        return new Fixture(repository);
    }

    private static RuleDefinition definition(String ruleKey, int version) {
        return new RuleDefinition(ruleKey, version, RuleCategory.SECURITY,
                RuleSeverity.HIGH, "JAVA", "[\"**/*Controller.java\"]",
                RuleDetectionType.PROMPT, "Controllers must authorize",
                "Every handler must check.", "Flag missing checks.", null,
                "[\"PROJECT-SEC-3\"]", RuleStatus.ACTIVE);
    }

    private static RuleDefinition longDefinition(String ruleKey,
                                                  String description) {
        return new RuleDefinition(ruleKey, 1, RuleCategory.QUALITY,
                RuleSeverity.MEDIUM, "JAVA", "[]",
                RuleDetectionType.PROMPT, "Long rule", description,
                "instruction", null, "[]", RuleStatus.ACTIVE);
    }

    private static void assertMySqlUniqueViolation(
            DataIntegrityViolationException error) {
        Throwable cause = error.getMostSpecificCause();
        assertTrue(cause instanceof SQLException, cause.toString());
        SQLException sqlError = (SQLException) cause;
        assertEquals(1062, sqlError.getErrorCode());
        assertEquals("23000", sqlError.getSQLState());
        assertTrue(UniqueKeyViolationClassifier.isUniqueKeyViolation(error));
    }

    private record Fixture(TrackedRepository repository) {
    }
}
