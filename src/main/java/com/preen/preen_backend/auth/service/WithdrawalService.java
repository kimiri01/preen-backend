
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
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.util.RateLimiter;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
@RequiredArgsConstructor
public class WithdrawalService {

    private static final int WITHDRAWAL_REQUESTS_PER_MINUTE = 5;

    private final UserRepository users;
    private final UserCredentialsRepository credentials;
    private final RedisLoginSessionRepository sessions;
    private final PasswordEncoder passwordEncoder;
    private final RateLimiter rateLimiter;
    private final Clock clock;
    private final UserPersonalInfoRepository personalInfo;

    // 현재 비밀번호를 확인한 뒤 로그인한 회원 본인을 탈퇴 처리합니다.
    @Transactional
    public void withdraw(AuthenticatedUser principal, String password) {
        if (principal == null) {
            throw new BusinessException(AuthErrorCode.SESSION_INVALID);
        }

        long userId = principal.userId();

        rateLimiter.check(
                "withdrawal:" + userId,
                WITHDRAWAL_REQUESTS_PER_MINUTE);

        // 로그인과 동일한 순서로 인증 정보 행을 잠급니다.
        UserCredentials accountCredentials = credentials.findForUpdate(userId)
                .orElseThrow(() -> new BusinessException(
                        AuthErrorCode.SESSION_INVALID));

        // 잠금 조회를 통해 최신 회원 상태를 확인합니다.
        User user = users.findActiveForUpdate(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new BusinessException(
                        AuthErrorCode.SESSION_INVALID));

        if (!passwordEncoder.matches(
                password, accountCredentials.getPasswordHash())) {
            throw new BusinessException(
                    AuthErrorCode.WITHDRAWAL_PASSWORD_MISMATCH);
        }

        // 회원 상태와 탈퇴 시각을 기록합니다.
        user.withdraw(clock.instant());

        // 같은 이메일로 다시 가입할 수 있도록 가입 확인용 이메일 해시를 비웁니다.
        personalInfo.findById(userId)
                .ifPresent(UserPersonalInfo::releaseEmail);

        // DB 커밋 성공 이후에만 Redis 세션을 정리합니다.
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        deleteSessionAfterCommit(userId);
                    }
                });
    }

    // DB에서 탈퇴가 확정된 회원의 Redis 세션을 정리합니다.
    private void deleteSessionAfterCommit(long userId) {
        try {
            sessions.deleteByUserId(userId);
        } catch (DataAccessException exception) {
            // Redis 삭제에 실패해도 탈퇴 회원은 인증 시 차단됩니다.
            log.warn(
                    "회원 탈퇴 후 Redis 세션 삭제 실패. userId={}",
                    userId,
                    exception);
        }
    }
}
