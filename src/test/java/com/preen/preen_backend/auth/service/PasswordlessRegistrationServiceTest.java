package com.preen.preen_backend.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.preen.preen_backend.auth.dto.PasswordlessStatusResponse;
import com.preen.preen_backend.auth.dto.PasswordlessLoginStatus;
import com.preen.preen_backend.auth.dto.PasswordlessRegisterResponse;
import com.preen.preen_backend.auth.dto.PasswordlessWithdrawalRequest;
import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.event.SecurityNoticeEvent;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.PasswordlessWithdrawalRepository;
import com.preen.preen_backend.auth.repository.PasswordlessWithdrawalRepository.PendingWithdrawal;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.UserRole;
import com.preen.preen_backend.common.util.RateLimiter;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 패스워드리스 등록·해지(PasswordlessRegistrationService) 단위 테스트 */
class PasswordlessRegistrationServiceTest {

    private static final long USER_ID = 7L;
    private static final String PASSWORD = "current-pw";
    private static final String TOKEN = "withdrawal-token";
    private static final String NEW_PASSWORD = "NewPass123!";

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordlessX1280Service x1280 = mock(PasswordlessX1280Service.class);
    private final CredentialChangeService credentialChanges = mock(CredentialChangeService.class);
    private final PasswordlessWithdrawalRepository withdrawals = mock(PasswordlessWithdrawalRepository.class);
    private final RateLimiter rateLimiter = mock(RateLimiter.class);
    private final AuthenticatedUser principal = new AuthenticatedUser(USER_ID, UserRole.GUEST, "session-1");
    private final User user = mock(User.class);
    private PasswordlessRegistrationService service;

    @BeforeEach
    void setUp() {
        service = new PasswordlessRegistrationService(users, x1280, credentialChanges, withdrawals, rateLimiter);
        when(user.getId()).thenReturn(USER_ID);
        when(user.isActive()).thenReturn(true);
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
    }

    private static PasswordlessWithdrawalRequest withdrawalRequest(String password, String confirm) {
        return new PasswordlessWithdrawalRequest(TOKEN, password, confirm);
    }

    @Test
    @DisplayName("현재 비밀번호가 맞으면 QR 정보를 주고 등록 진행 표시를 남긴다")
    void register() {
        PasswordlessRegisterResponse qr = new PasswordlessRegisterResponse("qr", "corp", "key", 180, "url");
        when(credentialChanges.matchesCurrentPassword(USER_ID, PASSWORD)).thenReturn(true);
        when(x1280.register(USER_ID)).thenReturn(qr);

        assertSame(qr, service.register(principal, PASSWORD));
        verify(credentialChanges).startPasswordless(USER_ID);
    }

    @Test
    @DisplayName("현재 비밀번호가 틀리면 등록하지 않는다")
    void registerWrongPassword() {
        when(credentialChanges.matchesCurrentPassword(USER_ID, PASSWORD)).thenReturn(false);

        BusinessException error = assertThrows(BusinessException.class, () -> service.register(principal, PASSWORD));
        assertEquals(AuthErrorCode.WITHDRAWAL_PASSWORD_MISMATCH, error.getErrorCode());
        verify(x1280, never()).register(anyLong());
    }

    @Test
    @DisplayName("이미 등록된 회원은 다시 등록하지 않는다")
    void registerTwice() {
        when(credentialChanges.matchesCurrentPassword(USER_ID, PASSWORD)).thenReturn(true);
        when(x1280.isRegistered(USER_ID)).thenReturn(true);

        BusinessException error = assertThrows(BusinessException.class, () -> service.register(principal, PASSWORD));
        assertEquals(AuthErrorCode.PASSWORDLESS_ALREADY_REGISTERED, error.getErrorCode());
    }

    @Test
    @DisplayName("DB에 없거나 탈퇴한 회원은 등록할 수 없다")
    void inactiveUser() {
        when(user.isActive()).thenReturn(false);

        assertThrows(BusinessException.class, () -> service.register(principal, PASSWORD));
        verify(x1280, never()).register(anyLong());
    }

    @Test
    @DisplayName("등록이 확인되고 진행 표시가 있으면 비밀번호를 랜덤값으로 바꾼다")
    void completeRegistration() {
        when(x1280.isRegistered(USER_ID)).thenReturn(true);
        when(credentialChanges.changeToRandom(USER_ID, SecurityNoticeEvent.Kind.PASSWORDLESS_REGISTERED)).thenReturn(true);

        service.completeRegistration(principal);

        verify(credentialChanges).changeToRandom(USER_ID, SecurityNoticeEvent.Kind.PASSWORDLESS_REGISTERED);
    }

    @Test
    @DisplayName("이미 완료 처리한 회원이 다시 완료를 부르면 거절한다")
    void completeTwice() {
        when(x1280.isRegistered(USER_ID)).thenReturn(true);
        when(credentialChanges.changeToRandom(USER_ID, SecurityNoticeEvent.Kind.PASSWORDLESS_REGISTERED)).thenReturn(false);

        BusinessException error = assertThrows(BusinessException.class, () -> service.completeRegistration(principal));
        assertEquals(AuthErrorCode.PASSWORDLESS_REQUEST_FAILED, error.getErrorCode());
    }

    @Test
    @DisplayName("완료 처리까지 마친 회원은 완료 처리가 필요하지 않다")
    void statusCompleted() {
        when(x1280.isRegistered(USER_ID)).thenReturn(true);
        when(credentialChanges.isPasswordlessPending(USER_ID)).thenReturn(false);

        assertEquals(false, service.getStatus(principal).needsCompletion());
    }

    @Test
    @DisplayName("QR만 받고 스캔하지 않았으면 PENDING이어도 완료 처리가 필요하지 않다")
    void statusNotScanned() {
        when(x1280.isRegistered(USER_ID)).thenReturn(false);

        PasswordlessStatusResponse status = service.getStatus(principal);

        assertEquals(false, status.registered());
        assertEquals(false, status.needsCompletion());
        verify(credentialChanges, never()).isPasswordlessPending(anyLong());
    }

    @Test
    @DisplayName("해지 승인이 확인되면 5분 동안 확정할 수 있게 표시한다")
    void checkWithdrawalApproved() {
        when(withdrawals.find(TOKEN)).thenReturn(Optional.of(new PendingWithdrawal(USER_ID, false, "s1")));
        when(x1280.getLoginStatus(USER_ID, "s1")).thenReturn(PasswordlessLoginStatus.APPROVED);

        assertEquals(PasswordlessLoginStatus.APPROVED, service.checkWithdrawal(principal, TOKEN));
        verify(withdrawals).save(TOKEN, new PendingWithdrawal(USER_ID, true, "s1"), Duration.ofMinutes(5));
    }

    @Test
    @DisplayName("다른 회원의 해지 요청 토큰은 쓸 수 없다")
    void otherUsersToken() {
        when(withdrawals.find(TOKEN)).thenReturn(Optional.of(new PendingWithdrawal(99L, true, "s1")));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.confirmWithdrawal(principal, withdrawalRequest(NEW_PASSWORD, NEW_PASSWORD)));
        assertEquals(AuthErrorCode.PASSWORDLESS_LOGIN_INVALID, error.getErrorCode());
        verify(x1280, never()).withdraw(anyLong());
    }

    @Test
    @DisplayName("앱 승인 전에는 해지를 확정할 수 없다")
    void confirmBeforeApproval() {
        when(withdrawals.find(TOKEN)).thenReturn(Optional.of(new PendingWithdrawal(USER_ID, false, "s1")));

        assertThrows(BusinessException.class,
                () -> service.confirmWithdrawal(principal, withdrawalRequest(NEW_PASSWORD, NEW_PASSWORD)));
        verify(credentialChanges, never()).change(anyLong(), anyString(), any());
    }

    @Test
    @DisplayName("이미 쓴 승인으로는 다시 확정할 수 없다")
    void confirmTwice() {
        when(withdrawals.find(TOKEN)).thenReturn(Optional.of(new PendingWithdrawal(USER_ID, true, "s1")));
        when(withdrawals.delete(TOKEN)).thenReturn(false);

        assertThrows(BusinessException.class,
                () -> service.confirmWithdrawal(principal, withdrawalRequest(NEW_PASSWORD, NEW_PASSWORD)));
        verify(x1280, never()).withdraw(anyLong());
    }

    @Test
    @DisplayName("새 비밀번호가 조건에 맞지 않거나 확인 칸과 다르면 거절한다")
    void invalidNewPassword() {
        BusinessException weak = assertThrows(BusinessException.class,
                () -> service.confirmWithdrawal(principal, withdrawalRequest("short", "short")));
        BusinessException mismatch = assertThrows(BusinessException.class,
                () -> service.confirmWithdrawal(principal, withdrawalRequest(NEW_PASSWORD, "Other123!")));

        assertEquals(AuthErrorCode.PASSWORD_INVALID, weak.getErrorCode());
        assertEquals(AuthErrorCode.PASSWORD_INVALID, mismatch.getErrorCode());
        verify(withdrawals, never()).find(anyString());
    }

    @Test
    @DisplayName("승인된 요청이면 새 비밀번호를 저장하고 해지한다")
    void confirmWithdrawal() {
        when(withdrawals.find(TOKEN)).thenReturn(Optional.of(new PendingWithdrawal(USER_ID, true, "s1")));
        when(withdrawals.delete(TOKEN)).thenReturn(true);

        service.confirmWithdrawal(principal, withdrawalRequest(NEW_PASSWORD, NEW_PASSWORD));

        verify(credentialChanges).change(eq(USER_ID), eq(NEW_PASSWORD), eq(SecurityNoticeEvent.Kind.PASSWORDLESS_WITHDRAWN));
        verify(x1280).withdraw(USER_ID);
    }
}
