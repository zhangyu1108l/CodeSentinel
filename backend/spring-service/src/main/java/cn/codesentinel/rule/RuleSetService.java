package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.persistence.UniqueKeyViolationClassifier;
import cn.codesentinel.review.ReviewPageResponse;
import cn.codesentinel.rule.dto.RuleSetDetailResponse;
import cn.codesentinel.rule.dto.RuleSetItemResponse;
import cn.codesentinel.rule.dto.RuleSetItemsRequest;
import cn.codesentinel.rule.dto.RuleSetRequest;
import cn.codesentinel.rule.dto.RuleSetResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Rule set CRUD and full membership replacement (REV 3 §5 / §13.3).
 * Membership changes take effect immediately for future task snapshots;
 * existing snapshots are immutable.
 */
@Service
public class RuleSetService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_NAME_CHARS = 100;
    private static final int MAX_DESCRIPTION_CHARS = 500;

    private final RuleSetRepository ruleSetRepository;
    private final RuleSetItemRepository itemRepository;
    private final RuleDefinitionRepository definitionRepository;
    private final ReviewRulesProperties properties;

    public RuleSetService(RuleSetRepository ruleSetRepository,
                          RuleSetItemRepository itemRepository,
                          RuleDefinitionRepository definitionRepository,
                          ReviewRulesProperties properties) {
        this.ruleSetRepository = ruleSetRepository;
        this.itemRepository = itemRepository;
        this.definitionRepository = definitionRepository;
        this.properties = properties;
    }

    @Transactional
    public RuleSetResponse create(RuleSetRequest request) {
        if (request == null) {
            throw new RuleApiException(422, "invalid_rule_set", "body is required");
        }
        String name = text(request.name(), "name", MAX_NAME_CHARS, true);
        RuleScope scope = writableScope(request.scope());
        String description = text(request.description(), "description",
                MAX_DESCRIPTION_CHARS, false);
        if (ruleSetRepository.findByName(name).isPresent()) {
            throw RuleApiException.conflict("rule_set_name_conflict",
                    "rule set name already exists");
        }
        RuleSet ruleSet = new RuleSet(name, scope, description,
                RuleSetStatus.ACTIVE);
        try {
            return toResponse(ruleSetRepository.saveAndFlush(ruleSet));
        } catch (DataIntegrityViolationException error) {
            if (!UniqueKeyViolationClassifier.isUniqueKeyViolation(error)) {
                throw error;
            }
            throw RuleApiException.conflict("rule_set_name_conflict",
                    "rule set name already exists");
        }
    }

    @Transactional(readOnly = true)
    public ReviewPageResponse<RuleSetResponse> list(String scopeValue,
                                                    String statusValue,
                                                    int page, int size) {
        int effectivePage = Math.max(page, 1);
        int effectiveSize = size < 1 ? 20 : Math.min(size, MAX_PAGE_SIZE);
        RuleScope scope = parseScope(scopeValue);
        RuleSetStatus status = parseStatus(statusValue);
        List<RuleSetResponse> filtered = new ArrayList<>();
        for (RuleSet ruleSet : ruleSetRepository.findAllByOrderByIdAsc()) {
            if (scope != null && ruleSet.getScope() != scope) {
                continue;
            }
            if (status != null && ruleSet.getStatus() != status) {
                continue;
            }
            filtered.add(toResponse(ruleSet));
        }
        int from = Math.min((effectivePage - 1) * effectiveSize,
                filtered.size());
        int to = Math.min(from + effectiveSize, filtered.size());
        int totalPages = (int) Math.ceil(
                filtered.size() / (double) effectiveSize);
        return new ReviewPageResponse<>(List.copyOf(
                filtered.subList(from, to)), effectivePage, effectiveSize,
                filtered.size(), totalPages, effectivePage < totalPages);
    }

    @Transactional(readOnly = true)
    public RuleSetDetailResponse getDetail(Long id) {
        RuleSet ruleSet = ruleSetRepository.findById(id)
                .orElseThrow(() -> RuleApiException.notFound(
                        "rule_set_not_found", "rule set does not exist"));
        return toDetail(ruleSet);
    }

    @Transactional
    public RuleSetDetailResponse replaceItems(Long id,
                                              RuleSetItemsRequest request) {
        if (request == null || request.items() == null) {
            throw new RuleApiException(422, "invalid_rule_set", "items is required");
        }
        if (request.items().size() > properties.maxSetItems()) {
            throw new RuleApiException(422, "rule_limits_exceeded",
                    "too many rule set items");
        }
        RuleSet ruleSet = ruleSetRepository.findByIdForUpdate(id)
                .orElseThrow(() -> RuleApiException.notFound(
                        "rule_set_not_found", "rule set does not exist"));
        if (request.expectedRevision() == null
                || request.expectedRevision() != ruleSet.getRevision()) {
            throw RuleApiException.conflict("revision_conflict",
                    "expected revision does not match");
        }

        List<RuleSetItem> prepared = prepareItems(id, request.items());
        itemRepository.deleteByRuleSetId(id);
        itemRepository.flush();
        itemRepository.saveAll(prepared);
        itemRepository.flush();
        ruleSet.incrementRevision();
        RuleSet saved = ruleSetRepository.saveAndFlush(ruleSet);
        return toDetail(saved);
    }

    private List<RuleSetItem> prepareItems(Long ruleSetId,
                                           List<RuleSetItemsRequest.Item> items) {
        List<RuleSetItem> prepared = new ArrayList<>(items.size());
        Set<String> keys = new HashSet<>();
        int position = 0;
        for (RuleSetItemsRequest.Item item : items) {
            if (item == null) {
                throw new RuleApiException(422, "invalid_rule_set",
                        "items contains a null entry");
            }
            RuleDefinition definition = resolveDefinition(item);
            if (!keys.add(definition.getRuleKey())) {
                throw new RuleApiException(422, "invalid_rule_set",
                        "duplicate rule key: " + definition.getRuleKey());
            }
            RuleSeverity override = null;
            if (item.severityOverride() != null
                    && !item.severityOverride().isBlank()) {
                override = RuleSeverity.parse(item.severityOverride());
                if (override == null) {
                    throw new RuleApiException(422, "invalid_rule_set",
                            "severity_override", "unsupported",
                            "severity override is invalid");
                }
            }
            boolean enabled = item.enabled() == null || item.enabled();
            prepared.add(new RuleSetItem(ruleSetId, definition.getId(),
                    definition.getRuleKey(), position++, override, enabled));
        }
        return prepared;
    }

    private RuleDefinition resolveDefinition(RuleSetItemsRequest.Item item) {
        RuleDefinition definition;
        if (item.ruleDefinitionId() != null) {
            definition = definitionRepository.findById(item.ruleDefinitionId())
                    .orElseThrow(() -> RuleApiException.notFound(
                            "rule_not_found", "rule definition does not exist"));
        } else if (item.ruleKey() != null && !item.ruleKey().isBlank()) {
            definition = definitionRepository
                    .findFirstByRuleKeyOrderByVersionDesc(
                            item.ruleKey().trim())
                    .orElseThrow(() -> RuleApiException.notFound(
                            "rule_not_found", "rule does not exist"));
        } else {
            throw new RuleApiException(422, "invalid_rule_set", "items",
                    "missing_rule", "rule_key or rule_definition_id is required");
        }
        if (item.ruleKey() != null && !item.ruleKey().isBlank()
                && !definition.getRuleKey().equals(item.ruleKey().trim())) {
            throw new RuleApiException(422, "invalid_rule_set", "rule_key",
                    "mismatch", "rule key does not match the definition id");
        }
        return definition;
    }

    private RuleSetDetailResponse toDetail(RuleSet ruleSet) {
        List<RuleSetItemResponse> items = new ArrayList<>();
        for (RuleSetItem item : itemRepository
                .findByRuleSetIdOrderByPositionAscIdAsc(ruleSet.getId())) {
            RuleDefinition definition = definitionRepository
                    .findById(item.getRuleDefinitionId()).orElse(null);
            items.add(new RuleSetItemResponse(item.getId(), item.getRuleKey(),
                    item.getRuleDefinitionId(),
                    definition == null ? 0 : definition.getVersion(),
                    item.getPosition(),
                    item.getSeverityOverride() == null ? null
                            : item.getSeverityOverride().name(),
                    item.isEnabled()));
        }
        return new RuleSetDetailResponse(toResponse(ruleSet), items);
    }

    private static RuleSetResponse toResponse(RuleSet ruleSet) {
        return new RuleSetResponse(ruleSet.getId(), ruleSet.getName(),
                ruleSet.getScope().name(), ruleSet.getDescription(),
                ruleSet.getRevision(), ruleSet.getStatus().name(),
                ruleSet.getCreatedAt(), ruleSet.getUpdatedAt());
    }

    /**
     * TEAM is a reserved enum value and must not be writable (REV 3
     * §6.1 / §6.6, closeout finding #3). Read-side filters may still
     * accept it.
     */
    static RuleScope writableScope(String value) {
        RuleScope scope = parseScope(value);
        if (scope == null || scope == RuleScope.TEAM) {
            throw new RuleApiException(422, "invalid_scope", "scope",
                    "unsupported", "scope must be PROJECT or GLOBAL");
        }
        return scope;
    }

    static RuleScope parseScope(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return RuleScope.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    static RuleSetStatus parseStatus(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return RuleSetStatus.valueOf(
                    value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    private static String text(String value, String field, int maxChars,
                               boolean required) {
        if (value == null || value.isBlank()) {
            if (required) {
                throw new RuleApiException(422, "invalid_rule_set", field,
                        "required", field + " is required");
            }
            return null;
        }
        String normalized = RuleCanonicalizer.normalize(value.strip());
        if (normalized.length() > maxChars) {
            throw new RuleApiException(422, "invalid_rule_set", field,
                    "too_long", field + " is too long");
        }
        return normalized;
    }
}
