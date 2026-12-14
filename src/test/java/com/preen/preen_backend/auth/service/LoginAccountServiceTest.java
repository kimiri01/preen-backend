
package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.entity.UserCredentials;
import com.preen.preen_backend.auth.entity.UserPersonalInfo;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.UserCredentialsRepository;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.preen.preen_backend.auth.event.SecurityNoticeEvent;
import com.preen.preen_backend.auth.exception.LoginRejectedException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LoginAccountServiceTest {

    private static final long USER_ID = 1L;
    private static final String EMAIL = "test@example.com";
    private static final String EMAIL_HASH = "test-email-hash";
    private static final String PASSWORD = "TestPassword123!";
    private static final String PASSWORD_HASH = "test-password-hash";

    private final AuthHashService hashes =
            mock(AuthHashService.class);

    private final UserPersonalInfoRepository personalInfo =
            mock(UserPersonalInfoRepository.class);

    private final UserRepository users =
            mock(UserRepository.class);

    private final UserCredentialsRepository credentials =
            mock(UserCredentialsRepository.class);

    private final PasswordEncoder passwordEncoder =
            mock(PasswordEncoder.class);

    private final PasswordlessX1280Service x1280 =
            mock(PasswordlessX1280Service.class);

    private final CredentialChangeService credentialChanges =
            mock(CredentialChangeService.class);

    private final UserPersonalInfo info =
            mock(UserPersonalInfo.class);

    private final Instant now =
            Instant.parse("2026-12-07T01:00:00Z");

    private final Clock clock =
            Clock.fixed(now, ZoneOffset.UTC);

    private LoginAccountService service;
    private UserCredentials accountCredentials;
    private User user;

    @BeforeEach
    void setUp() {
        service = new LoginAccountService(
                hashes,
                personalInfo,
                users,
                credentials,
                passwordEncoder,
                clock,
                x1280,
                credentialChanges
        );

        user = User.guest();

        accountCredentials = UserCredentials.create(
                USER_ID, PASSWORD_HASH, now);

        when(hashes.hash(EMAIL))
                .thenReturn(EMAIL_HASH);

        when(personalInfo.findByEmailHash(EMAIL_HASH))
                .thenReturn(Optional.of(info));

        when(info.getUserId())
                .thenReturn(USER_ID);

        when(credentials.findForUpdate(USER_ID))
                .thenReturn(Optional.of(accountCredentials));

        when(users.findActiveForUpdate(USER_ID))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH))
                .thenReturn(true);
    }

    // 정상 회원은 기존 방식대로 로그인할 수 있습니다.
    @Test
    void authenticatesActiveUser() {
        assertSame(user, service.authenticate(EMAIL, PASSWORD));

        assertEquals(0, accountCredentials.getFailedLoginCount());
        assertNull(accountCredentials.getLockedUntil());
    }

    // 회원 탈퇴와 동일한 순서로 행을 잠급니다.
    @Test
    void locksCredentialsBeforeCheckingActiveUser() {
        service.authenticate(EMAIL, PASSWORD);

        var order = inOrder(credentials, users, passwordEncoder);

        order.verify(credentials).findForUpdate(USER_ID);
        order.verify(users).findActiveForUpdate(USER_ID);
        order.verify(passwordEncoder)
                .matches(PASSWORD, PASSWORD_HASH);
    }

    // 탈퇴한 회원은 로그인할 수 없습니다.
    @Test
    void rejectsWithdrawnUser() {
        when(users.findActiveForUpdate(USER_ID))
                .thenReturn(Optional.empty());

        var exception = assertThrows(
                BusinessException.class,
                () -> service.authenticate(EMAIL, PASSWORD));

        assertEquals(
                AuthErrorCode.INVALID_CREDENTIALS,
                exception.getErrorCode());

        verifyNoInteractions(passwordEncoder);
    }

    // 비밀번호가 틀리면 기존 로그인 실패 정책을 유지합니다.
    @Test
    void recordsIncorrectPasswordAttempt() {
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH))
                .thenReturn(false);

        var exception = assertThrows(
                BusinessException.class,
                () -> service.authenticate(EMAIL, PASSWORD));

        assertEquals(
                AuthErrorCode.INVALID_CREDENTIALS,
                exception.getErrorCode());

        assertEquals(1, accountCredentials.getFailedLoginCount());
    }

    // 비밀번호 입력 실패가 5회 누적되면 계정을 잠급니다.
    @Test
    void locksAccountAfterFiveFailures() {
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH))
                .thenReturn(false);

        for (int i = 0; i < 4; i++) {
            var exception = assertThrows(
                    BusinessException.class,
                    () -> service.authenticate(EMAIL, PASSWORD));

            assertEquals(
                    AuthErrorCode.INVALID_CREDENTIALS,
                    exception.getErrorCode());
        }

        var exception = assertThrows(
                BusinessException.class,
                () -> service.authenticate(EMAIL, PASSWORD));

        assertEquals(
                AuthErrorCode.ACCOUNT_LOCKED,
                exception.getErrorCode());

        assertTrue(accountCredentials.isLoginLocked(now));

        assertEquals(
                now.plusSeconds(600),
                accountCredentials.getLockedUntil());
    }

    // 잠긴 계정은 비밀번호가 맞아도 로그인할 수 없습니다.
    @Test
    void rejectsLockedAccount() {
        for (int i = 0; i < 5; i++) {
            accountCredentials.recordLoginFailure(now);
        }

        var exception = assertThrows(
                BusinessException.class,
                () -> service.authenticate(EMAIL, PASSWORD));

        assertEquals(
                AuthErrorCode.ACCOUNT_LOCKED,
                exception.getErrorCode());

        verifyNoInteractions(passwordEncoder);
    }


    // 일반 회원(NONE)은 X1280에 묻지 않고 로그인합니다.
    @Test
    void doesNotCallX1280ForNormalUser() {
        assertSame(user, service.authenticate(EMAIL, PASSWORD));

        verify(x1280, never()).isRegistered(anyLong());
    }

    // QR 스캔 후 완료 처리가 빠진 회원은 비밀번호를 난수화하고 로그인을 거절합니다.
    @Test
    void rejectsPendingUserRegisteredInX1280() {
        accountCredentials.startPasswordless();
        when(x1280.isRegistered(USER_ID)).thenReturn(true);

        LoginRejectedException error = assertThrows(LoginRejectedException.class,
                () -> service.authenticate(EMAIL, PASSWORD));

        assertEquals(AuthErrorCode.PASSWORDLESS_IN_USE, error.getErrorCode());
        verify(credentialChanges).changeToRandom(USER_ID, SecurityNoticeEvent.Kind.PASSWORDLESS_REGISTERED);
    }

    // QR만 받고 스캔하지 않은 회원은 로그인하고 NONE으로 되돌립니다.
    @Test
    void authenticatesPendingUserNotRegisteredInX1280() {
        accountCredentials.startPasswordless();
        when(x1280.isRegistered(USER_ID)).thenReturn(false);

        assertSame(user, service.authenticate(EMAIL, PASSWORD));

        assertFalse(accountCredentials.isPasswordlessPending());
        verify(credentialChanges, never()).changeToRandom(anyLong(), any());
    }

    // 비밀번호가 틀리면 X1280에 묻지 않습니다.
    @Test
    void doesNotCallX1280WhenPasswordIsWrong() {
        accountCredentials.startPasswordless();
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(false);

        assertThrows(LoginRejectedException.class, () -> service.authenticate(EMAIL, PASSWORD));

        verify(x1280, never()).isRegistered(anyLong());
    }
}
