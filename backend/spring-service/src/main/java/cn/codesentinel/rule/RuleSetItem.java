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

@Entity
@Table(
        name = "rule_set_item",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_rule_set_item_key",
                        columnNames = {"rule_set_id", "rule_key"}),
                @UniqueConstraint(
                        name = "uk_rule_set_item_position",
                        columnNames = {"rule_set_id", "position"})
        })
public class RuleSetItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rule_set_id", nullable = false)
    private Long ruleSetId;

    @Column(name = "rule_definition_id", nullable = false)
    private Long ruleDefinitionId;

    /** Redundant copy used by uk_rule_set_item_key. */
    @Column(name = "rule_key", nullable = false, length = 64)
    private String ruleKey;

    @Column(name = "position", nullable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity_override", length = 20)
    private RuleSeverity severityOverride;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected RuleSetItem() {
    }

    public RuleSetItem(Long ruleSetId, Long ruleDefinitionId, String ruleKey,
                       int position, RuleSeverity severityOverride,
                       boolean enabled) {
        this.ruleSetId = ruleSetId;
        this.ruleDefinitionId = ruleDefinitionId;
        this.ruleKey = ruleKey;
        this.position = position;
        this.severityOverride = severityOverride;
        this.enabled = enabled;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getRuleSetId() {
        return ruleSetId;
    }

    public Long getRuleDefinitionId() {
        return ruleDefinitionId;
    }

    public String getRuleKey() {
        return ruleKey;
    }

    public int getPosition() {
        return position;
    }

    public RuleSeverity getSeverityOverride() {
        return severityOverride;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
