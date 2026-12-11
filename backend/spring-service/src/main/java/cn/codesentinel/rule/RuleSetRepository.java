package cn.codesentinel.rule;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RuleSetRepository extends JpaRepository<RuleSet, Long> {

    Optional<RuleSet> findByName(String name);

    List<RuleSet> findAllByOrderByIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from RuleSet s where s.id = :id")
    Optional<RuleSet> findByIdForUpdate(@Param("id") Long id);
}
