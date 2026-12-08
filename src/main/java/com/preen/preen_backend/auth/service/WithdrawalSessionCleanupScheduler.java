
package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.repository.RedisLoginSessionRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 탈퇴한 회원의 남아 있는 Redis 로그인 세션을 주기적으로 정리합니다.
@Slf4j
@Component
@RequiredArgsConstructor
public class WithdrawalSessionCleanupScheduler {

    private static final int BATCH_SIZE = 100;

    private static final Duration SESSION_LIFETIME =
            Duration.ofDays(14);

    private final UserRepository users;
    private final RedisLoginSessionRepository sessions;
    private final Clock clock;

    // Redis 세션 삭제에 실패한 탈퇴 회원을 다시 정리합니다.
    @Scheduled(
            fixedDelay = 60000,
            initialDelay = 60000
    )
    public void cleanupWithdrawnSessions() {
        Instant since = clock.instant().minus(SESSION_LIFETIME);

        long afterId = 0L;

        while (true) {
            List<Long> userIds = users.findWithdrawnUserIds(
                    since,
                    afterId,
                    PageRequest.of(0, BATCH_SIZE));

            if (userIds.isEmpty()) {
                return;
            }

            for (Long userId : userIds) {
                try {
                    sessions.deleteByUserId(userId);
                } catch (DataAccessException exception) {
                    log.warn(
                            "탈퇴 회원 Redis 세션 재정리 실패. userId={}",
                            userId);

                    return;
                }
            }

            afterId = userIds.getLast();

            if (userIds.size() < BATCH_SIZE) {
                return;
            }
        }
    }
}
