package cn.codesentinel.rule;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

/**
 * Task-level immutable rule snapshot (Phase 12.2 / REV 3 §8.2).
 *
 * <p>There is at most one row per task ({@code uk_rule_snapshot_task}).
 * The row is insert-only: no setter changes the frozen content or hash.
 * {@code payload_json} is the authoritative, byte-reproducible execution
 * input; {@code rule_snapshot_item} is a queryable projection written in
 * the same transaction.
 */
@Entity
@Table(
        name = "rule_snapshot",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_rule_snapshot_task",
                columnNames = {"task_id"}))
public class RuleSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Column(name = "repository_id", nullable = false)
    private Long repositoryId;

    @Column(name = "schema_version", nullable = false)
    private int schemaVersion;

    @Column(name = "resolution_policy_version", nullable = false)
    private int resolutionPolicyVersion;

    @Column(name = "snapshot_hash", nullable = false, length = 64)
    private String snapshotHash;

    @Column(name = "rule_count", nullable = false)
    private int ruleCount;

    @Column(name = "excluded_count", nullable = false)
    private int excludedCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RuleSnapshotStatus status;

    @Column(name = "exclusions_json", columnDefinition = "LONGTEXT")
    private String exclusionsJson;

    @Column(name = "payload_json", nullable = false, columnDefinition = "LONGTEXT")
    private String payloadJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected RuleSnapshot() {
    }

    public RuleSnapshot(Long taskId, Long repositoryId, int schemaVersion,
                        int resolutionPolicyVersion, String snapshotHash,
                        int ruleCount, int excludedCount,
                        RuleSnapshotStatus status, String exclusionsJson,
                        String payloadJson) {
        this.taskId = taskId;
        this.repositoryId = repositoryId;
        this.schemaVersion = schemaVersion;
        this.resolutionPolicyVersion = resolutionPolicyVersion;
        this.snapshotHash = snapshotHash;
        this.ruleCount = ruleCount;
        this.excludedCount = excludedCount;
        this.status = status;
        this.exclusionsJson = exclusionsJson;
        this.payloadJson = payloadJson;
        this.createdAt = LocalDateTime.now();
    }

    /**
     * Completes the insert-only placeholder row once the generated id is
     * known (the id is part of the payload, but not of the hash). This is
     * the only mutation allowed on a snapshot and happens in the same
     * transaction as the insert.
     */
    public void completePayload(String payloadJson, String snapshotHash,
                                int ruleCount, int excludedCount,
                                RuleSnapshotStatus snapshotStatus,
                                String exclusionsJson) {
        if (this.payloadJson != null && !this.payloadJson.isEmpty()) {
            throw new IllegalStateException(
                    "snapshot payload is already finalized");
        }
        this.payloadJson = payloadJson;
        this.snapshotHash = snapshotHash;
        this.ruleCount = ruleCount;
        this.excludedCount = excludedCount;
        this.status = snapshotStatus;
        this.exclusionsJson = exclusionsJson;
    }

    public Long getId() {
        return id;
    }

    public Long getTaskId() {
        return taskId;
    }

    public Long getRepositoryId() {
        return repositoryId;
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public int getResolutionPolicyVersion() {
        return resolutionPolicyVersion;
    }

    public String getSnapshotHash() {
        return snapshotHash;
    }

    public int getRuleCount() {
        return ruleCount;
    }

    public int getExcludedCount() {
        return excludedCount;
    }

    public RuleSnapshotStatus getStatus() {
        return status;
    }

    public String getExclusionsJson() {
        return exclusionsJson;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
