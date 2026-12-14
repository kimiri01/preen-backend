package com.preen.preen_backend.auth.repository;

import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

// 해지 재확인(앱 승인) 요청을 Redis에 잠시 저장한다.
@Repository
@RequiredArgsConstructor
public class PasswordlessWithdrawalRepository {
    private static final String WITHDRAWAL_PREFIX = "auth:passwordless:withdrawal:";

    private final StringRedisTemplate redis;

    // 해지 재확인 요청을 저장한다. 값은 "회원ID|승인여부|X1280 세션ID" 형식이다.
    public void save(String token, PendingWithdrawal withdrawal, Duration ttl) {
        String value = withdrawal.userId() + "|" + withdrawal.approved() + "|" + withdrawal.sessionId();
        redis.opsForValue().set(WITHDRAWAL_PREFIX + token, value, ttl);
    }

    // 저장된 해지 재확인 요청을 찾는다. 만료되었거나 형식이 맞지 않으면 비어 있다.
    public Optional<PendingWithdrawal> find(String token) {
        String value = redis.opsForValue().get(WITHDRAWAL_PREFIX + token);
        if (value == null) {
            return Optional.empty();
        }
        String[] parts = value.split("\\|", 3);
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            return Optional.of(new PendingWithdrawal(Long.parseLong(parts[0]), Boolean.parseBoolean(parts[1]), parts[2]));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    // 이번 호출이 실제로 지웠을 때만 true다 (승인을 한 번만 쓰기 위해 사용).
    public boolean delete(String token) {
        return Boolean.TRUE.equals(redis.delete(WITHDRAWAL_PREFIX + token));
    }


    public record PendingWithdrawal(long userId, boolean approved, String sessionId) {}
}
