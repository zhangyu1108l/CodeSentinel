package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.gitrepo.TrackedRepository;
import cn.codesentinel.rule.dto.RuleSnapshotResponse;
import cn.codesentinel.task.ReviewTask;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Task snapshot write/read boundary (REV 3 §8).
 *
 * <p>Writes happen only inside the task-creation transaction. Reads never
 * re-resolve rules: a missing or corrupt snapshot is reported as
 * UNAVAILABLE, and the caller decides how to degrade. The stored
 * {@code payload_json} is authoritative; {@code rule_snapshot_item} is
 * the queryable projection.
 */
@Service
public class RuleSnapshotService {

    private static final Logger log =
            LoggerFactory.getLogger(RuleSnapshotService.class);

    static final String REASON_SNAPSHOT_MISSING = "snapshot_missing";
    static final String REASON_SNAPSHOT_HASH_MISMATCH =
            "snapshot_hash_mismatch";
    static final String REASON_INVALID_SNAPSHOT = "invalid_snapshot";
    static final String REASON_SCHEMA_UNSUPPORTED = "schema_unsupported";
    static final String REASON_TASK_MISMATCH = "task_mismatch";
    static final String REASON_REPOSITORY_MISMATCH = "repository_mismatch";
    static final String REASON_RULE_TYPE_UNSUPPORTED =
            "rule_type_unsupported";

    private static final java.util.Set<String> VALID_EXCLUSION_REASONS =
            java.util.Set.of(
                    RuleExclusionReason.SHADOWED,
                    RuleExclusionReason.INVALID_RULE,
                    RuleExclusionReason.LIMIT_EXCEEDED,
                    RuleExclusionReason.RULE_COUNT_EXCEEDED,
                    RuleExclusionReason.TOTAL_TEXT_EXCEEDED);

    private final RuleSnapshotRepository snapshotRepository;
    private final RuleSnapshotItemRepository itemRepository;
    private final RuleResolutionService resolutionService;
    private final ReviewRulesProperties properties;
    private final ObjectMapper objectMapper;

    public RuleSnapshotService(RuleSnapshotRepository snapshotRepository,
                               RuleSnapshotItemRepository itemRepository,
                               RuleResolutionService resolutionService,
                               ReviewRulesProperties properties,
                               ObjectMapper objectMapper) {
        this.snapshotRepository = snapshotRepository;
        this.itemRepository = itemRepository;
        this.resolutionService = resolutionService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /**
     * Resolve and persist one immutable snapshot. Must be called inside
     * the transaction that inserts the task; any failure rolls the task,
     * snapshot and outbox back together.
     */
    @Transactional
    public RuleSnapshot createSnapshot(ReviewTask task,
                                       TrackedRepository repository) {
        RuleResolutionService.Resolution resolution =
                resolutionService.resolve(repository);
        RuleSnapshotStatus status = resolution.degraded()
                ? RuleSnapshotStatus.DEGRADED
                : RuleSnapshotStatus.READY;
        RuleSnapshot placeholder = new RuleSnapshot(
                task.getId(), repository.getId(),
                ReviewRulesProperties.SCHEMA_VERSION,
                properties.resolutionPolicyVersion(), "",
                0, 0, status, null, "");
        RuleSnapshot snapshot = snapshotRepository.saveAndFlush(placeholder);

        String exclusionsJson = serialize(resolution.exclusions());
        List<RulePayloadItem> items = resolution.items().stream()
                .map(RuleResolutionService.ResolvedRule::payloadItem)
                .toList();
        RulePayload payload = new RulePayload(
                ReviewRulesProperties.SCHEMA_VERSION,
                snapshot.getId(),
                task.getId(),
                repository.getOwner() + "/" + repository.getRepo(),
                resolution.hash(),
                status.name(),
                null,
                resolution.excludedCount(),
                resolution.exclusions(),
                items);
        snapshot.completePayload(serialize(payload), resolution.hash(),
                resolution.ruleCount(), resolution.excludedCount(), status,
                exclusionsJson);
        snapshotRepository.saveAndFlush(snapshot);

        Map<String, RuleResolutionService.ResolvedRule> byKey =
                new HashMap<>();
        for (RuleResolutionService.ResolvedRule item : resolution.items()) {
            byKey.put(item.ruleKey(), item);
        }
        int position = 0;
        for (RulePayloadItem item : items) {
            RuleResolutionService.ResolvedRule source = byKey.get(
                    item.ruleKey());
            itemRepository.save(new RuleSnapshotItem(
                    snapshot.getId(), position++, item.ruleKey(),
                    item.ruleVersion(), source.category(), source.severity(),
                    String.join(",", item.languages()),
                    serialize(item.pathGlobs()), source.detectionType(),
                    item.title(), item.description(), item.instruction(),
                    item.pattern(), serialize(item.references()),
                    source.sourceRuleSetId(),
                    source.ruleDefinitionId()));
        }
        log.info("Created rule snapshot {} for task {}: rules={}, "
                        + "excluded={}, status={}, hash={}",
                snapshot.getId(), task.getId(), snapshot.getRuleCount(),
                snapshot.getExcludedCount(), snapshot.getStatus(),
                snapshot.getSnapshotHash());
        return snapshot;
    }

    /**
     * Read the frozen snapshot for PrContext. Never resolves current
     * rules. Any unreadable/inconsistent snapshot becomes an UNAVAILABLE
     * payload with a finite reason code.
     */
    @Transactional(readOnly = true)
    public RulePayload loadForPrContext(long taskId, String owner,
                                        String repo) {
        RuleSnapshot snapshot = snapshotRepository.findByTaskId(taskId)
                .orElse(null);
        if (snapshot == null) {
            log.error("Rule snapshot missing for task {} repository {}/{}",
                    taskId, owner, repo);
            return unavailable(taskId, owner, repo,
                    REASON_SNAPSHOT_MISSING);
        }
        RulePayload payload = parse(snapshot.getPayloadJson());
        if (payload == null) {
            log.error("Rule snapshot {} for task {} has unreadable payload",
                    snapshot.getId(), taskId);
            return unavailable(taskId, owner, repo, REASON_INVALID_SNAPSHOT);
        }
        return validatePayload(payload, taskId, owner, repo);
    }

    /**
     * The single snap-validation implementation shared by PrContext and the
     * result-receipt path. No caller may re-resolve current rules here.
     * A null owner/repo skips only the repository binding check; task,
     * schema, rule type, excluded invariants and hash are always checked.
     */
    private RulePayload validatePayload(RulePayload payload, long taskId,
                                        String owner, String repo) {
        if (payload.taskId() != taskId) {
            log.error("Rule snapshot task mismatch: expected {}, got {}",
                    taskId, payload.taskId());
            return payload.withUnavailable(REASON_TASK_MISMATCH);
        }
        if (owner != null && repo != null) {
            String expectedRepository = owner + "/" + repo;
            if (!expectedRepository.equalsIgnoreCase(payload.repository())) {
                log.error("Rule snapshot repository mismatch: expected {}, "
                                + "got {}", expectedRepository,
                        payload.repository());
                return payload.withUnavailable(REASON_REPOSITORY_MISMATCH);
            }
        }
        if (payload.schemaVersion() != ReviewRulesProperties.SCHEMA_VERSION) {
            return payload.withUnavailable(REASON_SCHEMA_UNSUPPORTED);
        }
        for (RulePayloadItem item : payload.items()) {
            if (RuleDetectionType.PATTERN.name().equals(
                    item.detectionType())) {
                if (!RulePatternValidator.validate(item.pattern()).valid()) {
                    log.error("Rule snapshot for task {} contains an invalid "
                            + "PATTERN pattern for rule {}", taskId,
                            item.ruleKey());
                    return payload.withUnavailable(REASON_INVALID_SNAPSHOT);
                }
            } else if (RuleDetectionType.PROMPT.name().equals(
                    item.detectionType())) {
                if (item.pattern() != null) {
                    return payload.withUnavailable(
                            REASON_RULE_TYPE_UNSUPPORTED);
                }
            } else {
                return payload.withUnavailable(REASON_RULE_TYPE_UNSUPPORTED);
            }
        }
        if (payload.items().stream().anyMatch(item ->
                !validLanguages(item.languages()))) {
            return payload.withUnavailable(REASON_INVALID_SNAPSHOT);
        }
        if (inconsistentExclusions(payload)) {
            return payload.withUnavailable(REASON_INVALID_SNAPSHOT);
        }
        String recomputed = RuleCanonicalizer.hash(payload.items());
        if (!recomputed.equalsIgnoreCase(payload.hash())) {
            log.error("Rule snapshot hash mismatch for task {}", taskId);
            return payload.withUnavailable(
                    REASON_SNAPSHOT_HASH_MISMATCH);
        }
        return payload;
    }

    @Transactional(readOnly = true)
    public RuleSnapshotItem findItem(long taskId, String ruleKey) {
        RuleSnapshot snapshot = snapshotRepository.findByTaskId(taskId)
                .orElse(null);
        if (snapshot == null) {
            return null;
        }
        return itemRepository.findBySnapshotIdAndRuleKey(snapshot.getId(),
                ruleKey).orElse(null);
    }

    @Transactional(readOnly = true)
    public boolean hasSnapshot(long taskId) {
        return snapshotRepository.findByTaskId(taskId).isPresent();
    }

    @Transactional(readOnly = true)
    public RuleSnapshot getSnapshot(long taskId) {
        return snapshotRepository.findByTaskId(taskId).orElse(null);
    }

    /**
     * REV 3.2 D5: result receipt must read the same frozen snapshot through
     * the same validation as PrContext, including task/repository binding.
     */
    @Transactional(readOnly = true)
    public RuleSnapshotResponse getValidatedSnapshotResponse(long taskId,
                                                             String owner,
                                                             String repo) {
        // No frozen row means "no snapshot". NOT_APPLICABLE is then decided
        // by rules_enabled_at_creation, never by a synthetic UNAVAILABLE
        // payload that PrContext uses only for the enabled-with-missing case.
        if (!snapshotRepository.findByTaskId(taskId).isPresent()) {
            return null;
        }
        RulePayload payload = loadForPrContext(taskId, owner, repo);
        if (RuleSnapshotStatus.UNAVAILABLE.name().equals(payload.status())) {
            payload = payload.withClearedUnavailableView();
        }
        return response(taskId, payload);
    }

    /**
     * Validated read used by the result path when no owner/repo is supplied.
     * The raw DB row is never trusted without hash/structure verification.
     */
    @Transactional(readOnly = true)
    public RuleSnapshotResponse getSnapshotResponse(long taskId) {
        RuleSnapshot snapshot = snapshotRepository.findByTaskId(taskId)
                .orElse(null);
        if (snapshot == null) {
            return null;
        }
        RulePayload payload = parse(snapshot.getPayloadJson());
        if (payload == null) {
            payload = unavailable(taskId, null, null,
                    REASON_INVALID_SNAPSHOT);
        } else {
            payload = validatePayload(payload, taskId, null, null);
        }
        if (RuleSnapshotStatus.UNAVAILABLE.name().equals(payload.status())) {
            payload = payload.withClearedUnavailableView();
        }
        return response(taskId, payload);
    }

    private RuleSnapshotResponse response(long taskId, RulePayload payload) {
        RuleSnapshot snapshot = snapshotRepository.findByTaskId(taskId)
                .orElse(null);
        return new RuleSnapshotResponse(
                taskId,
                snapshot == null ? payload.snapshotId() : snapshot.getId(),
                snapshot == null ? 0L : snapshot.getRepositoryId(),
                snapshot == null ? payload.schemaVersion()
                        : snapshot.getSchemaVersion(),
                snapshot == null ? 0 : snapshot.getResolutionPolicyVersion(),
                payload.hash(),
                payload.status(),
                payload.items().size(),
                payload.excluded().size(),
                snapshot == null ? null : snapshot.getCreatedAt(),
                payload.items(),
                payload.excluded());
    }

    private RulePayload parse(String json) {
        try {
            return objectMapper.readValue(json, RulePayload.class);
        } catch (Exception error) {
            return null;
        }
    }

    /**
     * REV 3.2 §10.2: non-empty, duplicate-free subset of
     * JAVA/PYTHON/ANY; ANY is a standalone wildcard.
     */
    private static boolean validLanguages(java.util.List<String> languages) {
        if (languages == null || languages.isEmpty()) {
            return false;
        }
        java.util.Set<String> values = new java.util.HashSet<>(languages);
        if (values.size() != languages.size()) {
            return false;
        }
        if (!ALLOWED_LANGUAGES.containsAll(languages)) {
            return false;
        }
        return !languages.contains("ANY") || languages.size() == 1;
    }

    private static final java.util.Set<String> ALLOWED_LANGUAGES =
            java.util.Set.of("JAVA", "PYTHON", "ANY");

    /**
     * SHADOWED exclusions intentionally share a rule_key with the included
     * winner; that is not an overlap. A SHADOWED key without either an
     * included winner or a non-shadow exclusion of the same key is
     * inconsistent. Budget/invalid exclusions must never also be included.
     */
    private static boolean inconsistentExclusions(RulePayload payload) {
        java.util.Set<String> itemKeys = new java.util.HashSet<>();
        for (RulePayloadItem item : payload.items()) {
            if (!itemKeys.add(item.ruleKey())) {
                return true;
            }
        }
        java.util.Set<String> excludedNonShadowKeys =
                new java.util.HashSet<>();
        java.util.Set<String> triples = new java.util.HashSet<>();
        for (RulePayloadExclusion exclusion : payload.excluded()) {
            if (exclusion.reason() == null || !VALID_EXCLUSION_REASONS
                    .contains(exclusion.reason())) {
                return true;
            }
            if (!triples.add(exclusion.ruleKey() + "#"
                    + exclusion.ruleVersion() + "#" + exclusion.reason())) {
                return true;
            }
            if (!RuleExclusionReason.SHADOWED.equals(exclusion.reason())) {
                excludedNonShadowKeys.add(exclusion.ruleKey());
            }
        }
        for (RulePayloadExclusion exclusion : payload.excluded()) {
            boolean included = itemKeys.contains(exclusion.ruleKey());
            if (RuleExclusionReason.SHADOWED.equals(exclusion.reason())) {
                if (!included
                        && !excludedNonShadowKeys.contains(
                        exclusion.ruleKey())) {
                    return true;
                }
            } else if (included) {
                return true;
            }
        }
        return false;
    }

    private static RulePayload unavailable(long taskId, String owner,
                                           String repo, String reason) {
        return new RulePayload(ReviewRulesProperties.SCHEMA_VERSION, 0,
                taskId, owner + "/" + repo, "",
                RuleSnapshotStatus.UNAVAILABLE.name(), reason, 0,
                List.of(), List.of());
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception error) {
            throw new IllegalStateException(
                    "Failed to serialize rule snapshot content", error);
        }
    }
}
