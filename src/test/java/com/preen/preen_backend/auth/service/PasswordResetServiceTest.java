package com.preen.preen_backend.auth.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.auth.entity.PasswordResetToken;
import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.entity.UserCredentials;
import com.preen.preen_backend.auth.event.SecurityNoticeEvent;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.PasswordResetTokenRepository;
import com.preen.preen_backend.auth.repository.RedisLoginSessionRepository;
import com.preen.preen_backend.auth.repository.UserCredentialsRepository;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.util.RateLimiter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 이메일 비밀번호 재설정이 앱 승인 로그인을 해지하는지 확인하는 단위 테스트 */
class PasswordResetServiceTest {

    private static final long USER_ID = 7L;
    private static final String TOKEN = "a".repeat(43);
    private static final String NEW_PASSWORD = "NewPass123!";
    private static final Instant NOW = Instant.parse("2026-12-10T03:00:00Z");

    private final UserPersonalInfoRepository personalInfo = mock(UserPersonalInfoRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UserCredentialsRepository credentials = mock(UserCredentialsRepository.class);
    private final PasswordResetTokenRepository resetTokens = mock(PasswordResetTokenRepository.class);
    private final AuthHashService hashes = mock(AuthHashService.class);
    private final EmailService emailService = mock(EmailService.class);
    private final RateLimiter rateLimiter = mock(RateLimiter.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final RedisLoginSessionRepository sessions = mock(RedisLoginSessionRepository.class);
    private final PasswordlessX1280Service x1280 = mock(PasswordlessX1280Service.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final User user = mock(User.class);
    private PasswordResetService service;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(personalInfo, users, credentials, resetTokens, hashes,
                Clock.fixed(NOW, ZoneOffset.UTC), emailService, rateLimiter, passwordEncoder, sessions, x1280, events);
        when(hashes.hash(TOKEN)).thenReturn("token-hash");
        when(resetTokens.findByTokenHash("token-hash"))
                .thenReturn(Optional.of(new PasswordResetToken(USER_ID, "token-hash", NOW.plusSeconds(600))));
        when(credentials.findForUpdate(USER_ID))
                .thenReturn(Optional.of(UserCredentials.create(USER_ID, "old-hash", NOW.minusSeconds(3600))));
        when(user.isActive()).thenReturn(true);
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode(NEW_PASSWORD)).thenReturn("new-hash");
    }

    @Test
    @DisplayName("앱 승인 로그인 회원이 이메일로 비밀번호를 재설정하면 해지하고 알림 이벤트를 남긴다")
    void withdrawsPasswordless() {
        when(x1280.isRegistered(USER_ID)).thenReturn(true);

        service.changePassword(TOKEN, NEW_PASSWORD);

        verify(x1280).withdraw(USER_ID);
        verify(sessions).deleteByUserId(USER_ID);
        verify(events).publishEvent(new SecurityNoticeEvent(USER_ID, SecurityNoticeEvent.Kind.PASSWORD_RESET));
    }

    @Test
    @DisplayName("앱 승인 로그인을 쓰지 않는 회원은 해지를 호출하지 않는다")
    void notRegistered() {
        when(x1280.isRegistered(USER_ID)).thenReturn(false);

        service.changePassword(TOKEN, NEW_PASSWORD);

        verify(x1280, never()).withdraw(anyLong());
    }

    @Test
    @DisplayName("인증 서버 해지가 실패하면 재설정도 실패한다 (트랜잭션 롤백)")
    void withdrawFails() {
        when(x1280.isRegistered(USER_ID)).thenReturn(true);
        doThrow(new BusinessException(AuthErrorCode.PASSWORDLESS_UNAVAILABLE)).when(x1280).withdraw(USER_ID);

        assertThrows(BusinessException.class, () -> service.changePassword(TOKEN, NEW_PASSWORD));
        verify(sessions, never()).deleteByUserId(anyLong());
    }
}
