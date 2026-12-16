package cn.codesentinel.task;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.config.ReviewTaskProperties;
import cn.codesentinel.gitrepo.RepositoryResolver;
import cn.codesentinel.gitrepo.TrackedRepository;
import cn.codesentinel.rule.RuleSnapshotService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewTaskServiceTest {

    private static final int MAX_RETRIES = 3;
    private static final ReviewRulesProperties RULES_DISABLED =
            new ReviewRulesProperties(false, "token", 0, 0, 0, 0, 0, 0, 0, 0,
                    new ReviewRulesProperties.PatternSettings(false));
    private static final ReviewRulesProperties RULES_ENABLED =
            new ReviewRulesProperties(true, "token", 0, 0, 0, 0, 0, 0, 0, 0,
                    new ReviewRulesProperties.PatternSettings(false));

    @Mock
    private ReviewTaskRepository repository;

    @Mock
    private ReviewTaskOutboxRepository outboxRepository;

    @Mock
    private ReviewTaskProperties properties;

    @Mock
    private RepositoryResolver repositoryResolver;

    @Mock
    private RuleSnapshotService snapshotService;

    @Mock
    private TransactionTemplate transactionTemplate;

    private ReviewTaskService service;

    @BeforeEach
    void setUp() {
        lenient().when(transactionTemplate.execute(any())).thenAnswer(
                invocation -> {
                    TransactionCallback<?> callback = invocation.getArgument(0);
                    return callback.doInTransaction(null);
                });
        service = new ReviewTaskService(repository, properties,
                outboxRepository, repositoryResolver, snapshotService,
                RULES_DISABLED, new ObjectMapper(), transactionTemplate);
    }

    @Test
    void shouldCreateTask() {
        when(repository.findByOwnerAndRepoAndPrNumberAndCommitSha(
                "owner", "repo", 1, "abc123")).thenReturn(null);
        ReviewTask task = task(1L, "owner", "repo", 1, "abc123");
        when(repository.saveAndFlush(any(ReviewTask.class))).thenReturn(task);

        ReviewTask result = service.createTask("owner", "repo", 1, "abc123");

        assertNotNull(result);
        assertEquals("owner", result.getOwner());
        assertEquals("repo", result.getRepo());
        assertEquals(1, result.getPrNumber());
        assertEquals("abc123", result.getCommitSha());
        assertEquals(TaskStatus.PENDING, result.getStatus());
        assertEquals(0, result.getRetryCount());
        verify(repository).saveAndFlush(any(ReviewTask.class));
    }

    @Test
    void shouldFreezeDisabledRulesFlagAtCreation() {
        when(repository.findByOwnerAndRepoAndPrNumberAndCommitSha(
                "owner", "repo", 1, "abc123")).thenReturn(null);
        when(repository.saveAndFlush(any(ReviewTask.class)))
                .thenReturn(task(1L, "owner", "repo", 1, "abc123"));

        service.createTask("owner", "repo", 1, "abc123");

        org.mockito.ArgumentCaptor<ReviewTask> captor =
                org.mockito.ArgumentCaptor.forClass(ReviewTask.class);
        verify(repository).saveAndFlush(captor.capture());
        assertFalse(captor.getValue().isRulesEnabledAtCreation());
        verify(snapshotService, never()).createSnapshot(
                any(ReviewTask.class), any(TrackedRepository.class));
    }

    @Test
    void shouldFreezeEnabledRulesFlagAtCreation() {
        when(repository.findByOwnerAndRepoAndPrNumberAndCommitSha(
                "owner", "repo", 1, "abc123")).thenReturn(null);
        when(repository.saveAndFlush(any(ReviewTask.class)))
                .thenReturn(task(1L, "owner", "repo", 1, "abc123"));
        when(repositoryResolver.resolve("owner", "repo"))
                .thenReturn(new TrackedRepository("owner", "repo"));
        ReviewTaskService enabledService = new ReviewTaskService(repository,
                properties, outboxRepository, repositoryResolver,
                snapshotService, RULES_ENABLED, new ObjectMapper(),
                transactionTemplate);

        enabledService.createTask("owner", "repo", 1, "abc123");

        org.mockito.ArgumentCaptor<ReviewTask> captor =
                org.mockito.ArgumentCaptor.forClass(ReviewTask.class);
        verify(repository).saveAndFlush(captor.capture());
        assertTrue(captor.getValue().isRulesEnabledAtCreation());
        verify(snapshotService).createSnapshot(
                any(ReviewTask.class), any(TrackedRepository.class));
    }

    @Test
    void shouldNotRefreezeRulesFlagOfExistingTask() {
        ReviewTask existing = task(9L, "owner", "repo", 1, "abc123");
        when(repository.findByOwnerAndRepoAndPrNumberAndCommitSha(
                "owner", "repo", 1, "abc123")).thenReturn(existing);
        ReviewTaskService enabledService = new ReviewTaskService(repository,
                properties, outboxRepository, repositoryResolver,
                snapshotService, RULES_ENABLED, new ObjectMapper(),
                transactionTemplate);

        ReviewTask result = enabledService.createTask("owner", "repo", 1,
                "abc123");

        assertSame(existing, result);
        assertFalse(result.isRulesEnabledAtCreation());
        verify(repository, never()).saveAndFlush(any(ReviewTask.class));
    }

    @Test
    void shouldWriteOutboxRowInTaskTransaction() {
        when(repository.findByOwnerAndRepoAndPrNumberAndCommitSha(
                "owner", "repo", 1, "abc123")).thenReturn(null);
        ReviewTask task = task(7L, "owner", "repo", 1, "abc123");
        when(repository.saveAndFlush(any(ReviewTask.class))).thenReturn(task);

        service.createTask("owner", "repo", 1, "abc123");

        verify(outboxRepository).saveAndFlush(any(ReviewTaskOutbox.class));
    }

    @Test
    void shouldNotResolveRulesWhenRulesAreDisabled() {
        when(repository.findByOwnerAndRepoAndPrNumberAndCommitSha(
                "owner", "repo", 1, "abc123")).thenReturn(null);
        ReviewTask task = task(1L, "owner", "repo", 1, "abc123");
        when(repository.saveAndFlush(any(ReviewTask.class))).thenReturn(task);

        service.createTask("owner", "repo", 1, "abc123");

        verify(repositoryResolver, never()).resolve(any(), any());
        verify(snapshotService, never()).createSnapshot(any(), any());
    }

    @Test
    void shouldResolveRulesWhenRulesAreEnabled() {
        service = new ReviewTaskService(repository, properties,
                outboxRepository, repositoryResolver, snapshotService,
                RULES_ENABLED, new ObjectMapper(), transactionTemplate);
        when(repository.findByOwnerAndRepoAndPrNumberAndCommitSha(
                "owner", "repo", 1, "abc123")).thenReturn(null);
        ReviewTask task = task(1L, "owner", "repo", 1, "abc123");
        when(repository.saveAndFlush(any(ReviewTask.class))).thenReturn(task);
        TrackedRepository tracked = new TrackedRepository("owner", "repo");
        ReflectionTestUtils.setField(tracked, "id", 42L);
        when(repositoryResolver.resolve("owner", "repo")).thenReturn(tracked);

        service.createTask("owner", "repo", 1, "abc123");

        verify(repositoryResolver).resolve("owner", "repo");
        verify(snapshotService).createSnapshot(task, tracked);
    }

    @Test
    void shouldReturnExistingTaskAndEnsureOutbox() {
        ReviewTask existing = task(5L, "owner", "repo", 1, "abc123");
        when(repository.findByOwnerAndRepoAndPrNumberAndCommitSha(
                "owner", "repo", 1, "abc123")).thenReturn(existing);
        when(outboxRepository.findByTaskId(5L)).thenReturn(Optional.empty());

        ReviewTask result = service.createTask("owner", "repo", 1, "abc123");

        assertEquals(5L, result.getId());
        verify(repository, never()).saveAndFlush(any(ReviewTask.class));
        verify(outboxRepository).saveAndFlush(any(ReviewTaskOutbox.class));
    }

    @Test
    void shouldNotTouchRulesOrOutboxForExistingTaskWithOutbox() {
        ReviewTask existing = task(5L, "owner", "repo", 1, "abc123");
        when(repository.findByOwnerAndRepoAndPrNumberAndCommitSha(
                "owner", "repo", 1, "abc123")).thenReturn(existing);
        when(outboxRepository.findByTaskId(5L))
                .thenReturn(Optional.of(new ReviewTaskOutbox(5L, "{}")));

        ReviewTask result = service.createTask("owner", "repo", 1, "abc123");

        assertEquals(5L, result.getId());
        verify(repository, never()).saveAndFlush(any(ReviewTask.class));
        verify(snapshotService, never()).createSnapshot(any(), any());
        verify(outboxRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldCreateNewTaskForDifferentCommitSha() {
        when(repository.findByOwnerAndRepoAndPrNumberAndCommitSha(
                "owner", "repo", 1, "newSha")).thenReturn(null);
        ReviewTask task = task(2L, "owner", "repo", 1, "newSha");
        when(repository.saveAndFlush(any(ReviewTask.class))).thenReturn(task);

        ReviewTask result = service.createTask("owner", "repo", 1, "newSha");

        assertEquals("newSha", result.getCommitSha());
        verify(repository).saveAndFlush(any(ReviewTask.class));
    }

    @Test
    void shouldCreateNewTaskForDifferentRepo() {
        when(repository.findByOwnerAndRepoAndPrNumberAndCommitSha(
                "owner", "other-repo", 1, "abc123")).thenReturn(null);
        ReviewTask task = task(3L, "owner", "other-repo", 1, "abc123");
        when(repository.saveAndFlush(any(ReviewTask.class))).thenReturn(task);

        ReviewTask result = service.createTask("owner", "other-repo", 1,
                "abc123");

        assertEquals("other-repo", result.getRepo());
        verify(repository).saveAndFlush(any(ReviewTask.class));
    }

    @Test
    void shouldReportFailureAndRetry() {
        when(properties.maxRetries()).thenReturn(MAX_RETRIES);
        ReviewTask task = new ReviewTask("owner", "repo", 1, "abc123");
        task.setRetryCount(1);
        when(repository.findById(1L)).thenReturn(Optional.of(task));
        when(repository.save(any(ReviewTask.class))).thenReturn(task);

        TaskFailureResponse response = service.reportFailure(1L, "Handler error");

        assertTrue(response.retry());
        assertEquals(2, response.retryCount());
        assertEquals(TaskStatus.PENDING.name(), response.status());
        assertEquals(2, task.getRetryCount());
        assertEquals(TaskStatus.PENDING, task.getStatus());
        verify(repository).save(task);
    }

    @Test
    void shouldReportFailureAndExhaustRetries() {
        when(properties.maxRetries()).thenReturn(MAX_RETRIES);
        ReviewTask task = new ReviewTask("owner", "repo", 1, "abc123");
        task.setRetryCount(3);
        when(repository.findById(1L)).thenReturn(Optional.of(task));
        when(repository.save(any(ReviewTask.class))).thenReturn(task);

        TaskFailureResponse response = service.reportFailure(1L, "Fatal error");

        assertFalse(response.retry());
        assertEquals(3, response.retryCount());
        assertEquals(TaskStatus.FAILED.name(), response.status());
        assertEquals(TaskStatus.FAILED, task.getStatus());
        assertEquals("Fatal error", task.getErrorMessage());
        verify(repository).save(task);
    }

    @Test
    void shouldNotRetryCompletedTask() {
        ReviewTask task = new ReviewTask("owner", "repo", 1, "abc123");
        when(repository.findById(1L)).thenReturn(Optional.of(task));
        when(repository.save(any(ReviewTask.class))).thenReturn(task);

        service.updateStatus(1L, TaskStatus.COMPLETED);

        assertEquals(TaskStatus.COMPLETED, task.getStatus());
    }

    @Test
    void shouldGetTaskById() {
        ReviewTask task = new ReviewTask("owner", "repo", 1, "abc123");
        when(repository.findById(1L)).thenReturn(Optional.of(task));

        ReviewTask result = service.getTaskById(1L);

        assertNotNull(result);
        assertEquals("owner", result.getOwner());
    }

    @Test
    void shouldThrowExceptionWhenTaskNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(TaskNotFoundException.class,
                () -> service.getTaskById(99L));
    }

    @Test
    void shouldUpdateStatus() {
        ReviewTask task = new ReviewTask("owner", "repo", 1, "abc123");
        when(repository.findById(1L)).thenReturn(Optional.of(task));
        when(repository.save(any(ReviewTask.class))).thenReturn(task);

        ReviewTask result = service.updateStatus(1L, TaskStatus.RUNNING);

        assertEquals(TaskStatus.RUNNING, result.getStatus());
    }

    @Test
    void shouldMarkFailed() {
        ReviewTask task = new ReviewTask("owner", "repo", 1, "abc123");
        when(repository.findById(1L)).thenReturn(Optional.of(task));
        when(repository.save(any(ReviewTask.class))).thenReturn(task);

        ReviewTask result = service.markFailed(1L, "Connection timeout");

        assertEquals(TaskStatus.FAILED, result.getStatus());
        assertEquals("Connection timeout", result.getErrorMessage());
    }

    private static ReviewTask task(long id, String owner, String repo,
                                   int prNumber, String commitSha) {
        ReviewTask task = new ReviewTask(owner, repo, prNumber, commitSha);
        ReflectionTestUtils.setField(task, "id", id);
        return task;
    }
}
