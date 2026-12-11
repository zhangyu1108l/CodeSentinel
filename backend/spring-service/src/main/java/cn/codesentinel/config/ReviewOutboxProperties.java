package cn.codesentinel.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Transactional outbox relay configuration (Phase 12.2 / ADR-12-13).
 *
 * <p>{@code claimTimeoutMs} is the crash-recovery window: a row left in
 * PUBLISHING longer than this is returned to PENDING by the next relay
 * run. {@code maxAttemptsAlert} does not delete or disable rows; rows
 * that reach the threshold are retained as PENDING and reported as a
 * warning so an operator can intervene.
 */
@ConfigurationProperties(prefix = "review.outbox")
public record ReviewOutboxProperties(
        boolean enabled,
        long relayIntervalMs,
        int batchSize,
        int maxAttemptsAlert,
        long claimTimeoutMs) {

    private static final long DEFAULT_RELAY_INTERVAL_MS = 1_000L;
    private static final int DEFAULT_BATCH_SIZE = 20;
    private static final int DEFAULT_MAX_ATTEMPTS_ALERT = 10;
    private static final long DEFAULT_CLAIM_TIMEOUT_MS = 60_000L;

    public ReviewOutboxProperties {
        relayIntervalMs = relayIntervalMs > 0
                ? relayIntervalMs : DEFAULT_RELAY_INTERVAL_MS;
        batchSize = batchSize > 0 ? batchSize : DEFAULT_BATCH_SIZE;
        maxAttemptsAlert = maxAttemptsAlert > 0
                ? maxAttemptsAlert : DEFAULT_MAX_ATTEMPTS_ALERT;
        claimTimeoutMs = claimTimeoutMs > 0
                ? claimTimeoutMs : DEFAULT_CLAIM_TIMEOUT_MS;
    }
}
