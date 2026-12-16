package cn.codesentinel.rule;

import cn.codesentinel.rule.dto.RuleSnapshotResponse;
import cn.codesentinel.task.ReviewResultFinding;
import cn.codesentinel.task.ReviewResultRejectedException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Java-side attribution validation of every finding against the validated
 * frozen snapshot (REV 3 §17.4). The payload_json view is the single source
 * of truth: the queryable rule_snapshot_item projection is deliberately
 * not consulted, so a projection/payload divergence cannot create a second
 * set of rules. Python-reported severity and versions are never trusted.
 */
@Service
public class RuleFindingValidator {

    private static final Pattern RULE_KEY =
            Pattern.compile("^[A-Z][A-Z0-9_-]{2,63}$");

    private final RuleSnapshotService snapshotService;

    public RuleFindingValidator(RuleSnapshotService snapshotService) {
        this.snapshotService = snapshotService;
    }

    /** Test/query entry point; production supplies the task owner/repo. */
    public void validate(long taskId, List<ReviewResultFinding> findings) {
        validate(taskId, null, null, findings);
    }

    /**
     * Production entry point: use the same validated snapshot view as the
     * PrContext and result-receipt paths, never a re-resolution or the
     * projection table.
     */
    public void validate(long taskId, String owner, String repo,
                         List<ReviewResultFinding> findings) {
        RuleSnapshotResponse snapshot = owner == null
                ? snapshotService.getSnapshotResponse(taskId)
                : snapshotService.getValidatedSnapshotResponse(
                        taskId, owner, repo);
        for (int index = 0; index < findings.size(); index++) {
            validateFinding(snapshot, index, findings.get(index));
        }
    }

    private void validateFinding(RuleSnapshotResponse snapshot, int index,
                                 ReviewResultFinding finding) {
        if (finding == null) {
            throw reject(index, "entry must not be null");
        }
        RuleSource source = RuleSource.parse(finding.ruleSource());
        if (finding.ruleSource() == null || finding.ruleSource().isBlank()) {
            if (finding.ruleVersion() != null) {
                throw reject(index, "rule_version requires rule_source");
            }
            if (occupiesSnapshotKey(snapshot, finding.ruleId())) {
                throw reject(index,
                        "rule_id must not occupy a snapshot key");
            }
            return;
        }
        if (source == null) {
            throw reject(index, "rule_source is unsupported");
        }
        if (source == RuleSource.CUSTOM) {
            validateCustom(snapshot, index, finding);
            return;
        }
        if (finding.ruleVersion() != null) {
            throw reject(index, source.name()
                    + " findings must not carry rule_version");
        }
        if (occupiesSnapshotKey(snapshot, finding.ruleId())) {
            throw reject(index,
                    "a custom rule must not be attributed to " + source.name());
        }
    }

    /**
     * D6: included winners, SHADOWED, INVALID_RULE and budget exclusions are
     * all reserved keys. A non-CUSTOM (or historical null-source) finding
     * may not occupy any of them.
     */
    private boolean occupiesSnapshotKey(RuleSnapshotResponse snapshot,
                                        String ruleId) {
        if (ruleId == null || snapshot == null) {
            return false;
        }
        return snapshot.items().stream()
                .anyMatch(item -> ruleId.equals(item.ruleKey()))
                || snapshot.excluded().stream()
                .anyMatch(exclusion -> ruleId.equals(exclusion.ruleKey()));
    }

    private RulePayloadItem findIncludedItem(RuleSnapshotResponse snapshot,
                                             String ruleKey) {
        if (snapshot == null) {
            return null;
        }
        return snapshot.items().stream()
                .filter(item -> ruleKey.equals(item.ruleKey()))
                .findFirst()
                .orElse(null);
    }

    private void validateCustom(RuleSnapshotResponse snapshot, int index,
                                ReviewResultFinding finding) {
        if (finding.ruleId() == null
                || !RULE_KEY.matcher(finding.ruleId()).matches()) {
            throw reject(index, "CUSTOM rule_id must match the rule key pattern");
        }
        if (finding.ruleVersion() == null || finding.ruleVersion() < 1) {
            throw reject(index, "CUSTOM rule_version must be a positive integer");
        }
        RulePayloadItem item = findIncludedItem(snapshot, finding.ruleId());
        if (item == null) {
            throw reject(index,
                    "CUSTOM rule_id does not exist in the task snapshot");
        }
        if (item.ruleVersion() != finding.ruleVersion()) {
            throw reject(index,
                    "CUSTOM rule_version does not match the task snapshot");
        }
        if (!item.severity().equals(finding.severity())) {
            throw reject(index,
                    "CUSTOM severity must equal the snapshot severity");
        }
        // D9: only PATTERN findings take the snapshot category on the
        // Python side. Re-check it here for PATTERN only, so historical
        // PROMPT payloads keep their Phase 12 category semantics.
        if (RuleDetectionType.PATTERN.name().equals(item.detectionType())
                && !java.util.Objects.equals(item.category(),
                        finding.category())) {
            throw reject(index,
                    "PATTERN CUSTOM category must equal the snapshot category");
        }
    }

    private static ReviewResultRejectedException reject(int index,
                                                        String reason) {
        return new ReviewResultRejectedException(422,
                "findings[" + index + "] " + reason);
    }
}
