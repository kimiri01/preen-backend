package com.preen.preen_backend.auth.repository;

import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

// 승인을 기다리는 패스워드리스 로그인 요청을 loginToken별로 Redis에 잠시 저장한다.
@Repository
@RequiredArgsConstructor
public class PasswordlessLoginRepository {

    private static final String KEY_PREFIX = "auth:passwordless:login:";

    private final StringRedisTemplate redis;

    // 로그인 요청을 유효 시간 동안 저장한다. 값은 "회원ID|rememberMe|X1280 세션ID" 형식이다.
    public void save(String loginToken, PendingLogin login, Duration ttl) {
        String value = login.userId() + "|" + login.rememberMe() + "|" + login.sessionId();
        redis.opsForValue().set(KEY_PREFIX + loginToken, value, ttl);
    }

    // 저장된 로그인 요청을 찾는다. 만료되었거나 형식이 맞지 않으면 비어 있다.
    public Optional<PendingLogin> find(String loginToken) {
        String value = redis.opsForValue().get(KEY_PREFIX + loginToken);
        if (value == null) {
            return Optional.empty();
        }
        String[] parts = value.split("\\|", 3);
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            return Optional.of(new PendingLogin(Long.parseLong(parts[0]), Boolean.parseBoolean(parts[1]), parts[2]));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    // 로그인 요청을 지운다. 이번 호출이 실제로 지웠을 때만 true다 (승인 결과를 한 번만 쓰기 위해 사용).
    public boolean delete(String loginToken) {
        return Boolean.TRUE.equals(redis.delete(KEY_PREFIX + loginToken));
    }

    public record PendingLogin(long userId, boolean rememberMe, String sessionId) {}
}
