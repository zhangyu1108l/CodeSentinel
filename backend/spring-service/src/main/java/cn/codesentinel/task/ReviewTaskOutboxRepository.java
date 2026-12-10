package cn.codesentinel.task;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ReviewTaskOutboxRepository
        extends JpaRepository<ReviewTaskOutbox, Long> {

    Optional<ReviewTaskOutbox> findByTaskId(Long taskId);

    List<ReviewTaskOutbox> findByStatusOrderByIdAsc(OutboxStatus status,
                                                   Pageable pageable);

    @Modifying
    @Transactional
    @Query("update ReviewTaskOutbox o set o.status = :publishing, "
            + "o.claimedAt = :now where o.id = :id and o.status = :pending")
    int claim(@Param("id") Long id,
              @Param("now") LocalDateTime now,
              @Param("publishing") OutboxStatus publishing,
              @Param("pending") OutboxStatus pending);

    @Modifying
    @Transactional
    @Query("update ReviewTaskOutbox o set o.status = :published, "
            + "o.publishedAt = :now, o.claimedAt = null, o.lastError = null "
            + "where o.id = :id and o.status = :publishing")
    int markPublished(@Param("id") Long id,
                      @Param("now") LocalDateTime now,
                      @Param("published") OutboxStatus published,
                      @Param("publishing") OutboxStatus publishing);

    @Modifying
    @Transactional
    @Query("update ReviewTaskOutbox o set o.status = :pending, "
            + "o.attempts = o.attempts + 1, o.lastError = :error, "
            + "o.claimedAt = null where o.id = :id "
            + "and o.status = :publishing")
    int markFailed(@Param("id") Long id,
                   @Param("error") String error,
                   @Param("pending") OutboxStatus pending,
                   @Param("publishing") OutboxStatus publishing);

    @Modifying
    @Transactional
    @Query("update ReviewTaskOutbox o set o.status = :pending, "
            + "o.claimedAt = null where o.status = :publishing "
            + "and (o.claimedAt is null or o.claimedAt < :threshold)")
    int recoverStaleClaims(@Param("threshold") LocalDateTime threshold,
                           @Param("pending") OutboxStatus pending,
                           @Param("publishing") OutboxStatus publishing);
}
