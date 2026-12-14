package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.config.AuthProperties;
import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.repository.RedisLoginSessionRepository;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.auth.service.LoginSessionService.SessionTokens;
import com.preen.preen_backend.common.security.AccessTokenIssuer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** 로그인·토큰 재발급이 만드는 리프레시 토큰의 형식을 확인한다. */
class LoginSessionServiceTest {
    private static final long USER_ID = 7L;
    // 회원 ID.세션 ID(UUID).쿠키 종류(s|p).랜덤 43자(base64url)
    private static final String TOKEN_FORMAT = "7\\.[a-f0-9-]{36}\\.%s\\.[A-Za-z0-9_-]{43}";

    private final Instant now = Instant.parse("2026-12-08T03:00:00Z");
    private final LoginAccountService accounts = mock(LoginAccountService.class);
    private final RedisLoginSessionRepository sessions = mock(RedisLoginSessionRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private LoginSessionService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        AuthHashService hashes = new AuthHashService(new AuthProperties(Duration.ofMinutes(5),
                Duration.ofSeconds(60), 5, Duration.ofMinutes(15),
                "test-only-secret-at-least-32-characters", "sender@example.com"));
        ObjectProvider<AccessTokenIssuer> tokenIssuer = mock(ObjectProvider.class);
        AccessTokenIssuer issuer = mock(AccessTokenIssuer.class);
        when(tokenIssuer.getObject()).thenReturn(issuer);
        when(issuer.issue(anyLong(), any(), anyString())).thenReturn("access-token");
        service = new LoginSessionService(accounts, sessions, hashes, users, mock(UserPersonalInfoRepository.class),
                tokenIssuer, Clock.fixed(now, ZoneOffset.UTC));

        User user = User.guest();
        ReflectionTestUtils.setField(user, "id", USER_ID);
        when(accounts.authenticate("guest@example.com", "password1!")).thenReturn(user);
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
        when(sessions.save(eq(USER_ID), any())).thenReturn(now.plus(Duration.ofDays(14)));
        when(sessions.rotateRefreshToken(eq(USER_ID), anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(now.plus(Duration.ofDays(14))));
    }

    @Test
    void loginAndRefreshIssueRefreshTokensInTheSameFormat() {
        SessionTokens login = service.login("guest@example.com", "password1!", true);
        assertTrue(login.refreshToken().matches(TOKEN_FORMAT.formatted("p")), login.refreshToken());

        // 방금 발급한 토큰을 재발급에 그대로 쓸 수 있고, 세션 ID는 같고 랜덤 부분만 바뀐다.
        SessionTokens refreshed = service.refresh(login.refreshToken());
        assertTrue(refreshed.refreshToken().matches(TOKEN_FORMAT.formatted("p")), refreshed.refreshToken());
        assertNotEquals(login.refreshToken(), refreshed.refreshToken());
        assertEquals(sessionIdOf(login.refreshToken()), sessionIdOf(refreshed.refreshToken()));
    }

    @Test
    void loginWithoutRememberMeIssuesSessionCookieToken() {
        SessionTokens login = service.login("guest@example.com", "password1!", false);

        assertTrue(login.refreshToken().matches(TOKEN_FORMAT.formatted("s")), login.refreshToken());
        assertFalse(login.rememberMe());
    }

    private static String sessionIdOf(String refreshToken) {
        return refreshToken.split("\\.")[1];
    }
}
