package cn.codesentinel.rule;

import cn.codesentinel.persistence.UniqueKeyViolationClassifier;
import cn.codesentinel.review.ReviewPageResponse;
import cn.codesentinel.rule.dto.RuleDefinitionDetailResponse;
import cn.codesentinel.rule.dto.RuleDefinitionRequest;
import cn.codesentinel.rule.dto.RuleDefinitionResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Immutable rule catalog (REV 3 §5). Updates are append-only versions;
 * only the lifecycle status is mutable.
 */
@Service
public class RuleDefinitionService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_NAME_CHARS = 100;

    private static final TypeReference<List<String>> STRING_LIST =
            new TypeReference<>() {
            };

    private final RuleDefinitionRepository repository;
    private final RuleValidationService validationService;
    private final ObjectMapper objectMapper;

    public RuleDefinitionService(RuleDefinitionRepository repository,
                                 RuleValidationService validationService,
                                 ObjectMapper objectMapper) {
        this.repository = repository;
        this.validationService = validationService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public RuleDefinitionResponse create(RuleDefinitionRequest request) {
        RuleValidationService.NormalizedRule rule =
                validationService.validate(request);
        if (repository.existsByRuleKey(rule.ruleKey())) {
            throw RuleApiException.conflict("rule_key_conflict",
                    "rule key already exists");
        }
        RuleDefinition definition = toEntity(rule, 1, RuleStatus.ACTIVE);
        try {
            return toResponse(repository.saveAndFlush(definition));
        } catch (DataIntegrityViolationException error) {
            if (!UniqueKeyViolationClassifier.isUniqueKeyViolation(error)) {
                throw error;
            }
            throw RuleApiException.conflict("rule_key_conflict",
                    "rule key already exists");
        }
    }

    @Transactional
    public RuleDefinitionResponse appendVersion(String ruleKey,
                                                RuleDefinitionRequest request) {
        RuleDefinition latest = repository
                .findFirstByRuleKeyOrderByVersionDesc(ruleKey)
                .orElseThrow(() -> RuleApiException.notFound(
                        "rule_not_found", "rule does not exist"));
        if (request == null || request.expectedLatestVersion() == null
                || request.expectedLatestVersion() != latest.getVersion()) {
            throw RuleApiException.conflict("version_conflict",
                    "expected latest version does not match");
        }
        RuleValidationService.NormalizedRule rule =
                validationService.validate(request);
        if (!rule.ruleKey().equals(latest.getRuleKey())) {
            throw RuleApiException.invalid("rule_key", "mismatch");
        }
        RuleDefinition definition = toEntity(rule, latest.getVersion() + 1,
                latest.getStatus());
        try {
            return toResponse(repository.saveAndFlush(definition));
        } catch (DataIntegrityViolationException error) {
            if (!UniqueKeyViolationClassifier.isUniqueKeyViolation(error)) {
                throw error;
            }
            throw RuleApiException.conflict("version_conflict",
                    "version was appended concurrently");
        }
    }

    @Transactional(readOnly = true)
    public RuleDefinitionDetailResponse getDetail(String ruleKey) {
        List<RuleDefinition> versions = repository
                .findByRuleKeyOrderByVersionDesc(ruleKey);
        if (versions.isEmpty()) {
            throw RuleApiException.notFound("rule_not_found",
                    "rule does not exist");
        }
        return new RuleDefinitionDetailResponse(
                toResponse(versions.get(0)),
                versions.stream().map(this::toResponse).toList());
    }

    @Transactional(readOnly = true)
    public RuleDefinitionResponse getVersion(String ruleKey, int version) {
        return repository.findByRuleKeyAndVersion(ruleKey, version)
                .map(this::toResponse)
                .orElseThrow(() -> RuleApiException.notFound(
                        "rule_not_found", "rule version does not exist"));
    }

    @Transactional(readOnly = true)
    public ReviewPageResponse<RuleDefinitionResponse> list(
            String query, String category, String language, String status,
            int page, int size) {
        int effectivePage = Math.max(page, 1);
        int effectiveSize = size < 1 ? 20 : Math.min(size, MAX_PAGE_SIZE);
        RuleCategory categoryFilter = RuleCategory.parse(category);
        RuleStatus statusFilter = parseStatus(status);
        String queryFilter = query == null ? null
                : query.trim().toLowerCase(Locale.ROOT);
        String languageFilter = language == null ? null
                : language.trim().toUpperCase(Locale.ROOT);

        Map<String, RuleDefinition> latestByKey = new LinkedHashMap<>();
        for (RuleDefinition definition : repository
                .findAllByOrderByRuleKeyAscVersionDesc()) {
            latestByKey.putIfAbsent(definition.getRuleKey(), definition);
        }
        List<RuleDefinitionResponse> filtered = new ArrayList<>();
        for (RuleDefinition definition : latestByKey.values()) {
            if (queryFilter != null && !queryFilter.isEmpty()
                    && !definition.getRuleKey().toLowerCase(Locale.ROOT)
                    .contains(queryFilter)
                    && !definition.getTitle().toLowerCase(Locale.ROOT)
                    .contains(queryFilter)) {
                continue;
            }
            if (categoryFilter != null
                    && definition.getCategory() != categoryFilter) {
                continue;
            }
            if (statusFilter != null && definition.getStatus() != statusFilter) {
                continue;
            }
            if (languageFilter != null && !languageFilter.isEmpty()) {
                List<String> languages = split(definition.getLanguages());
                if (!languages.contains(languageFilter)
                        && !languages.contains("ANY")) {
                    continue;
                }
            }
            filtered.add(toResponse(definition));
        }
        int from = Math.min((effectivePage - 1) * effectiveSize,
                filtered.size());
        int to = Math.min(from + effectiveSize, filtered.size());
        List<RuleDefinitionResponse> items = filtered.subList(from, to);
        int totalPages = (int) Math.ceil(
                filtered.size() / (double) effectiveSize);
        return new ReviewPageResponse<>(List.copyOf(items), effectivePage,
                effectiveSize, filtered.size(), totalPages,
                effectivePage < totalPages);
    }

    @Transactional
    public RuleDefinitionResponse changeStatus(String ruleKey,
                                               String statusValue) {
        RuleStatus status = parseStatus(statusValue);
        if (status == null) {
            throw RuleApiException.invalid("status", "unsupported");
        }
        List<RuleDefinition> versions = repository
                .findByRuleKeyOrderByVersionDesc(ruleKey);
        if (versions.isEmpty()) {
            throw RuleApiException.notFound("rule_not_found",
                    "rule does not exist");
        }
        for (RuleDefinition definition : versions) {
            definition.setStatus(status);
        }
        repository.saveAll(versions);
        return toResponse(versions.get(0));
    }

    private RuleDefinition toEntity(RuleValidationService.NormalizedRule rule,
                                    int version, RuleStatus status) {
        return new RuleDefinition(rule.ruleKey(), version, rule.category(),
                rule.severity(), String.join(",", rule.languages()),
                serialize(rule.pathGlobs()), rule.detectionType(),
                rule.title(), rule.description(), rule.instruction(),
                rule.pattern(), serialize(rule.references()), status);
    }

    private RuleDefinitionResponse toResponse(RuleDefinition definition) {
        return new RuleDefinitionResponse(
                definition.getId(), definition.getRuleKey(),
                definition.getVersion(), definition.getCategory().name(),
                definition.getSeverity().name(),
                split(definition.getLanguages()),
                readList(definition.getPathGlobsJson()),
                definition.getDetectionType().name(),
                definition.getTitle(), definition.getDescription(),
                definition.getInstruction(), definition.getPattern(),
                readList(definition.getReferencesJson()),
                definition.getStatus().name(), definition.getCreatedAt());
    }

    private String serialize(List<String> values) {
        try {
            return objectMapper.writeValueAsString(values);
        } catch (Exception error) {
            throw new IllegalStateException("Failed to serialize rule list",
                    error);
        }
    }

    private List<String> readList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> values = objectMapper.readValue(json, STRING_LIST);
            return values == null ? List.of() : List.copyOf(values);
        } catch (Exception error) {
            return List.of();
        }
    }

    private static List<String> split(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(value.split(","))
                .map(String::trim).filter(item -> !item.isEmpty()).toList();
    }

    private static RuleStatus parseStatus(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return RuleStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    static int maxNameChars() {
        return MAX_NAME_CHARS;
    }
}
