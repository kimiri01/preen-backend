package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.dto.PasswordlessLoginResponse;
import com.preen.preen_backend.auth.dto.PasswordlessLoginStatus;
import com.preen.preen_backend.auth.dto.PasswordlessRegisterResponse;
import com.preen.preen_backend.auth.dto.PasswordlessStatusResponse;
import com.preen.preen_backend.auth.dto.PasswordlessWithdrawalRequest;
import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.event.SecurityNoticeEvent;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.PasswordlessWithdrawalRepository;
import com.preen.preen_backend.auth.repository.PasswordlessWithdrawalRepository.PendingWithdrawal;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.auth.service.PasswordlessX1280Service.LoginTicket;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.util.RateLimiter;
import com.preen.preen_backend.common.util.TokenUtil;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그인한 회원의 패스워드리스 등록 여부 확인, 등록, 해지를 처리한다.
 * 회원 ID는 항상 Access Token(AuthenticatedUser)에서 꺼내고, 비밀번호가 바뀌는 단계는 본인을 다시 확인한다.
 * - 등록: 현재 비밀번호 확인 → QR 발급 → 등록 확인 후 비밀번호를 랜덤값으로 변경
 * - 해지: 앱 승인으로 재확인 → 새 비밀번호 저장과 함께 해지
 */
@Service
@RequiredArgsConstructor
public class PasswordlessRegistrationService {

    // 회원마다 1분에 할 수 있는 등록·해지 시작 요청 수 (비밀번호 추측·푸시 남용 방지)
    private static final int START_REQUESTS_PER_MINUTE = 5;
    // QR 유효 시간을 받지 못했을 때와 해지 승인 유효 시간을 받지 못했을 때 쓰는 값(초)
    private static final int DEFAULT_QR_SECONDS = 180;
    private static final int DEFAULT_TERM_SECONDS = 60;
    private static final Duration REGISTERING_MARGIN = Duration.ofMinutes(5);
    private static final Duration TTL_MARGIN = Duration.ofSeconds(30);
    // 앱에서 승인한 뒤 새 비밀번호를 입력할 수 있는 시간
    private static final Duration APPROVED_WITHDRAWAL_TTL = Duration.ofMinutes(5);

    private final UserRepository users;
    private final PasswordlessX1280Service x1280;
    private final CredentialChangeService credentialChanges;
    private final PasswordlessWithdrawalRepository withdrawals;
    private final RateLimiter rateLimiter;

    // 로그인한 회원이 패스워드리스에 등록되어 있는지 확인합니다. QR 등록 완료 확인(폴링)에도 씁니다.
    public PasswordlessStatusResponse getStatus(AuthenticatedUser principal) {
        User user = activeUser(principal);
        return new PasswordlessStatusResponse(x1280.isRegistered(user.getId()));
    }

    // 현재 비밀번호로 본인을 다시 확인한 뒤 앱으로 스캔할 QR 정보를 돌려줍니다.
    public PasswordlessRegisterResponse register(AuthenticatedUser principal, String currentPassword) {
        User user = activeUser(principal);
        rateLimiter.check("passwordless-register:" + user.getId(), START_REQUESTS_PER_MINUTE);
        if (!credentialChanges.matchesCurrentPassword(user.getId(), currentPassword)) {
            throw new BusinessException(AuthErrorCode.WITHDRAWAL_PASSWORD_MISMATCH);
        }
        if (x1280.isRegistered(user.getId())) {
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_ALREADY_REGISTERED);
        }

        PasswordlessRegisterResponse response = x1280.register(user.getId());
        int qrSeconds = response.terms() == null || response.terms() <= 0 ? DEFAULT_QR_SECONDS : response.terms();
        try {
            withdrawals.markRegistering(user.getId(), Duration.ofSeconds(qrSeconds).plus(REGISTERING_MARGIN));
        } catch (DataAccessException exception) {
            throw new BusinessException(AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE);
        }
        return response;
    }

    // QR 스캔이 확인되면 비밀번호를 랜덤값으로 바꾸고 모든 세션을 끊습니다.
    @Transactional
    public void completeRegistration(AuthenticatedUser principal) {
        User user = activeUser(principal);
        if (!x1280.isRegistered(user.getId())) {
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_NOT_REGISTERED);
        }
        // 비밀번호 확인(register) 없이 완료만 부르는 경우를 막습니다.
        if (!consumeRegistering(user.getId())) {
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_REQUEST_FAILED);
        }
        credentialChanges.changeToRandom(user.getId(), SecurityNoticeEvent.Kind.PASSWORDLESS_REGISTERED);
    }

    // 해지 전 본인 재확인: 회원의 앱으로 승인 요청을 보냅니다.
    public PasswordlessLoginResponse requestWithdrawal(AuthenticatedUser principal, String clientIp) {
        User user = activeUser(principal);
        rateLimiter.check("passwordless-withdrawal:" + user.getId(), START_REQUESTS_PER_MINUTE);
        if (!x1280.isRegistered(user.getId())) {
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_NOT_REGISTERED);
        }
        LoginTicket ticket = x1280.requestLogin(user.getId(), clientIp);
        int term = ticket.term() == null || ticket.term() <= 0 ? DEFAULT_TERM_SECONDS : ticket.term();
        String token = TokenUtil.randomToken();
        saveWithdrawal(token, new PendingWithdrawal(user.getId(), false, ticket.sessionId()),
                Duration.ofSeconds(term).plus(TTL_MARGIN));
        return new PasswordlessLoginResponse(token, ticket.servicePassword(), term);
    }

    // 재확인 결과를 확인합니다. 승인되면 5분 동안 해지를 확정할 수 있게 표시합니다.
    public PasswordlessLoginStatus checkWithdrawal(AuthenticatedUser principal, String token) {
        PendingWithdrawal pending = ownPending(principal, token);
        if (pending.approved()) {
            return PasswordlessLoginStatus.APPROVED;
        }
        PasswordlessLoginStatus status = x1280.getLoginStatus(pending.userId(), pending.sessionId());
        if (status == PasswordlessLoginStatus.APPROVED) {
            saveWithdrawal(token, new PendingWithdrawal(pending.userId(), true, pending.sessionId()),
                    APPROVED_WITHDRAWAL_TTL);
        } else if (status != PasswordlessLoginStatus.PENDING) {
            deleteWithdrawal(token);
        }
        return status;
    }

    // 앱 승인으로 재확인된 요청으로만 새 비밀번호를 저장하고 해지합니다. 해지가 실패하면 비밀번호 변경도 롤백됩니다.
    @Transactional
    public void confirmWithdrawal(AuthenticatedUser principal, PasswordlessWithdrawalRequest request) {
        boolean isValidPassword = request.newPassword().equals(request.newPasswordConfirm())
                && PasswordPolicy.isValid(request.newPassword());
        if (!isValidPassword) {
            throw new BusinessException(AuthErrorCode.PASSWORD_INVALID);
        }
        PendingWithdrawal pending = ownPending(principal, request.withdrawalToken());
        boolean usableNow = pending.approved() && deleteWithdrawal(request.withdrawalToken());
        if (!usableNow) {
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_LOGIN_INVALID);
        }
        credentialChanges.change(pending.userId(), request.newPassword(),
                SecurityNoticeEvent.Kind.PASSWORDLESS_WITHDRAWN);
        x1280.withdraw(pending.userId());
    }

    // 요청한 회원 본인의 재확인 요청인지 확인합니다.
    private PendingWithdrawal ownPending(AuthenticatedUser principal, String token) {
        try {
            return withdrawals.find(token)
                    .filter(pending -> pending.userId() == principal.userId())
                    .orElseThrow(() -> new BusinessException(AuthErrorCode.PASSWORDLESS_LOGIN_INVALID));
        } catch (DataAccessException exception) {
            throw new BusinessException(AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE);
        }
    }

    private void saveWithdrawal(String token, PendingWithdrawal withdrawal, Duration ttl) {
        try {
            withdrawals.save(token, withdrawal, ttl);
        } catch (DataAccessException exception) {
            throw new BusinessException(AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE);
        }
    }

    private boolean deleteWithdrawal(String token) {
        try {
            return withdrawals.delete(token);
        } catch (DataAccessException exception) {
            throw new BusinessException(AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE);
        }
    }

    private boolean consumeRegistering(long userId) {
        try {
            return withdrawals.consumeRegistering(userId);
        } catch (DataAccessException exception) {
            throw new BusinessException(AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE);
        }
    }

    // 토큰의 회원이 서비스 DB에 실제로 있고 탈퇴하지 않았는지 확인합니다.
    private User activeUser(AuthenticatedUser principal) {
        return users.findById(principal.userId())
                .filter(User::isActive)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.SESSION_INVALID));
    }
}
