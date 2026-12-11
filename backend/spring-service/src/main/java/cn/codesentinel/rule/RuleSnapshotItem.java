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

/**
 * Queryable projection of one effective rule inside a snapshot
 * (Phase 12.2 / REV 3 §8.2). Insert-only; rows are never updated.
 */
@Entity
@Table(
        name = "rule_snapshot_item",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_rule_snapshot_item",
                columnNames = {"snapshot_id", "rule_key"}))
public class RuleSnapshotItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "snapshot_id", nullable = false)
    private Long snapshotId;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "rule_key", nullable = false, length = 64)
    private String ruleKey;

    @Column(name = "rule_version", nullable = false)
    private int ruleVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private RuleCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    private RuleSeverity severity;

    @Column(name = "languages", nullable = false, length = 40)
    private String languages;

    @Column(name = "path_globs_json", columnDefinition = "TEXT")
    private String pathGlobsJson;

    @Enumerated(EnumType.STRING)
    @Column(name = "detection_type", nullable = false, length = 20)
    private RuleDetectionType detectionType;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "instruction", columnDefinition = "TEXT")
    private String instruction;

    @Column(name = "pattern", length = 200)
    private String pattern;

    @Column(name = "references_json", columnDefinition = "TEXT")
    private String referencesJson;

    @Column(name = "source_rule_set_id", nullable = false)
    private Long sourceRuleSetId;

    @Column(name = "source_rule_definition_id", nullable = false)
    private Long sourceRuleDefinitionId;

    protected RuleSnapshotItem() {
    }

    public RuleSnapshotItem(Long snapshotId, int position, String ruleKey,
                            int ruleVersion, RuleCategory category,
                            RuleSeverity severity, String languages,
                            String pathGlobsJson,
                            RuleDetectionType detectionType, String title,
                            String description, String instruction,
                            String pattern, String referencesJson,
                            Long sourceRuleSetId,
                            Long sourceRuleDefinitionId) {
        this.snapshotId = snapshotId;
        this.position = position;
        this.ruleKey = ruleKey;
        this.ruleVersion = ruleVersion;
        this.category = category;
        this.severity = severity;
        this.languages = languages;
        this.pathGlobsJson = pathGlobsJson;
        this.detectionType = detectionType;
        this.title = title;
        this.description = description;
        this.instruction = instruction;
        this.pattern = pattern;
        this.referencesJson = referencesJson;
        this.sourceRuleSetId = sourceRuleSetId;
        this.sourceRuleDefinitionId = sourceRuleDefinitionId;
    }

    public Long getId() {
        return id;
    }

    public Long getSnapshotId() {
        return snapshotId;
    }

    public int getPosition() {
        return position;
    }

    public String getRuleKey() {
        return ruleKey;
    }

    public int getRuleVersion() {
        return ruleVersion;
    }

    public RuleCategory getCategory() {
        return category;
    }

    public RuleSeverity getSeverity() {
        return severity;
    }

    public String getLanguages() {
        return languages;
    }

    public String getPathGlobsJson() {
        return pathGlobsJson;
    }

    public RuleDetectionType getDetectionType() {
        return detectionType;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getInstruction() {
        return instruction;
    }

    public String getPattern() {
        return pattern;
    }

    public String getReferencesJson() {
        return referencesJson;
    }

    public Long getSourceRuleSetId() {
        return sourceRuleSetId;
    }

    public Long getSourceRuleDefinitionId() {
        return sourceRuleDefinitionId;
    }
}
