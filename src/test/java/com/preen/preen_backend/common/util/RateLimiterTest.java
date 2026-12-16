package com.preen.preen_backend.common.util;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.exception.CommonErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// 제한 경계와 저장소 장애 시 응답을 확인합니다.
class RateLimiterTest {
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final RateLimiter limiter = new RateLimiter(redis);

    @Test
    void allowsLastRequestAndRejectsNext() {
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(), anyList()))
                .thenReturn(10L, 11L);
        limiter.check("login:ip:192.0.2.1", 10);
        var error = assertThrows(BusinessException.class, () -> limiter.check("login:ip:192.0.2.1", 10));
        assertEquals(CommonErrorCode.TOO_MANY_REQUESTS, error.getErrorCode());
    }

    @Test
    void outageIsNotReportedAsQuotaExceeded() {
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(), anyList()))
                .thenThrow(new RedisConnectionFailureException("offline"));
        var error = assertThrows(BusinessException.class, () -> limiter.check("signup:test", 10));
        assertEquals(CommonErrorCode.RATE_LIMIT_UNAVAILABLE, error.getErrorCode());
    }
}
