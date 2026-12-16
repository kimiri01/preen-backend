package com.preen.preen_backend.auth.controller;

import com.preen.preen_backend.auth.config.RefreshTokenCookie;
import com.preen.preen_backend.auth.service.AuthHashService;
import com.preen.preen_backend.auth.service.LoginSessionService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.exception.CommonErrorCode;
import com.preen.preen_backend.common.exception.GlobalExceptionHandler;
import com.preen.preen_backend.common.security.SecurityProperties;
import com.preen.preen_backend.common.util.RateLimiter;
import java.util.List;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import com.preen.preen_backend.auth.dto.LoginRequest;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 인증 전에 IP 및 이메일 조합별 제한을 적용하는지 검사합니다.
class LoginControllerTest {
    @Test
    void blocksBeforeAuthenticationUsingResolvedIpAndNormalizedEmail() throws Exception {
        var sessions = mock(LoginSessionService.class);
        var limiter = mock(RateLimiter.class);
        var hashes = mock(AuthHashService.class);
        when(hashes.hash("user@example.com")).thenReturn("digest");
        doThrow(new BusinessException(CommonErrorCode.TOO_MANY_REQUESTS))
                .when(limiter).check("login:pair:127.0.0.1:digest", 4);
        var controller = new LoginController(sessions, mock(RefreshTokenCookie.class),
                new SecurityProperties(List.of("https://preen.live")), limiter, hashes);
        var mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        mvc.perform(post("/api/auth/login").header("Origin", "https://preen.live")
                .header("X-Forwarded-For", "192.0.2.1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"User@example.com","password":"test"}
                        """))
                .andExpect(status().isTooManyRequests());
        verify(limiter).check("login:ip:127.0.0.1", 10);
        verifyNoInteractions(sessions);
    }

    @Test
    void logsOnlyMaskedIpTagsWhenEnabled() {
        var logger = (Logger) LoggerFactory.getLogger("preen.ipcheck");
        var previous = logger.getLevel();
        var events = new ListAppender<ILoggingEvent>();
        events.start();
        logger.addAppender(events);
        try {
            var hashes = mock(AuthHashService.class);
            when(hashes.hash("ip-check:192.0.2.1")).thenReturn("aaaaaaaaaaaa1234");
            when(hashes.hash("ip-check:192.0.2.2")).thenReturn("bbbbbbbbbbbb1234");
            var limiter = mock(RateLimiter.class);
            doThrow(new BusinessException(CommonErrorCode.TOO_MANY_REQUESTS))
                    .when(limiter).check("login:ip:192.0.2.1", 10);
            var controller = new LoginController(mock(LoginSessionService.class), mock(RefreshTokenCookie.class),
                    new SecurityProperties(List.of("https://preen.live")), limiter, hashes);
            var http = new MockHttpServletRequest();
            http.setRemoteAddr("192.0.2.1");
            http.addHeader("X-Forwarded-For", "192.0.2.2");
            var request = new LoginRequest("user@example.com", "test", false);
            logger.setLevel(Level.INFO);
            assertThrows(BusinessException.class, () -> controller.login("https://preen.live", http, request));
            assertTrue(events.list.isEmpty());
            logger.setLevel(Level.DEBUG);
            assertThrows(BusinessException.class, () -> controller.login("https://preen.live", http, request));
            assertEquals(1, events.list.size());
            assertEquals("LOGIN_IP_CHECK effective=aaaaaaaaaaaa remainingXff=bbbbbbbbbbbb",
                    events.list.getFirst().getFormattedMessage());
        } finally {
            logger.detachAppender(events);
            events.stop();
            logger.setLevel(previous);
        }
    }
}
