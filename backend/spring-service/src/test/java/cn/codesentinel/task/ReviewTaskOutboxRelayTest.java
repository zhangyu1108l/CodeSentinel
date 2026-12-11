package cn.codesentinel.task;

import cn.codesentinel.config.ReviewOutboxProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReviewTaskOutboxRelayTest {

    private ReviewTaskOutboxRepository repository;
    private ReviewTaskProducer producer;
    private ReviewTaskOutboxRelay relay;

    @BeforeEach
    void setUp() {
        repository = mock(ReviewTaskOutboxRepository.class);
        producer = mock(ReviewTaskProducer.class);
        relay = new ReviewTaskOutboxRelay(repository, producer,
                new ReviewOutboxProperties(true, 1_000, 5, 3, 60_000));
    }

    @Test
    void shouldClaimPublishAndMarkPublished() {
        ReviewTaskOutbox row = row(1L, 7L, 0);
        when(repository.findByStatusOrderByIdAsc(eq(OutboxStatus.PENDING),
                eq(PageRequest.of(0, 5)))).thenReturn(List.of(row));
        when(repository.claim(anyLong(), any(LocalDateTime.class),
                eq(OutboxStatus.PUBLISHING), eq(OutboxStatus.PENDING)))
                .thenReturn(1);

        relay.publishPending();

        verify(producer).publishPayload("payload-1");
        verify(repository).markPublished(eq(1L), any(LocalDateTime.class),
                eq(OutboxStatus.PUBLISHED), eq(OutboxStatus.PUBLISHING));
        verify(repository, never()).markFailed(anyLong(), anyString(), any(),
                any());
    }

    @Test
    void shouldNotPublishWhenClaimIsLost() {
        ReviewTaskOutbox row = row(2L, 8L, 0);
        when(repository.findByStatusOrderByIdAsc(any(), any()))
                .thenReturn(List.of(row));
        when(repository.claim(anyLong(), any(LocalDateTime.class), any(),
                any())).thenReturn(0);

        relay.publishPending();

        verify(producer, never()).publishPayload(anyString());
        verify(repository, never()).markPublished(anyLong(), any(), any(),
                any());
        verify(repository, never()).markFailed(anyLong(), anyString(), any(),
                any());
    }

    @Test
    void shouldReturnRowToPendingWhenPublicationFails() {
        ReviewTaskOutbox row = row(3L, 9L, 2);
        when(repository.findByStatusOrderByIdAsc(any(), any()))
                .thenReturn(List.of(row));
        when(repository.claim(anyLong(), any(LocalDateTime.class), any(),
                any())).thenReturn(1);
        org.mockito.Mockito.doThrow(new RuntimeException("redis down"))
                .when(producer).publishPayload("payload-3");

        relay.publishPending();

        verify(repository).markFailed(eq(3L), eq("RuntimeException"),
                eq(OutboxStatus.PENDING), eq(OutboxStatus.PUBLISHING));
        verify(repository, never()).markPublished(anyLong(), any(), any(),
                any());
    }

    @Test
    void shouldRecoverStaleClaimsBeforeReadingPendingRows() {
        when(repository.recoverStaleClaims(any(LocalDateTime.class),
                eq(OutboxStatus.PENDING), eq(OutboxStatus.PUBLISHING)))
                .thenReturn(2);
        when(repository.findByStatusOrderByIdAsc(any(), any()))
                .thenReturn(List.of());

        relay.publishPending();

        verify(repository).recoverStaleClaims(any(LocalDateTime.class),
                eq(OutboxStatus.PENDING), eq(OutboxStatus.PUBLISHING));
    }

    @Test
    void shouldContinueWithRemainingRowsAfterOneFailure() {
        ReviewTaskOutbox first = row(4L, 10L, 0);
        ReviewTaskOutbox second = row(5L, 11L, 0);
        when(repository.findByStatusOrderByIdAsc(any(), any()))
                .thenReturn(List.of(first, second));
        when(repository.claim(anyLong(), any(LocalDateTime.class), any(),
                any())).thenReturn(1);
        org.mockito.Mockito.doThrow(new RuntimeException("redis down"))
                .when(producer).publishPayload("payload-4");

        relay.publishPending();

        verify(producer).publishPayload("payload-5");
        verify(repository).markPublished(eq(5L), any(LocalDateTime.class),
                eq(OutboxStatus.PUBLISHED), eq(OutboxStatus.PUBLISHING));
    }

    @Test
    void shouldNeverClaimAfterAlertThreshold() {
        ReviewTaskOutbox row = row(6L, 12L, 3);
        when(repository.findByStatusOrderByIdAsc(any(), any()))
                .thenReturn(List.of(row));
        when(repository.claim(anyLong(), any(LocalDateTime.class), any(),
                any())).thenReturn(1);
        org.mockito.Mockito.doThrow(new RuntimeException("redis down"))
                .when(producer).publishPayload("payload-6");

        relay.publishPending();

        // Rows are retained as PENDING; the relay never drops them.
        verify(repository).markFailed(eq(6L), eq("RuntimeException"),
                eq(OutboxStatus.PENDING), eq(OutboxStatus.PUBLISHING));
    }

    private static ReviewTaskOutbox row(long id, long taskId, int attempts) {
        ReviewTaskOutbox row = new ReviewTaskOutbox(taskId, "payload-" + id);
        org.springframework.test.util.ReflectionTestUtils.setField(row, "id",
                id);
        org.springframework.test.util.ReflectionTestUtils.setField(row,
                "attempts", attempts);
        return row;
    }
}
