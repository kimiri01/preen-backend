package com.preen.preen_backend.auth.repository;

import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

// 해지 재확인(앱 승인) 요청과 등록 진행 표시를 Redis에 잠시 저장한다.
@Repository
@RequiredArgsConstructor
public class PasswordlessWithdrawalRepository {
    private static final String WITHDRAWAL_PREFIX = "auth:passwordless:withdrawal:";
    private static final String REGISTERING_PREFIX = "auth:passwordless:registering:";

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

    // 현재 비밀번호를 확인하고 QR을 받은 회원만 등록을 완료할 수 있도록 표시를 남긴다.
    public void markRegistering(long userId, Duration ttl) {
        redis.opsForValue().set(REGISTERING_PREFIX + userId, "1", ttl);
    }

    // 등록 진행 표시를 지운다. 표시가 있었을 때만 true다.
    public boolean consumeRegistering(long userId) {
        return Boolean.TRUE.equals(redis.delete(REGISTERING_PREFIX + userId));
    }

    public record PendingWithdrawal(long userId, boolean approved, String sessionId) {}
}
