package cn.codesentinel.rule;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RuleSnapshotItemRepository
        extends JpaRepository<RuleSnapshotItem, Long> {

    List<RuleSnapshotItem> findBySnapshotIdOrderByPositionAsc(Long snapshotId);

    Optional<RuleSnapshotItem> findBySnapshotIdAndRuleKey(Long snapshotId,
                                                          String ruleKey);
}
