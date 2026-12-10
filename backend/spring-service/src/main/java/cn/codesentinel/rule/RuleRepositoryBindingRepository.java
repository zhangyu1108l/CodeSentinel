package cn.codesentinel.rule;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RuleRepositoryBindingRepository
        extends JpaRepository<RuleRepositoryBinding, Long> {

    Optional<RuleRepositoryBinding> findByRepositoryIdAndRuleSetId(
            Long repositoryId, Long ruleSetId);

    List<RuleRepositoryBinding>
    findByRepositoryIdAndEnabledTrueOrderByPriorityAscRuleSetIdAsc(
            Long repositoryId);

    List<RuleRepositoryBinding> findByRepositoryIdOrderByPriorityAscRuleSetIdAsc(
            Long repositoryId);

    @Modifying
    @Query("delete from RuleRepositoryBinding b "
            + "where b.repositoryId = :repositoryId and b.ruleSetId = :ruleSetId")
    void deleteBinding(@Param("repositoryId") Long repositoryId,
                       @Param("ruleSetId") Long ruleSetId);
}
