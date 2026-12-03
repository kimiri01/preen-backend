package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.RedisLoginSessionRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AuthenticatedUser;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WithdrawalServiceTest {

    private final UserRepository users =
            mock(UserRepository.class);

    private final RedisLoginSessionRepository sessions =
            mock(RedisLoginSessionRepository.class);

    private final AuthenticatedUser principal =
            mock(AuthenticatedUser.class);

    private final Instant now =
            Instant.parse("2026-12-03T01:00:00Z");

    private WithdrawalService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new WithdrawalService(
                users,
                sessions,
                Clock.fixed(now, ZoneOffset.UTC)
        );

        user = User.guest();

        ReflectionTestUtils.setField(user, "id", 1L);

        when(principal.userId()).thenReturn(1L);
    }

    // 정상적인 회원 탈퇴
    @Test
    void withdrawsActiveUser() {
        when(users.findById(1L))
                .thenReturn(Optional.of(user));

        service.withdraw(principal);

        assertEquals("WITHDRAWN", user.getStatus());
        assertEquals(now, user.getDeletedAt());
        assertFalse(user.isActive());

        verify(sessions).deleteByUserId(1L);
    }

    // 로그인하지 않은 요청 거절
    @Test
    void rejectsUnauthenticatedRequest() {
        var exception = assertThrows(
                BusinessException.class,
                () -> service.withdraw(null)
        );

        assertEquals(
                AuthErrorCode.SESSION_INVALID,
                exception.getErrorCode()
        );

        verifyNoInteractions(users, sessions);
    }

    // 존재하지 않는 회원의 탈퇴 요청 거절
    @Test
    void rejectsMissingUser() {
        when(users.findById(1L))
                .thenReturn(Optional.empty());

        var exception = assertThrows(
                BusinessException.class,
                () -> service.withdraw(principal)
        );

        assertEquals(
                AuthErrorCode.SESSION_INVALID,
                exception.getErrorCode()
        );

        verifyNoInteractions(sessions);
    }

    // 이미 탈퇴한 회원의 재요청 거절
    @Test
    void rejectsAlreadyWithdrawnUser() {
        Instant previousWithdrawal = now.minusSeconds(60);

        user.withdraw(previousWithdrawal);

        when(users.findById(1L))
                .thenReturn(Optional.of(user));

        var exception = assertThrows(
                BusinessException.class,
                () -> service.withdraw(principal)
        );

        assertEquals(
                AuthErrorCode.SESSION_INVALID,
                exception.getErrorCode()
        );

        assertEquals(
                previousWithdrawal,
                user.getDeletedAt()
        );

        verifyNoInteractions(sessions);
    }

    // Redis 세션 삭제 실패 처리
    @Test
    void handlesSessionDeletionFailure() {
        when(users.findById(1L))
                .thenReturn(Optional.of(user));

        doThrow(new DataRetrievalFailureException(
                "Test Redis failure"
        )).when(sessions).deleteByUserId(1L);

        var exception = assertThrows(
                BusinessException.class,
                () -> service.withdraw(principal)
        );

        assertEquals(
                AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE,
                exception.getErrorCode()
        );
    }
}
