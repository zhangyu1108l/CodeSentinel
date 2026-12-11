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
 * One immutable version of a rule definition. A rule_key has one row per
 * version; content columns are never updated in place.
 */
@Entity
@Table(
        name = "rule_definition",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_rule_definition_key_version",
                columnNames = {"rule_key", "version"}))
public class RuleDefinition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rule_key", nullable = false, length = 64)
    private String ruleKey;

    @Column(name = "version", nullable = false)
    private int version;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private RuleCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    private RuleSeverity severity;

    /** Comma-separated normalized languages: JAVA, PYTHON or ANY. */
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

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RuleStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected RuleDefinition() {
    }

    public RuleDefinition(String ruleKey, int version, RuleCategory category,
                          RuleSeverity severity, String languages,
                          String pathGlobsJson,
                          RuleDetectionType detectionType, String title,
                          String description, String instruction,
                          String pattern, String referencesJson,
                          RuleStatus status) {
        this.ruleKey = ruleKey;
        this.version = version;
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
        this.status = status;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getRuleKey() {
        return ruleKey;
    }

    public int getVersion() {
        return version;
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

    public RuleStatus getStatus() {
        return status;
    }

    public void setStatus(RuleStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
