
package com.preen.preen_backend.auth.repository;

import com.preen.preen_backend.auth.entity.User;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RedisLoginSessionRepositoryTest {

    private static final long USER_ID = 1L;
    private static final String SESSION_ID = "test-session";
    private static final String REDIS_KEY = "auth:session:1";

    private final StringRedisTemplate redis =
            mock(StringRedisTemplate.class);

    private final UserRepository users =
            mock(UserRepository.class);

    @SuppressWarnings("unchecked")
    private final HashOperations<String, Object, Object> hashes =
            mock(HashOperations.class);

    private RedisLoginSessionRepository sessions;

    @BeforeEach
    void setUp() {
        sessions = new RedisLoginSessionRepository(redis, users);

        when(redis.opsForHash()).thenReturn(hashes);
    }

    // 활성 회원의 유효한 세션은 허용합니다.
    @Test
    void acceptsActiveUserWithValidSession() {
        when(hashes.get(REDIS_KEY, "sessionId"))
                .thenReturn(SESSION_ID);

        when(users.findById(USER_ID))
                .thenReturn(Optional.of(User.guest()));

        assertTrue(sessions.isCurrentSession(USER_ID, SESSION_ID));
    }

    // Redis 세션이 남아 있어도 탈퇴 회원은 차단합니다.
    @Test
    void rejectsWithdrawnUserWithValidSession() {
        User user = User.guest();
        user.withdraw(Instant.parse("2026-12-03T01:00:00Z"));

        when(hashes.get(REDIS_KEY, "sessionId"))
                .thenReturn(SESSION_ID);

        when(users.findById(USER_ID))
                .thenReturn(Optional.of(user));

        assertFalse(sessions.isCurrentSession(USER_ID, SESSION_ID));
    }

    // 존재하지 않는 회원의 세션은 거절합니다.
    @Test
    void rejectsMissingUser() {
        when(hashes.get(REDIS_KEY, "sessionId"))
                .thenReturn(SESSION_ID);

        when(users.findById(USER_ID))
                .thenReturn(Optional.empty());

        assertFalse(sessions.isCurrentSession(USER_ID, SESSION_ID));
    }

    // 세션이 일치하지 않으면 DB를 조회하지 않습니다.
    @Test
    void rejectsMismatchedSession() {
        when(hashes.get(REDIS_KEY, "sessionId"))
                .thenReturn("another-session");

        assertFalse(sessions.isCurrentSession(USER_ID, SESSION_ID));

        verifyNoInteractions(users);
    }

    // 만료되거나 삭제된 세션을 거절합니다.
    @Test
    void rejectsMissingSession() {
        when(hashes.get(REDIS_KEY, "sessionId"))
                .thenReturn(null);

        assertFalse(sessions.isCurrentSession(USER_ID, SESSION_ID));

        verifyNoInteractions(users);
    }

    // Redis 장애를 정상 인증으로 처리하지 않습니다.
    @Test
    void propagatesRedisLookupFailure() {
        when(hashes.get(REDIS_KEY, "sessionId"))
                .thenThrow(new DataRetrievalFailureException(
                        "Test Redis failure"));

        assertThrows(
                DataRetrievalFailureException.class,
                () -> sessions.isCurrentSession(USER_ID, SESSION_ID));

        verifyNoInteractions(users);
    }

    // DB 장애를 정상 인증으로 처리하지 않습니다.
    @Test
    void propagatesUserLookupFailure() {
        when(hashes.get(REDIS_KEY, "sessionId"))
                .thenReturn(SESSION_ID);

        when(users.findById(USER_ID))
                .thenThrow(new DataRetrievalFailureException(
                        "Test database failure"));

        assertThrows(
                DataRetrievalFailureException.class,
                () -> sessions.isCurrentSession(USER_ID, SESSION_ID));
    }
}
