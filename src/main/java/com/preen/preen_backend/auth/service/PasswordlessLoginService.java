package com.preen.preen_backend.auth.service;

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
import com.preen.preen_backend.auth.service.PasswordlessX1280Service.LoginTicket;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.util.EmailUtil;
import com.preen.preen_backend.common.util.RateLimiter;
import com.preen.preen_backend.common.util.TokenUtil;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/**
 * 패스워드리스 로그인을 처리한다: 앱으로 승인 요청 → 결과 폴링 → auth "Y"일 때만 토큰 발급.
 * 프론트에는 X1280 세션 ID 대신 예측할 수 없는 loginToken을 주고, 회원 ID는 서버(Redis)에만 둔다.
 */
@Service
@RequiredArgsConstructor
public class PasswordlessLoginService {

    // 같은 IP·같은 이메일에서 1분에 보낼 수 있는 로그인 요청 수 (앱 푸시 남용 방지)
    private static final int LOGIN_REQUESTS_PER_IP = 10;
    private static final int LOGIN_REQUESTS_PER_EMAIL = 5;
    // 하나의 로그인 요청에서 1분에 확인할 수 있는 횟수 (1~2초 간격 폴링 기준)
    private static final int RESULT_CHECKS_PER_LOGIN = 90;
    // 인증 서버가 유효 시간을 주지 않을 때 쓰는 값과, Redis에 더 남겨 둘 여유 시간
    private static final int DEFAULT_TERM_SECONDS = 60;
    private static final Duration TTL_MARGIN = Duration.ofSeconds(30);

    private final AuthHashService hashes;
    private final UserPersonalInfoRepository personalInfo;
    private final UserRepository users;
    private final PasswordlessX1280Service x1280;
    private final PasswordlessLoginRepository pendingLogins;
    private final LoginSessionService loginSessions;
    private final RateLimiter rateLimiter;

    // 이메일로 회원을 찾아 패스워드리스 등록 회원이면 앱으로 승인 요청을 보냅니다.
    public PasswordlessLoginResponse requestLogin(String email, boolean rememberMe, String clientIp) {
        String emailHash = hashes.hash(EmailUtil.normalize(email));
        rateLimiter.check("passwordless-login:ip:" + clientIp, LOGIN_REQUESTS_PER_IP);
        rateLimiter.check("passwordless-login:email:" + emailHash, LOGIN_REQUESTS_PER_EMAIL);

        User user = personalInfo.findByEmailHash(emailHash)
                .map(UserPersonalInfo::getUserId)
                .flatMap(users::findById)
                .filter(User::isActive)
                .orElseThrow(PasswordlessLoginService::loginUnavailable);
        if (!x1280.isRegistered(user.getId())) {
            throw loginUnavailable();
        }

        LoginTicket ticket = x1280.requestLogin(user.getId(), clientIp);
        int term = ticket.term() == null || ticket.term() <= 0 ? DEFAULT_TERM_SECONDS : ticket.term();
        String loginToken = TokenUtil.randomToken();
        try {
            pendingLogins.save(loginToken, new PendingLogin(user.getId(), rememberMe, ticket.sessionId()),
                    Duration.ofSeconds(term).plus(TTL_MARGIN));
        } catch (DataAccessException exception) {
            throw new BusinessException(AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE);
        }
        return new PasswordlessLoginResponse(loginToken, ticket.servicePassword(), term);
    }

    // 승인 결과를 확인합니다. 승인(APPROVED)이면 로그인 요청을 한 번만 쓰도록 지우고 토큰을 발급합니다.
    public LoginResult checkResult(String loginToken) {
        // 저장된 요청인지 먼저 확인해, 없는 토큰으로 제한 목록이 채워지지 않게 합니다.
        PendingLogin pending = findPending(loginToken);
        rateLimiter.check("passwordless-result:" + loginToken, RESULT_CHECKS_PER_LOGIN);

        PasswordlessLoginStatus status = x1280.getLoginStatus(pending.userId(), pending.sessionId());
        if (status == PasswordlessLoginStatus.PENDING) {
            return new LoginResult(status, null);
        }

        // 승인·취소·시간초과 모두 이 요청은 끝났으므로 지웁니다. 이미 다른 요청이 지웠다면 다시 쓸 수 없습니다.
        boolean deletedNow = deletePending(loginToken);
        if (!deletedNow) {
            throw loginInvalid();
        }
        if (status != PasswordlessLoginStatus.APPROVED) {
            return new LoginResult(status, null);
        }
        return new LoginResult(status, loginSessions.loginApprovedUser(pending.userId(), pending.rememberMe()));
    }

    // 승인을 기다리는 로그인 요청을 취소합니다.
    public void cancel(String loginToken) {
        PendingLogin pending = findPending(loginToken);
        deletePending(loginToken);
        x1280.cancel(pending.userId(), pending.sessionId());
    }

    private PendingLogin findPending(String loginToken) {
        try {
            return pendingLogins.find(loginToken).orElseThrow(PasswordlessLoginService::loginInvalid);
        } catch (DataAccessException exception) {
            throw new BusinessException(AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE);
        }
    }

    private boolean deletePending(String loginToken) {
        try {
            return pendingLogins.delete(loginToken);
        } catch (DataAccessException exception) {
            throw new BusinessException(AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE);
        }
    }

    private static BusinessException loginUnavailable() {
        return new BusinessException(AuthErrorCode.PASSWORDLESS_LOGIN_UNAVAILABLE);
    }

    private static BusinessException loginInvalid() {
        return new BusinessException(AuthErrorCode.PASSWORDLESS_LOGIN_INVALID);
    }

    // 결과 확인 결과: status가 APPROVED일 때만 tokens가 들어 있습니다.
    public record LoginResult(PasswordlessLoginStatus status, SessionTokens tokens) {
        public boolean isApproved() {
            return status == PasswordlessLoginStatus.APPROVED;
        }
    }
}
