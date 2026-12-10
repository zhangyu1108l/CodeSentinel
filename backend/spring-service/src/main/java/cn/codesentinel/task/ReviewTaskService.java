package cn.codesentinel.task;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.config.ReviewTaskProperties;
import cn.codesentinel.gitrepo.RepositoryResolver;
import cn.codesentinel.gitrepo.TrackedRepository;
import cn.codesentinel.persistence.UniqueKeyViolationClassifier;
import cn.codesentinel.rule.RuleSnapshotService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Review task lifecycle (Phase 4, extended in Phase 12.2).
 *
 * <p>Task creation is atomic: {@code review_task}, the optional rule
 * snapshot and the transactional outbox row are written in one database
 * transaction. Redis publication is performed later by
 * {@link ReviewTaskOutboxRelay}, never inside the webhook request
 * transaction. A concurrent duplicate webhook is recovered by re-reading
 * the existing task after a verified unique-key violation; an existing
 * task reuses its frozen snapshot and never re-resolves current rules.
 *
 * <p>The rules feature is off by default. When
 * {@code review.rules.enabled=false} the repository registry and snapshot
 * are not touched at all, preserving the pre-12.2 behaviour apart from
 * the outbox transport change.
 */
@Service
public class ReviewTaskService {

    private static final Logger log =
            LoggerFactory.getLogger(ReviewTaskService.class);

    private final ReviewTaskRepository repository;
    private final ReviewTaskProperties properties;
    private final ReviewTaskOutboxRepository outboxRepository;
    private final RepositoryResolver repositoryResolver;
    private final RuleSnapshotService snapshotService;
    private final ReviewRulesProperties rulesProperties;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public ReviewTaskService(ReviewTaskRepository repository,
                             ReviewTaskProperties properties,
                             ReviewTaskOutboxRepository outboxRepository,
                             RepositoryResolver repositoryResolver,
                             RuleSnapshotService snapshotService,
                             ReviewRulesProperties rulesProperties,
                             ObjectMapper objectMapper,
                             TransactionTemplate transactionTemplate) {
        this.repository = repository;
        this.properties = properties;
        this.outboxRepository = outboxRepository;
        this.repositoryResolver = repositoryResolver;
        this.snapshotService = snapshotService;
        this.rulesProperties = rulesProperties;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
    }

    public ReviewTask createTask(String owner, String repo, int prNumber,
                                 String commitSha) {
        try {
            return transactionTemplate.execute(status ->
                    createInTransaction(owner, repo, prNumber, commitSha));
        } catch (RuntimeException error) {
            if (!UniqueKeyViolationClassifier.isUniqueKeyViolation(error)) {
                throw error;
            }
            log.info("Concurrent task creation detected for {}/{}#{}@{}",
                    owner, repo, prNumber, commitSha);
            return transactionTemplate.execute(status ->
                    recoverExisting(owner, repo, prNumber, commitSha, error));
        }
    }

    private ReviewTask createInTransaction(String owner, String repo,
                                           int prNumber, String commitSha) {
        ReviewTask existing = repository
                .findByOwnerAndRepoAndPrNumberAndCommitSha(
                        owner, repo, prNumber, commitSha);
        if (existing != null) {
            ensureOutbox(existing);
            log.info("Task already exists for owner={}, repo={}, pr={}, "
                            + "sha={}, taskId={}",
                    owner, repo, prNumber, commitSha, existing.getId());
            return existing;
        }

        ReviewTask task = new ReviewTask(owner, repo, prNumber, commitSha);
        // REV 3.2 D4: freeze once, before snapshot creation. Retries and
        // later global switch changes must reuse this exact value.
        boolean rulesEnabledAtCreation = rulesProperties.enabled();
        task.freezeRulesEnabledAtCreation(rulesEnabledAtCreation);
        task = repository.saveAndFlush(task);
        if (rulesEnabledAtCreation) {
            TrackedRepository trackedRepository =
                    repositoryResolver.resolve(owner, repo);
            snapshotService.createSnapshot(task, trackedRepository);
        }
        outboxRepository.saveAndFlush(new ReviewTaskOutbox(task.getId(),
                serialize(new ReviewTaskMessage(task.getId(), owner, repo,
                        prNumber, commitSha))));
        log.info("Created review task: id={}, owner={}, repo={}, pr={}, "
                        + "sha={}, rulesEnabled={}",
                task.getId(), owner, repo, prNumber, commitSha,
                task.isRulesEnabledAtCreation());
        return task;
    }

    private ReviewTask recoverExisting(String owner, String repo, int prNumber,
                                       String commitSha,
                                       RuntimeException original) {
        ReviewTask existing = repository
                .findByOwnerAndRepoAndPrNumberAndCommitSha(
                        owner, repo, prNumber, commitSha);
        if (existing == null) {
            throw original;
        }
        ensureOutbox(existing);
        log.info("Recovered concurrent duplicate task {} for {}/{}#{}@{}",
                existing.getId(), owner, repo, prNumber, commitSha);
        return existing;
    }

    /**
     * A duplicate webhook must not re-publish or re-resolve. An outbox
     * row is only added when it is missing, which can happen for tasks
     * created before the outbox was deployed.
     */
    private void ensureOutbox(ReviewTask task) {
        if (outboxRepository.findByTaskId(task.getId()).isPresent()) {
            return;
        }
        outboxRepository.saveAndFlush(new ReviewTaskOutbox(task.getId(),
                serialize(new ReviewTaskMessage(task.getId(), task.getOwner(),
                        task.getRepo(), task.getPrNumber(),
                        task.getCommitSha()))));
        log.info("Added missing outbox row for existing task {}",
                task.getId());
    }

    private String serialize(ReviewTaskMessage message) {
        try {
            return objectMapper.writeValueAsString(message);
        } catch (Exception error) {
            throw new IllegalStateException(
                    "Failed to serialize review task message", error);
        }
    }

    public ReviewTask getTaskById(Long taskId) {
        return repository.findById(taskId)
                .orElseThrow(() -> new TaskNotFoundException(taskId));
    }

    @Transactional
    public ReviewTask updateStatus(Long taskId, TaskStatus status) {
        ReviewTask task = getTaskById(taskId);
        task.setStatus(status);
        ReviewTask saved = repository.save(task);
        log.info("Updated task {} status to {}", taskId, status);
        return saved;
    }

    @Transactional
    public ReviewTask markFailed(Long taskId, String errorMessage) {
        ReviewTask task = getTaskById(taskId);
        task.setStatus(TaskStatus.FAILED);
        task.setErrorMessage(errorMessage);
        ReviewTask saved = repository.save(task);
        log.info("Marked task {} as FAILED: {}", taskId, errorMessage);
        return saved;
    }

    @Transactional
    public TaskFailureResponse reportFailure(Long taskId, String errorMessage) {
        ReviewTask task = getTaskById(taskId);
        int currentRetry = task.getRetryCount();

        if (currentRetry < properties.maxRetries()) {
            task.setRetryCount(currentRetry + 1);
            task.setStatus(TaskStatus.PENDING);
            task.setErrorMessage(errorMessage);
            repository.save(task);
            log.info("Task {} retry: retryCount={}/{}, error={}",
                    taskId, task.getRetryCount(), properties.maxRetries(),
                    errorMessage);
            return new TaskFailureResponse(true, taskId,
                    task.getRetryCount(), TaskStatus.PENDING.name());
        }

        task.setStatus(TaskStatus.FAILED);
        task.setErrorMessage(errorMessage);
        repository.save(task);
        log.info("Task {} FAILED after {} retries: {}",
                taskId, task.getRetryCount(), errorMessage);
        return new TaskFailureResponse(false, taskId, task.getRetryCount(),
                TaskStatus.FAILED.name());
    }
}
