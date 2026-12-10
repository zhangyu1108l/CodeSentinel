package cn.codesentinel.rule;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RuleDefinitionRepository
        extends JpaRepository<RuleDefinition, Long> {

    boolean existsByRuleKey(String ruleKey);

    Optional<RuleDefinition> findFirstByRuleKeyOrderByVersionDesc(
            String ruleKey);

    List<RuleDefinition> findByRuleKeyOrderByVersionDesc(String ruleKey);

    Optional<RuleDefinition> findByRuleKeyAndVersion(String ruleKey,
                                                     int version);

    List<RuleDefinition> findAllByOrderByRuleKeyAscVersionDesc();
}
