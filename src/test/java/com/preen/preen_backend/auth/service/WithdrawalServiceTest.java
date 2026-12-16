
package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.entity.UserCredentials;
import com.preen.preen_backend.auth.entity.UserPersonalInfo;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.RedisLoginSessionRepository;
import com.preen.preen_backend.auth.repository.UserCredentialsRepository;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.exception.CommonErrorCode;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.util.RateLimiter;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WithdrawalServiceTest {

    private static final long USER_ID = 1L;
    private static final String PASSWORD = "TestPassword123!";
    private static final String PASSWORD_HASH = "test-password-hash";

    private final UserRepository users =
            mock(UserRepository.class);

    private final UserCredentialsRepository credentials =
            mock(UserCredentialsRepository.class);

    private final RedisLoginSessionRepository sessions =
            mock(RedisLoginSessionRepository.class);

    private final PasswordEncoder passwordEncoder =
            mock(PasswordEncoder.class);

    private final UserPersonalInfoRepository personalInfo =
            mock(UserPersonalInfoRepository.class);

    private final UserCredentials accountCredentials =
            mock(UserCredentials.class);

    private final AuthenticatedUser principal =
            mock(AuthenticatedUser.class);

    private final Instant now =
            Instant.parse("2026-12-03T01:00:00Z");

    private final Clock clock =
            Clock.fixed(now, ZoneOffset.UTC);

    private WithdrawalService service;
    private User user;
    private UserPersonalInfo info;

    @BeforeEach
    void setUp() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(org.mockito.ArgumentMatchers.<org.springframework.data.redis.core.script.RedisScript<Long>>any(),
                org.mockito.ArgumentMatchers.anyList())).thenReturn(1L, 2L, 3L, 4L, 5L, 6L);
        service = new WithdrawalService(
                users,
                credentials,
                sessions,
                passwordEncoder,
                new RateLimiter(redis),
                clock,
                personalInfo
        );

        user = User.guest();

        ReflectionTestUtils.setField(user, "id", USER_ID);

        when(principal.userId()).thenReturn(USER_ID);

        when(credentials.findForUpdate(USER_ID))
                .thenReturn(Optional.of(accountCredentials));

        when(accountCredentials.getPasswordHash())
                .thenReturn(PASSWORD_HASH);

        when(users.findActiveForUpdate(USER_ID))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH))
                .thenReturn(true);

        info = UserPersonalInfo.create(
                USER_ID, "홍길동", "encrypted-email", "email-hash", null);

        when(personalInfo.findById(USER_ID))
                .thenReturn(Optional.of(info));

        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    // 올바른 비밀번호로 회원을 탈퇴 처리합니다.
    @Test
    void withdrawsActiveUser() {
        service.withdraw(principal, PASSWORD);

        assertEquals("WITHDRAWN", user.getStatus());
        assertEquals(now, user.getDeletedAt());
        assertFalse(user.isActive());

        // DB 커밋 전에는 Redis 세션을 삭제하지 않습니다.
        verifyNoInteractions(sessions);

        completeTransaction(
                TransactionSynchronization.STATUS_COMMITTED);

        verify(sessions).deleteByUserId(USER_ID);
    }

    // 탈퇴하면 같은 이메일로 다시 가입할 수 있도록 이메일 해시를 비웁니다.
    @Test
    void releasesEmailHashOnWithdrawal() {
        service.withdraw(principal, PASSWORD);

        assertNull(info.getEmailHash());
    }

    // 비밀번호가 틀려 탈퇴하지 못하면 이메일 해시를 그대로 둡니다.
    @Test
    void keepsEmailHashWhenPasswordMismatch() {
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH))
                .thenReturn(false);

        assertThrows(
                BusinessException.class,
                () -> service.withdraw(principal, PASSWORD)
        );

        assertEquals("email-hash", info.getEmailHash());
    }

    // 로그인하지 않은 요청을 거절합니다.
    @Test
    void rejectsUnauthenticatedRequest() {
        var exception = assertThrows(
                BusinessException.class,
                () -> service.withdraw(null, PASSWORD)
        );

        assertEquals(
                AuthErrorCode.SESSION_INVALID,
                exception.getErrorCode()
        );

        verifyNoInteractions(
                users, credentials, passwordEncoder, sessions);
    }

    // 존재하지 않는 회원의 탈퇴 요청을 거절합니다.
    @Test
    void rejectsMissingUser() {
        when(users.findActiveForUpdate(USER_ID))
                .thenReturn(Optional.empty());

        var exception = assertThrows(
                BusinessException.class,
                () -> service.withdraw(principal, PASSWORD)
        );

        assertEquals(
                AuthErrorCode.SESSION_INVALID,
                exception.getErrorCode()
        );

        verifyNoInteractions(sessions);
    }

    // 인증 정보가 없는 회원의 요청을 거절합니다.
    @Test
    void rejectsMissingCredentials() {
        when(credentials.findForUpdate(USER_ID))
                .thenReturn(Optional.empty());

        var exception = assertThrows(
                BusinessException.class,
                () -> service.withdraw(principal, PASSWORD)
        );

        assertEquals(
                AuthErrorCode.SESSION_INVALID,
                exception.getErrorCode()
        );

        verifyNoInteractions(users, passwordEncoder, sessions);
    }

    // 이미 탈퇴한 회원의 재요청을 거절합니다.
    @Test
    void rejectsAlreadyWithdrawnUser() {
        Instant previousWithdrawal = now.minusSeconds(60);

        user.withdraw(previousWithdrawal);

        var exception = assertThrows(
                BusinessException.class,
                () -> service.withdraw(principal, PASSWORD)
        );

        assertEquals(
                AuthErrorCode.SESSION_INVALID,
                exception.getErrorCode()
        );

        assertEquals(previousWithdrawal, user.getDeletedAt());

        verifyNoInteractions(sessions);
    }

    // 잘못된 비밀번호로는 회원을 탈퇴할 수 없습니다.
    @Test
    void rejectsIncorrectPassword() {
        String wrongPassword = "WrongPassword!";

        when(passwordEncoder.matches(wrongPassword, PASSWORD_HASH))
                .thenReturn(false);

        var exception = assertThrows(
                BusinessException.class,
                () -> service.withdraw(principal, wrongPassword)
        );

        assertEquals(
                AuthErrorCode.WITHDRAWAL_PASSWORD_MISMATCH,
                exception.getErrorCode()
        );

        assertTrue(user.isActive());
        assertNull(user.getDeletedAt());

        assertTrue(
                TransactionSynchronizationManager
                        .getSynchronizations().isEmpty());

        verifyNoInteractions(sessions);
    }

    // 1분 내 여섯 번째 요청을 제한합니다.
    @Test
    void rejectsRequestsExceedingRateLimit() {
        String wrongPassword = "WrongPassword!";

        when(passwordEncoder.matches(wrongPassword, PASSWORD_HASH))
                .thenReturn(false);

        for (int i = 0; i < 5; i++) {
            var exception = assertThrows(
                    BusinessException.class,
                    () -> service.withdraw(principal, wrongPassword)
            );

            assertEquals(
                    AuthErrorCode.WITHDRAWAL_PASSWORD_MISMATCH,
                    exception.getErrorCode()
            );
        }

        var exception = assertThrows(
                BusinessException.class,
                () -> service.withdraw(principal, PASSWORD)
        );

        assertEquals(
                CommonErrorCode.TOO_MANY_REQUESTS,
                exception.getErrorCode()
        );

        assertTrue(user.isActive());
        assertNull(user.getDeletedAt());

        verify(passwordEncoder, times(5))
                .matches(wrongPassword, PASSWORD_HASH);

        verify(passwordEncoder, never())
                .matches(PASSWORD, PASSWORD_HASH);

        verifyNoInteractions(sessions);
    }

    // DB 트랜잭션이 롤백되면 Redis 세션을 삭제하지 않습니다.
    @Test
    void preservesSessionWhenTransactionRollsBack() {
        service.withdraw(principal, PASSWORD);

        verifyNoInteractions(sessions);

        completeTransaction(
                TransactionSynchronization.STATUS_ROLLED_BACK);

        verifyNoInteractions(sessions);
    }

    // DB 커밋 후 Redis 삭제 실패가 탈퇴 결과를 뒤집지 않습니다.
    @Test
    void handlesSessionDeletionFailureAfterCommit() {
        doThrow(new DataRetrievalFailureException(
                "Test Redis failure"
        )).when(sessions).deleteByUserId(USER_ID);

        service.withdraw(principal, PASSWORD);

        assertDoesNotThrow(() -> completeTransaction(
                TransactionSynchronization.STATUS_COMMITTED));

        assertFalse(user.isActive());
        assertEquals(now, user.getDeletedAt());

        verify(sessions).deleteByUserId(USER_ID);
    }

    // 실제 DB 없이 트랜잭션 완료 콜백을 재현합니다.
    private void completeTransaction(int status) {
        var synchronizations =
                TransactionSynchronizationManager.getSynchronizations();

        if (status == TransactionSynchronization.STATUS_COMMITTED) {
            synchronizations.forEach(
                    TransactionSynchronization::afterCommit);
        }

        synchronizations.forEach(
                synchronization ->
                        synchronization.afterCompletion(status));
    }
}
