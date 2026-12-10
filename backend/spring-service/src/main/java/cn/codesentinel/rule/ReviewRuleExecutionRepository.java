package cn.codesentinel.rule;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ReviewRuleExecutionRepository
        extends JpaRepository<ReviewRuleExecution, Long> {

    List<ReviewRuleExecution> findByTaskIdOrderByRuleKeyAsc(Long taskId);

    Optional<ReviewRuleExecution> findByTaskIdAndRuleKeyAndRuleVersion(
            Long taskId, String ruleKey, int ruleVersion);

    @Query(value = """
            SELECT rule_key AS ruleKey,
                   COUNT(*) AS executionCount,
                   CAST(COALESCE(SUM(finding_count), 0) AS SIGNED)
                       AS findingCount,
                   CAST(SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END)
                       AS SIGNED) AS failedCount,
                   CAST(SUM(CASE WHEN status = 'BUDGET_EXCLUDED'
                       THEN 1 ELSE 0 END) AS SIGNED) AS excludedCount
            FROM review_rule_execution
            GROUP BY rule_key
            ORDER BY rule_key
            """, nativeQuery = true)
    List<RuleStatisticsRow> findRuleStatistics();

    interface RuleStatisticsRow {

        String getRuleKey();

        Long getExecutionCount();

        Long getFindingCount();

        Long getFailedCount();

        Long getExcludedCount();
    }
}
