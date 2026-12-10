package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.gitrepo.RepositoryResolver;
import cn.codesentinel.gitrepo.TrackedRepository;
import cn.codesentinel.persistence.UniqueKeyViolationClassifier;
import cn.codesentinel.rule.dto.EffectiveRuleExclusion;
import cn.codesentinel.rule.dto.EffectiveRuleItem;
import cn.codesentinel.rule.dto.EffectiveRulesResponse;
import cn.codesentinel.rule.dto.RuleBindingRequest;
import cn.codesentinel.rule.dto.RuleBindingResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Repository-to-rule-set bindings and the read-only effective-rule
 * preview (REV 3 §6 / §13.4 / §13.5). Binding writes register the
 * repository; the preview never creates one.
 */
@Service
public class RuleBindingService {

    private final RuleRepositoryBindingRepository bindingRepository;
    private final RuleSetRepository ruleSetRepository;
    private final RepositoryResolver repositoryResolver;
    private final RuleResolutionService resolutionService;
    private final ReviewRulesProperties properties;

    public RuleBindingService(
            RuleRepositoryBindingRepository bindingRepository,
            RuleSetRepository ruleSetRepository,
            RepositoryResolver repositoryResolver,
            RuleResolutionService resolutionService,
            ReviewRulesProperties properties) {
        this.bindingRepository = bindingRepository;
        this.ruleSetRepository = ruleSetRepository;
        this.repositoryResolver = repositoryResolver;
        this.resolutionService = resolutionService;
        this.properties = properties;
    }

    @Transactional
    public RuleBindingResponse upsert(String owner, String repo, Long ruleSetId,
                                      RuleBindingRequest request) {
        RuleSet ruleSet = ruleSetRepository.findById(ruleSetId)
                .orElseThrow(() -> RuleApiException.notFound(
                        "rule_set_not_found", "rule set does not exist"));
        if (ruleSet.getStatus() != RuleSetStatus.ACTIVE) {
            throw new RuleApiException(409, "binding_conflict",
                    "rule set is not active");
        }
        if (ruleSet.getScope() == RuleScope.TEAM) {
            throw new RuleApiException(422, "invalid_scope", "scope",
                    "unsupported", "TEAM rule sets are not supported");
        }
        int priority = request == null || request.priority() == null
                ? ruleSet.getScope().defaultPriority()
                : request.priority();
        if (priority < 0 || priority > 999) {
            throw new RuleApiException(409, "binding_conflict", "priority",
                    "out_of_range", "priority must be between 0 and 999");
        }
        boolean enabled = request == null || request.enabled() == null
                || request.enabled();
        TrackedRepository repository =
                repositoryResolver.resolve(owner, repo);
        RuleRepositoryBinding binding = bindingRepository
                .findByRepositoryIdAndRuleSetId(repository.getId(), ruleSetId)
                .orElse(null);
        if (binding == null) {
            binding = new RuleRepositoryBinding(repository.getId(),
                    ruleSetId, priority, enabled);
            try {
                binding = bindingRepository.saveAndFlush(binding);
            } catch (DataIntegrityViolationException error) {
                if (!UniqueKeyViolationClassifier.isUniqueKeyViolation(error)) {
                    throw error;
                }
                binding = bindingRepository
                        .findByRepositoryIdAndRuleSetId(repository.getId(),
                                ruleSetId)
                        .orElseThrow(() -> error);
                binding.update(priority, enabled);
                binding = bindingRepository.saveAndFlush(binding);
            }
        } else {
            binding.update(priority, enabled);
            binding = bindingRepository.saveAndFlush(binding);
        }
        return toResponse(binding, repository, ruleSet);
    }

    @Transactional
    public void unbind(String owner, String repo, Long ruleSetId) {
        TrackedRepository repository = repositoryResolver.find(owner, repo);
        if (repository == null) {
            return;
        }
        bindingRepository.deleteBinding(repository.getId(), ruleSetId);
    }

    @Transactional(readOnly = true)
    public List<RuleBindingResponse> list(String owner, String repo) {
        TrackedRepository repository = repositoryResolver.find(owner, repo);
        if (repository == null) {
            return List.of();
        }
        List<RuleBindingResponse> responses = new ArrayList<>();
        for (RuleRepositoryBinding binding : bindingRepository
                .findByRepositoryIdOrderByPriorityAscRuleSetIdAsc(
                        repository.getId())) {
            RuleSet ruleSet = ruleSetRepository
                    .findById(binding.getRuleSetId()).orElse(null);
            if (ruleSet != null) {
                responses.add(toResponse(binding, repository, ruleSet));
            }
        }
        return List.copyOf(responses);
    }

    @Transactional(readOnly = true)
    public EffectiveRulesResponse effectiveRules(String owner, String repo) {
        TrackedRepository repository = repositoryResolver.find(owner, repo);
        if (repository == null) {
            throw RuleApiException.notFound("repository_not_found",
                    "repository is not registered");
        }
        RuleResolutionService.Resolution resolution =
                resolutionService.resolve(repository);
        List<EffectiveRuleItem> items = new ArrayList<>();
        for (RuleResolutionService.ResolvedRule rule : resolution.items()) {
            items.add(new EffectiveRuleItem(
                    rule.ruleKey(), rule.ruleVersion(), rule.category().name(),
                    rule.severity().name(), rule.languages(),
                    rule.pathGlobs(), rule.detectionType().name(),
                    rule.title(), rule.description(), rule.instruction(),
                    rule.pattern(), rule.references(),
                    rule.sourceRuleSetId()));
        }
        List<EffectiveRuleExclusion> excluded = new ArrayList<>();
        for (RulePayloadExclusion item : resolution.exclusions()) {
            excluded.add(new EffectiveRuleExclusion(item.ruleKey(),
                    item.ruleVersion(), item.sourceRuleSetId(),
                    item.reason()));
        }
        return new EffectiveRulesResponse(
                repository.getOwner() + "/" + repository.getRepo(),
                repository.getId(),
                ReviewRulesProperties.SCHEMA_VERSION,
                properties.resolutionPolicyVersion(),
                resolution.hash(),
                resolution.status(),
                resolution.ruleCount(),
                resolution.excludedCount(),
                items,
                excluded);
    }

    private static RuleBindingResponse toResponse(
            RuleRepositoryBinding binding, TrackedRepository repository,
            RuleSet ruleSet) {
        return new RuleBindingResponse(binding.getId(), repository.getId(),
                repository.getOwner(), repository.getRepo(), ruleSet.getId(),
                ruleSet.getName(), binding.getPriority(), binding.isEnabled());
    }
}
