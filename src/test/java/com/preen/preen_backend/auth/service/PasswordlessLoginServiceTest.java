package com.preen.preen_backend.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.auth.dto.PasswordlessLoginResponse;
import com.preen.preen_backend.auth.dto.PasswordlessLoginStatus;
import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.entity.UserPersonalInfo;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.PasswordlessLoginRepository;
import com.preen.preen_backend.auth.repository.PasswordlessLoginRepository.PendingLogin;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.auth.service.LoginSessionService.SessionTokens;
import com.preen.preen_backend.auth.service.PasswordlessLoginService.LoginResult;
import com.preen.preen_backend.auth.service.PasswordlessX1280Service.LoginTicket;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.util.RateLimiter;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 패스워드리스 로그인(PasswordlessLoginService) 단위 테스트 */
class PasswordlessLoginServiceTest {

    private static final long USER_ID = 7L;
    private static final String EMAIL = "guest@example.com";
    private static final String EMAIL_HASH = "email-hash";
    private static final String IP = "10.0.0.1";
    private static final String LOGIN_TOKEN = "login-token";
    private static final String SESSION_ID = "1737360000000_abc";

    private final AuthHashService hashes = mock(AuthHashService.class);
    private final UserPersonalInfoRepository personalInfo = mock(UserPersonalInfoRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordlessX1280Service x1280 = mock(PasswordlessX1280Service.class);
    private final PasswordlessLoginRepository pendingLogins = mock(PasswordlessLoginRepository.class);
    private final LoginSessionService loginSessions = mock(LoginSessionService.class);
    private final RateLimiter rateLimiter = mock(RateLimiter.class);
    private final UserPersonalInfo info = mock(UserPersonalInfo.class);
    private final User user = mock(User.class);
    private PasswordlessLoginService service;

    @BeforeEach
    void setUp() {
        service = new PasswordlessLoginService(hashes, personalInfo, users, x1280, pendingLogins, loginSessions, rateLimiter);
        when(hashes.hash(EMAIL)).thenReturn(EMAIL_HASH);
        when(personalInfo.findByEmailHash(EMAIL_HASH)).thenReturn(Optional.of(info));
        when(info.getUserId()).thenReturn(USER_ID);
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
        when(user.getId()).thenReturn(USER_ID);
        when(user.isActive()).thenReturn(true);
    }

    @Test
    @DisplayName("등록 회원이면 앱으로 승인 요청을 보내고 loginToken을 Redis에 저장한다")
    void requestLogin() {
        when(x1280.isRegistered(USER_ID)).thenReturn(true);
        when(x1280.requestLogin(USER_ID, IP)).thenReturn(new LoginTicket(SESSION_ID, "123456", 60));

        PasswordlessLoginResponse response = service.requestLogin(EMAIL, true, IP);

        assertEquals("123456", response.servicePassword());
        assertEquals(60, response.term());
        assertFalse(response.loginToken().contains(SESSION_ID));
        verify(pendingLogins).save(eq(response.loginToken()), eq(new PendingLogin(USER_ID, true, SESSION_ID)),
                eq(Duration.ofSeconds(90)));
    }

    @Test
    @DisplayName("없는 이메일과 미등록 회원은 같은 오류로 거절하고 승인 요청을 보내지 않는다")
    void requestLoginUnavailable() {
        when(x1280.isRegistered(USER_ID)).thenReturn(false);
        BusinessException notRegistered = assertThrows(BusinessException.class,
                () -> service.requestLogin(EMAIL, true, IP));

        when(personalInfo.findByEmailHash(EMAIL_HASH)).thenReturn(Optional.empty());
        BusinessException unknownEmail = assertThrows(BusinessException.class,
                () -> service.requestLogin(EMAIL, true, IP));

        assertEquals(AuthErrorCode.PASSWORDLESS_LOGIN_UNAVAILABLE, notRegistered.getErrorCode());
        assertEquals(AuthErrorCode.PASSWORDLESS_LOGIN_UNAVAILABLE, unknownEmail.getErrorCode());
        verify(x1280, never()).requestLogin(anyLong(), anyString());
    }

    @Test
    @DisplayName("승인 대기면 토큰 없이 PENDING을 돌려주고 요청을 지우지 않는다")
    void pending() {
        when(pendingLogins.find(LOGIN_TOKEN)).thenReturn(Optional.of(new PendingLogin(USER_ID, true, SESSION_ID)));
        when(x1280.getLoginStatus(USER_ID, SESSION_ID)).thenReturn(PasswordlessLoginStatus.PENDING);

        LoginResult result = service.checkResult(LOGIN_TOKEN);

        assertEquals(PasswordlessLoginStatus.PENDING, result.status());
        assertNull(result.tokens());
        verify(pendingLogins, never()).delete(anyString());
        verify(loginSessions, never()).loginApprovedUser(anyLong(), anyBoolean());
    }

    @Test
    @DisplayName("승인(Y)이면 요청을 지우고 토큰을 발급한다")
    void approved() {
        SessionTokens tokens = new SessionTokens("access", "refresh", Instant.parse("2026-12-24T00:00:00Z"), true);
        when(pendingLogins.find(LOGIN_TOKEN)).thenReturn(Optional.of(new PendingLogin(USER_ID, true, SESSION_ID)));
        when(x1280.getLoginStatus(USER_ID, SESSION_ID)).thenReturn(PasswordlessLoginStatus.APPROVED);
        when(pendingLogins.delete(LOGIN_TOKEN)).thenReturn(true);
        when(loginSessions.loginApprovedUser(USER_ID, true)).thenReturn(tokens);

        LoginResult result = service.checkResult(LOGIN_TOKEN);

        assertTrue(result.isApproved());
        assertSame(tokens, result.tokens());
    }

    @Test
    @DisplayName("이미 사용한 승인 결과로는 토큰을 다시 발급하지 않는다")
    void approvedTwice() {
        when(pendingLogins.find(LOGIN_TOKEN)).thenReturn(Optional.of(new PendingLogin(USER_ID, true, SESSION_ID)));
        when(x1280.getLoginStatus(USER_ID, SESSION_ID)).thenReturn(PasswordlessLoginStatus.APPROVED);
        when(pendingLogins.delete(LOGIN_TOKEN)).thenReturn(false);

        BusinessException error = assertThrows(BusinessException.class, () -> service.checkResult(LOGIN_TOKEN));

        assertEquals(AuthErrorCode.PASSWORDLESS_LOGIN_INVALID, error.getErrorCode());
        verify(loginSessions, never()).loginApprovedUser(anyLong(), anyBoolean());
    }

    @Test
    @DisplayName("시간초과·취소면 요청을 지우고 토큰 없이 결과만 돌려준다")
    void expired() {
        when(pendingLogins.find(LOGIN_TOKEN)).thenReturn(Optional.of(new PendingLogin(USER_ID, true, SESSION_ID)));
        when(x1280.getLoginStatus(USER_ID, SESSION_ID)).thenReturn(PasswordlessLoginStatus.EXPIRED);
        when(pendingLogins.delete(LOGIN_TOKEN)).thenReturn(true);

        LoginResult result = service.checkResult(LOGIN_TOKEN);

        assertEquals(PasswordlessLoginStatus.EXPIRED, result.status());
        assertNull(result.tokens());
        verify(loginSessions, never()).loginApprovedUser(anyLong(), anyBoolean());
    }

    @Test
    @DisplayName("저장되지 않은 loginToken은 인증 서버를 부르지 않고 거절한다")
    void unknownToken() {
        when(pendingLogins.find(LOGIN_TOKEN)).thenReturn(Optional.empty());

        BusinessException error = assertThrows(BusinessException.class, () -> service.checkResult(LOGIN_TOKEN));

        assertEquals(AuthErrorCode.PASSWORDLESS_LOGIN_INVALID, error.getErrorCode());
        verify(x1280, never()).getLoginStatus(anyLong(), any());
        verify(rateLimiter, never()).check(anyString(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    @DisplayName("취소하면 요청을 지우고 인증 서버에 취소를 보낸다")
    void cancel() {
        when(pendingLogins.find(LOGIN_TOKEN)).thenReturn(Optional.of(new PendingLogin(USER_ID, true, SESSION_ID)));

        service.cancel(LOGIN_TOKEN);

        verify(pendingLogins).delete(LOGIN_TOKEN);
        verify(x1280).cancel(USER_ID, SESSION_ID);
    }
}
