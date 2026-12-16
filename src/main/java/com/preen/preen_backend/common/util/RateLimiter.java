package com.preen.preen_backend.common.util;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.exception.CommonErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

// 모든 서버가 공유하는 식별자별 60초 요청 제한입니다.
@Component
@RequiredArgsConstructor
public class RateLimiter {
    private final StringRedisTemplate redis;

    // 최초 요청에만 만료 시간을 설정하고, 초과 요청은 기한을 연장하지 않습니다.
    private static final DefaultRedisScript<Long> COUNT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('EXPIRE', KEYS[1], 60) end
            return count
            """, Long.class);

    // Redis 장애 시 제한을 우회하지 않고 일시적인 서비스 오류로 응답합니다.
    public void check(String key, int limit) {
        Long count;
        try {
            count = redis.execute(COUNT, List.of(redisKey(key)));
        } catch (DataAccessException e) {
            throw new BusinessException(CommonErrorCode.RATE_LIMIT_UNAVAILABLE, e);
        }
        if (count == null) {
            throw new BusinessException(CommonErrorCode.RATE_LIMIT_UNAVAILABLE);
        }
        if (count > limit) {
            throw new BusinessException(CommonErrorCode.TOO_MANY_REQUESTS);
        }
    }

    // IP와 패스워드리스 로그인 토큰 원문을 Redis 키에 남기지 않습니다.
    private String redisKey(String key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return "preen:rate-limit:" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
