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
 * One per-rule execution outcome of a review task (Phase 12.2 schema,
 * REV 3 §12.2). The unique key {@code (task_id, rule_key, rule_version)}
 * makes result retries idempotent.
 */
@Entity
@Table(
        name = "review_rule_execution",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_rule_execution",
                columnNames = {"task_id", "rule_key", "rule_version"}))
public class ReviewRuleExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Column(name = "report_id")
    private Long reportId;

    @Column(name = "snapshot_id", nullable = false)
    private Long snapshotId;

    @Column(name = "rule_key", nullable = false, length = 64)
    private String ruleKey;

    @Column(name = "rule_version", nullable = false)
    private int ruleVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RuleExecutionStatus status;

    @Column(name = "reason", length = 64)
    private String reason;

    @Column(name = "finding_count", nullable = false)
    private int findingCount;

    @Column(name = "duration_ms")
    private Integer durationMs;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected ReviewRuleExecution() {
    }

    public ReviewRuleExecution(Long taskId, Long reportId, Long snapshotId,
                               String ruleKey, int ruleVersion,
                               RuleExecutionStatus status, String reason,
                               int findingCount, Integer durationMs) {
        this.taskId = taskId;
        this.reportId = reportId;
        this.snapshotId = snapshotId;
        this.ruleKey = ruleKey;
        this.ruleVersion = ruleVersion;
        this.status = status;
        this.reason = reason;
        this.findingCount = findingCount;
        this.durationMs = durationMs;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getTaskId() {
        return taskId;
    }

    public Long getReportId() {
        return reportId;
    }

    public Long getSnapshotId() {
        return snapshotId;
    }

    public String getRuleKey() {
        return ruleKey;
    }

    public int getRuleVersion() {
        return ruleVersion;
    }

    public RuleExecutionStatus getStatus() {
        return status;
    }

    public String getReason() {
        return reason;
    }

    public int getFindingCount() {
        return findingCount;
    }

    public Integer getDurationMs() {
        return durationMs;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
