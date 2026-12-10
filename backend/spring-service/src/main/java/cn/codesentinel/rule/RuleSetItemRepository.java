package cn.codesentinel.rule;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RuleSetItemRepository extends JpaRepository<RuleSetItem, Long> {

    List<RuleSetItem> findByRuleSetIdOrderByPositionAscIdAsc(Long ruleSetId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from RuleSetItem i where i.ruleSetId = :ruleSetId")
    void deleteByRuleSetId(@Param("ruleSetId") Long ruleSetId);
}
