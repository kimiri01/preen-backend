
package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.repository.RedisLoginSessionRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.data.domain.PageRequest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WithdrawalSessionCleanupSchedulerTest {

    private final UserRepository users =
            mock(UserRepository.class);

    private final RedisLoginSessionRepository sessions =
            mock(RedisLoginSessionRepository.class);

    private final Instant now =
            Instant.parse("2026-12-07T01:00:00Z");

    private final Clock clock =
            Clock.fixed(now, ZoneOffset.UTC);

    private final Instant since =
            now.minus(Duration.ofDays(14));

    private final PageRequest page =
            PageRequest.of(0, 100);

    private WithdrawalSessionCleanupScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new WithdrawalSessionCleanupScheduler(
                users,
                sessions,
                clock
        );
    }

    // 탈퇴 회원이 없으면 Redis를 변경하지 않습니다.
    @Test
    void skipsCleanupWhenNoWithdrawnUsers() {
        when(users.findWithdrawnUserIds(since, 0L, page))
                .thenReturn(List.of());

        scheduler.cleanupWithdrawnSessions();

        verifyNoInteractions(sessions);
    }

    // 탈퇴 회원의 Redis 세션을 정리합니다.
    @Test
    void cleansUpWithdrawnUserSessions() {
        when(users.findWithdrawnUserIds(since, 0L, page))
                .thenReturn(List.of(1L, 2L, 3L));

        scheduler.cleanupWithdrawnSessions();

        verify(sessions).deleteByUserId(1L);
        verify(sessions).deleteByUserId(2L);
        verify(sessions).deleteByUserId(3L);
    }

    // Redis 장애가 발생하면 다음 실행에서 다시 처리합니다.
    @Test
    void retriesCleanupOnNextExecution() {
        when(users.findWithdrawnUserIds(since, 0L, page))
                .thenReturn(List.of(1L, 2L));

        doThrow(new DataRetrievalFailureException(
                "Test Redis failure"))
                .doNothing()
                .when(sessions).deleteByUserId(1L);

        assertDoesNotThrow(
                scheduler::cleanupWithdrawnSessions);

        verify(sessions, never()).deleteByUserId(2L);

        assertDoesNotThrow(
                scheduler::cleanupWithdrawnSessions);

        verify(sessions, times(2)).deleteByUserId(1L);
        verify(sessions).deleteByUserId(2L);
    }

    // 이미 정리한 회원도 안전하게 다시 처리할 수 있습니다.
    @Test
    void allowsRepeatedCleanup() {
        when(users.findWithdrawnUserIds(since, 0L, page))
                .thenReturn(List.of(1L));

        scheduler.cleanupWithdrawnSessions();
        scheduler.cleanupWithdrawnSessions();

        verify(sessions, times(2)).deleteByUserId(1L);
    }

    // 탈퇴 회원이 100명을 넘으면 다음 묶음을 조회합니다.
    @Test
    void processesMultipleBatches() {
        List<Long> firstBatch =
                LongStream.rangeClosed(1, 100)
                        .boxed()
                        .toList();

        when(users.findWithdrawnUserIds(since, 0L, page))
                .thenReturn(firstBatch);

        when(users.findWithdrawnUserIds(since, 100L, page))
                .thenReturn(List.of(101L, 102L));

        scheduler.cleanupWithdrawnSessions();

        verify(users).findWithdrawnUserIds(
                since, 100L, page);

        verify(sessions, times(102))
                .deleteByUserId(anyLong());

        verify(sessions).deleteByUserId(101L);
        verify(sessions).deleteByUserId(102L);
    }
}
