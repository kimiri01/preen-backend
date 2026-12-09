package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.config.AuthProperties;
import com.preen.preen_backend.auth.entity.PasswordResetToken;
import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.entity.UserCredentials;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.PasswordResetTokenRepository;
import com.preen.preen_backend.auth.repository.RedisLoginSessionRepository;
import com.preen.preen_backend.auth.repository.UserCredentialsRepository;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.exception.ErrorCode;
import com.preen.preen_backend.common.util.RateLimiter;
import com.preen.preen_backend.common.util.TokenUtil;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 비밀번호 재설정(PasswordResetService.changePassword)의 정상 흐름과 오류 코드를 확인한다. */
class PasswordResetServiceTest {
    private static final long USER_ID = 7L;
    private static final String NEW_PASSWORD = "newPass123!";

    private final Instant now = Instant.parse("2026-12-08T03:00:00Z");
    private final AuthHashService hashes = new AuthHashService(new AuthProperties(Duration.ofMinutes(5),
            Duration.ofSeconds(60), 5, Duration.ofMinutes(15),
            "test-only-secret-at-least-32-characters", "sender@example.com"));
    private final UserRepository users = mock(UserRepository.class);
    private final UserCredentialsRepository credentials = mock(UserCredentialsRepository.class);
    private final PasswordResetTokenRepository resetTokens = mock(PasswordResetTokenRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final RedisLoginSessionRepository sessions = mock(RedisLoginSessionRepository.class);
    private PasswordResetService service;
    private String token;
    private PasswordResetToken resetToken;
    private UserCredentials accountCredentials;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(mock(UserPersonalInfoRepository.class), users, credentials, resetTokens,
                hashes, Clock.fixed(now, ZoneOffset.UTC), mock(EmailService.class), mock(RateLimiter.class),
                passwordEncoder, sessions);
        token = TokenUtil.randomToken();
        resetToken = new PasswordResetToken(USER_ID, hashes.hash(token), now.plus(Duration.ofMinutes(10)));
        accountCredentials = UserCredentials.create(USER_ID, "old-hash", now.minus(Duration.ofDays(30)));
        when(resetTokens.findByTokenHash(hashes.hash(token))).thenReturn(Optional.of(resetToken));
        when(credentials.findForUpdate(USER_ID)).thenReturn(Optional.of(accountCredentials));
        when(users.findById(USER_ID)).thenReturn(Optional.of(User.guest()));
        when(passwordEncoder.encode(NEW_PASSWORD)).thenReturn("new-hash");
    }

    @Test
    void changePasswordSavesNewPasswordUsesTokenAndLogsOutEverywhere() {
        service.changePassword(token, NEW_PASSWORD);

        assertEquals("new-hash", accountCredentials.getPasswordHash());
        assertEquals(now, accountCredentials.getPasswordChangedAt());
        assertEquals(now, resetToken.getUsedAt());
        verify(sessions).deleteByUserId(USER_ID);
    }

    @Test
    @DisplayName("비밀번호를 재설정하면 로그인 실패 횟수와 잠금이 초기화된다")
    void changePasswordClearsLoginFailureAndLock() {
        for (int i = 0; i < 5; i++) {
            accountCredentials.recordLoginFailure(now);
        }
        assertTrue(accountCredentials.isLoginLocked(now));

        service.changePassword(token, NEW_PASSWORD);

        assertEquals(0, accountCredentials.getFailedLoginCount());
        assertNull(accountCredentials.getLockedUntil());
        assertFalse(accountCredentials.isLoginLocked(now));
    }

    @Test
    void expiredTokenIsRejected() {
        PasswordResetToken expired = new PasswordResetToken(USER_ID, hashes.hash(token), now);
        when(resetTokens.findByTokenHash(hashes.hash(token))).thenReturn(Optional.of(expired));

        assertError(AuthErrorCode.PASSWORD_RESET_TOKEN_INVALID, token, NEW_PASSWORD);
        assertEquals("old-hash", accountCredentials.getPasswordHash());
    }

    @Test
    void malformedTokenIsRejectedWithoutLookup() {
        assertError(AuthErrorCode.PASSWORD_RESET_TOKEN_INVALID, "not-a-token", NEW_PASSWORD);
        verify(resetTokens, never()).findByTokenHash(anyString());
    }

    @Test
    void weakPasswordIsRejectedAndTokenStaysUnused() {
        assertError(AuthErrorCode.PASSWORD_INVALID, token, "onlyletters");
        assertNull(resetToken.getUsedAt());
        assertEquals("old-hash", accountCredentials.getPasswordHash());
    }

    @Test
    void sessionStoreFailureIsReportedAsUnavailable() {
        doThrow(new DataAccessResourceFailureException("redis down")).when(sessions).deleteByUserId(USER_ID);

        assertError(AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE, token, NEW_PASSWORD);
    }

    private void assertError(ErrorCode expected, String token, String newPassword) {
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.changePassword(token, newPassword));
        assertEquals(expected, error.getErrorCode());
    }
}
