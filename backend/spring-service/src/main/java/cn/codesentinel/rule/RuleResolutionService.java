package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.gitrepo.TrackedRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Deterministic effective-rule resolution (REV 3 §6.2).
 *
 * <p>Pure read-side logic: no writes, no repository creation and no
 * dependency on the current request. The exact ordering rules are:
 * binding priority ascending, rule set id ascending, item position
 * ascending, item id ascending; the first occurrence of a rule key wins.
 * Budget exclusions apply to whole rules and never truncate text.
 */
@Service
public class RuleResolutionService {

    private static final Logger log =
            LoggerFactory.getLogger(RuleResolutionService.class);

    private static final Set<String> SUPPORTED_LANGUAGES =
            Set.of("JAVA", "PYTHON", "ANY");

    /**
     * Every non-shadow exclusion makes the snapshot DEGRADED (REV 3
     * §6.2 step 7 / §6.5). SHADOWED is a normal priority outcome and does
     * not degrade.
     */
    private static final Set<String> DEGRADING_REASONS = Set.of(
            RuleExclusionReason.LIMIT_EXCEEDED,
            RuleExclusionReason.RULE_COUNT_EXCEEDED,
            RuleExclusionReason.TOTAL_TEXT_EXCEEDED,
            RuleExclusionReason.INVALID_RULE);

    private static final TypeReference<List<String>> STRING_LIST =
            new TypeReference<>() {
            };

    private final RuleRepositoryBindingRepository bindingRepository;
    private final RuleSetRepository ruleSetRepository;
    private final RuleSetItemRepository itemRepository;
    private final RuleDefinitionRepository definitionRepository;
    private final ReviewRulesProperties properties;
    private final ObjectMapper objectMapper;

    public RuleResolutionService(
            RuleRepositoryBindingRepository bindingRepository,
            RuleSetRepository ruleSetRepository,
            RuleSetItemRepository itemRepository,
            RuleDefinitionRepository definitionRepository,
            ReviewRulesProperties properties,
            ObjectMapper objectMapper) {
        this.bindingRepository = bindingRepository;
        this.ruleSetRepository = ruleSetRepository;
        this.itemRepository = itemRepository;
        this.definitionRepository = definitionRepository;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public Resolution resolve(TrackedRepository repository) {
        List<RuleRepositoryBinding> bindings = bindingRepository
                .findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
                        repository.getId());

        Map<String, Candidate> winners = new LinkedHashMap<>();
        List<RulePayloadExclusion> exclusions = new ArrayList<>();
        // REV 3.2 D1: the excluded identity is the triple, not the key.
        java.util.Set<String> seenExclusions = new java.util.HashSet<>();

        for (RuleRepositoryBinding binding : bindings) {
            RuleSet ruleSet = ruleSetRepository.findById(
                    binding.getRuleSetId()).orElse(null);
            if (ruleSet == null || ruleSet.getStatus() != RuleSetStatus.ACTIVE) {
                continue;
            }
            List<RuleSetItem> items = itemRepository
                    .findByRuleSetIdOrderByPositionAscIdAsc(ruleSet.getId());
            for (RuleSetItem item : items) {
                if (!item.isEnabled()) {
                    continue;
                }
                RuleDefinition definition = definitionRepository
                        .findById(item.getRuleDefinitionId()).orElse(null);
                if (definition == null
                        || !isResolvableStatus(definition.getStatus())) {
                    continue;
                }
                Candidate candidate = new Candidate(definition,
                        item.getSeverityOverride() == null
                                ? definition.getSeverity()
                                : item.getSeverityOverride(),
                        ruleSet.getId());
                Candidate winner = winners.putIfAbsent(
                        definition.getRuleKey(), candidate);
                if (winner != null) {
                    // REV 3 §6.4: a SHADOWED exclusion records the source
                    // of the winning rule set, not the set that lost.
                    addExclusion(exclusions, seenExclusions,
                            new RulePayloadExclusion(
                                    definition.getRuleKey(),
                                    definition.getVersion(),
                                    winner.sourceRuleSetId(),
                                    RuleExclusionReason.SHADOWED));
                }
            }
        }

        List<ResolvedRule> included = new ArrayList<>();
        int totalText = 0;
        for (Candidate candidate : winners.values()) {
            ResolvedRule rule;
            try {
                rule = toResolved(candidate);
            } catch (InvalidRuleContentException error) {
                addExclusion(exclusions, seenExclusions,
                        exclusion(candidate,
                                RuleExclusionReason.INVALID_RULE));
                log.error("Rule {} v{} is invalid and excluded from "
                                + "resolution: {}",
                        candidate.definition().getRuleKey(),
                        candidate.definition().getVersion(), error.reason());
                continue;
            }
            String invalid = invalidReason(rule);
            if (invalid != null) {
                addExclusion(exclusions, seenExclusions,
                        exclusion(rule, RuleExclusionReason.INVALID_RULE));
                log.error("Rule {} v{} is invalid and excluded from "
                                + "resolution: {}",
                        rule.ruleKey(), rule.ruleVersion(), invalid);
                continue;
            }
            String limit = limitViolation(rule);
            if (limit != null) {
                addExclusion(exclusions, seenExclusions,
                        exclusion(rule, RuleExclusionReason.LIMIT_EXCEEDED));
                log.warn("Rule {} v{} excluded from resolution: {}",
                        rule.ruleKey(), rule.ruleVersion(), limit);
                continue;
            }
            if (included.size() >= properties.maxRules()) {
                addExclusion(exclusions, seenExclusions,
                        exclusion(rule,
                                RuleExclusionReason.RULE_COUNT_EXCEEDED));
                continue;
            }
            int ruleLength = RuleCanonicalizer.budgetLength(rule.payloadItem());
            if (totalText + ruleLength > properties.maxTotalChars()) {
                addExclusion(exclusions, seenExclusions,
                        exclusion(rule,
                                RuleExclusionReason.TOTAL_TEXT_EXCEEDED));
                continue;
            }
            totalText += ruleLength;
            included.add(rule);
        }

        included.sort((left, right) ->
                left.ruleKey().compareTo(right.ruleKey()));
        boolean degraded = exclusions.stream()
                .anyMatch(item -> DEGRADING_REASONS.contains(item.reason()));
        String status = degraded
                ? RuleSnapshotStatus.DEGRADED.name()
                : RuleSnapshotStatus.READY.name();
        List<RulePayloadItem> payloadItems =
                included.stream().map(ResolvedRule::payloadItem).toList();
        String hash = RuleCanonicalizer.hash(payloadItems);
        return new Resolution(included, List.copyOf(exclusions), hash, status);
    }

    /**
     * ACTIVE and DEPRECATED are both resolvable (REV 3 §5.3 / §6.2).
     * Lifecycle status is a recommendation signal, not a resolution
     * switch; deprecating a rule must not silently empty existing sets.
     */
    private static boolean isResolvableStatus(RuleStatus status) {
        return status == RuleStatus.ACTIVE || status == RuleStatus.DEPRECATED;
    }

    private String invalidReason(ResolvedRule rule) {
        if (rule.ruleKey() == null || rule.ruleKey().length() > 64
                || !RuleValidationService.RULE_KEY.matcher(
                rule.ruleKey()).matches()) {
            return "rule_key";
        }
        if (rule.ruleVersion() < 1) {
            return "rule_version";
        }
        if (rule.title() == null || rule.title().isBlank()
                || rule.description() == null || rule.description().isBlank()
                || rule.category() == null || rule.severity() == null) {
            return "required_field";
        }
        if (rule.detectionType() == RuleDetectionType.PATTERN) {
            if (!properties.patternEnabled()) {
                return "pattern_disabled";
            }
            if (!RulePatternValidator.validate(rule.pattern()).valid()) {
                return "pattern";
            }
        } else if (rule.detectionType() == RuleDetectionType.PROMPT) {
            if (rule.pattern() != null) {
                return "detection_type";
            }
        } else {
            return "detection_type";
        }
        if (rule.instruction() == null || rule.instruction().isBlank()) {
            return "instruction";
        }
        if (rule.languages().isEmpty()
                || !SUPPORTED_LANGUAGES.containsAll(rule.languages())
                || (rule.languages().contains("ANY")
                && rule.languages().size() > 1)) {
            return "languages";
        }
        return null;
    }

    private String limitViolation(ResolvedRule rule) {
        if (rule.title().length() > properties.maxTitleChars()) {
            return "title";
        }
        if (rule.description().length() > properties.maxDescriptionChars()) {
            return "description";
        }
        if (rule.instruction() != null
                && rule.instruction().length()
                > properties.maxInstructionChars()) {
            return "instruction";
        }
        if (rule.pathGlobs().size() > properties.maxPathGlobs()) {
            return "path_globs";
        }
        return null;
    }

    /**
     * REV 3.2 D1: the exclusion identity is
     * {@code (rule_key, rule_version, reason)}. An identical SHADOWED tuple
     * is recorded once; distinct versions remain distinct exclusions.
     */
    private static void addExclusion(List<RulePayloadExclusion> exclusions,
                                     java.util.Set<String> seen,
                                     RulePayloadExclusion exclusion) {
        String identity = exclusion.ruleKey() + "#" + exclusion.ruleVersion()
                + "#" + exclusion.reason();
        if (seen.add(identity)) {
            exclusions.add(exclusion);
        }
    }

    private static RulePayloadExclusion exclusion(ResolvedRule rule,
                                                   String reason) {
        return new RulePayloadExclusion(rule.ruleKey(), rule.ruleVersion(),
                rule.sourceRuleSetId(), reason);
    }

    private static RulePayloadExclusion exclusion(Candidate candidate,
                                                   String reason) {
        return new RulePayloadExclusion(
                candidate.definition().getRuleKey(),
                candidate.definition().getVersion(),
                candidate.sourceRuleSetId(), reason);
    }

    private ResolvedRule toResolved(Candidate candidate) {
        RuleDefinition definition = candidate.definition();
        return new ResolvedRule(
                definition.getRuleKey(),
                definition.getVersion(),
                definition.getCategory(),
                candidate.severity(),
                splitLanguages(definition.getLanguages()),
                readStringList(definition.getPathGlobsJson(),
                        "path_globs_json"),
                definition.getDetectionType(),
                definition.getTitle(),
                definition.getDescription(),
                definition.getInstruction(),
                definition.getPattern(),
                readStringList(definition.getReferencesJson(),
                        "references_json"),
                candidate.sourceRuleSetId(),
                definition.getId());
    }

    private List<String> splitLanguages(String languages) {
        if (languages == null || languages.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(languages.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    /**
     * A stored list column that cannot be parsed is an illegal rule, not
     * an empty list: silently dropping path filters would widen a rule's
     * applicability. The whole rule is excluded as INVALID_RULE.
     */
    private List<String> readStringList(String json, String field) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> values = objectMapper.readValue(json, STRING_LIST);
            return values == null ? List.of() : List.copyOf(values);
        } catch (Exception error) {
            throw new InvalidRuleContentException(field + "_unreadable");
        }
    }

    public record ResolvedRule(
            String ruleKey,
            int ruleVersion,
            RuleCategory category,
            RuleSeverity severity,
            List<String> languages,
            List<String> pathGlobs,
            RuleDetectionType detectionType,
            String title,
            String description,
            String instruction,
            String pattern,
            List<String> references,
            long sourceRuleSetId,
            long ruleDefinitionId) {

        public RulePayloadItem payloadItem() {
            return new RulePayloadItem(ruleKey, ruleVersion,
                    category.name(), severity.name(), languages, pathGlobs,
                    detectionType.name(), title, description, instruction,
                    pattern, references);
        }
    }

    public record Resolution(
            List<ResolvedRule> items,
            List<RulePayloadExclusion> exclusions,
            String hash,
            String status) {

        public int ruleCount() {
            return items.size();
        }

        public int excludedCount() {
            return exclusions.size();
        }

        public boolean degraded() {
            return RuleSnapshotStatus.DEGRADED.name().equals(status);
        }
    }

    private record Candidate(RuleDefinition definition,
                             RuleSeverity severity,
                             long sourceRuleSetId) {
    }

    /**
     * Internal marker for stored content that cannot be converted into a
     * safe {@link RulePayloadItem}. Carrying no stack trace keeps the
     * resolution path cheap; the reason code is logged by the caller.
     */
    private static final class InvalidRuleContentException
            extends RuntimeException {

        private final String reason;

        private InvalidRuleContentException(String reason) {
            super(reason, null, false, false);
            this.reason = reason;
        }

        private String reason() {
            return reason;
        }
    }
}
