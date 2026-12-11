package cn.codesentinel.rule;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RuleSnapshotRepository
        extends JpaRepository<RuleSnapshot, Long> {

    Optional<RuleSnapshot> findByTaskId(Long taskId);
}
