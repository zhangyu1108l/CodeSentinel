package cn.codesentinel.task;

import cn.codesentinel.config.ReviewOutboxProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Publishes PENDING outbox rows to Redis (Phase 12.2 / REV 3 §8.7).
 *
 * <p>The relay is deliberately separate from the webhook request thread.
 * Rows are claimed with a conditional update so multiple instances cannot
 * publish the same row concurrently. A relay that crashes after claiming
 * leaves a PUBLISHING row; a later run returns stale claims to PENDING
 * after {@code review.outbox.claim-timeout-ms}. A duplicate publication
 * is possible if Redis accepted the message but the status update was
 * lost; consumers are idempotent on the task id.
 */
@Component
@ConditionalOnProperty(name = "review.outbox.enabled", havingValue = "true")
public class ReviewTaskOutboxRelay {

    private static final Logger log =
            LoggerFactory.getLogger(ReviewTaskOutboxRelay.class);

    private static final int MAX_ERROR_CHARS = 500;

    private final ReviewTaskOutboxRepository repository;
    private final ReviewTaskProducer producer;
    private final ReviewOutboxProperties properties;

    public ReviewTaskOutboxRelay(ReviewTaskOutboxRepository repository,
                                 ReviewTaskProducer producer,
                                 ReviewOutboxProperties properties) {
        this.repository = repository;
        this.producer = producer;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${review.outbox.relay-interval-ms:1000}")
    public void publishPending() {
        try {
            recoverStaleClaims();
            List<ReviewTaskOutbox> pending = repository
                    .findByStatusOrderByIdAsc(OutboxStatus.PENDING,
                            PageRequest.of(0, properties.batchSize()));
            for (ReviewTaskOutbox row : pending) {
                publish(row);
            }
        } catch (RuntimeException error) {
            log.error("Outbox relay run failed: {}", error.getClass()
                    .getSimpleName());
        }
    }

    private void recoverStaleClaims() {
        LocalDateTime threshold = LocalDateTime.now().minusNanos(
                properties.claimTimeoutMs() * 1_000_000L);
        int recovered = repository.recoverStaleClaims(threshold,
                OutboxStatus.PENDING, OutboxStatus.PUBLISHING);
        if (recovered > 0) {
            log.warn("Recovered {} stale outbox claims", recovered);
        }
    }

    private void publish(ReviewTaskOutbox row) {
        LocalDateTime now = LocalDateTime.now();
        if (repository.claim(row.getId(), now, OutboxStatus.PUBLISHING,
                OutboxStatus.PENDING) != 1) {
            return;
        }
        boolean published = false;
        try {
            producer.publishPayload(row.getPayloadJson());
            repository.markPublished(row.getId(), LocalDateTime.now(),
                    OutboxStatus.PUBLISHED, OutboxStatus.PUBLISHING);
            published = true;
            log.info("Published review task outbox row {} (taskId={})",
                    row.getId(), row.getTaskId());
        } catch (RuntimeException error) {
            String reason = error.getClass().getSimpleName();
            repository.markFailed(row.getId(), truncate(reason),
                    OutboxStatus.PENDING, OutboxStatus.PUBLISHING);
            log.error("Failed to publish outbox row {} (taskId={}, "
                            + "attempts={}): {}",
                    row.getId(), row.getTaskId(), row.getAttempts() + 1,
                    reason);
        }
        if (!published
                && row.getAttempts() + 1 >= properties.maxAttemptsAlert()) {
            log.warn("Outbox row {} (taskId={}) reached {} attempts; row is "
                            + "retained as PENDING for operator action",
                    row.getId(), row.getTaskId(), row.getAttempts() + 1);
        }
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= MAX_ERROR_CHARS
                ? value
                : value.substring(0, MAX_ERROR_CHARS);
    }
}
