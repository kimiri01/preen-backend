package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.RedisLoginSessionRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WithdrawalService {

    private final UserRepository users;
    private final RedisLoginSessionRepository sessions;
    private final Clock clock;

    // USER-002: 로그인한 회원 본인의 계정을 탈퇴 처리합니다.
    @Transactional
    public void withdraw(AuthenticatedUser principal) {

        if (principal == null) {
            throw new BusinessException(
                    AuthErrorCode.SESSION_INVALID);
        }

        User user = users.findById(principal.userId())
                .filter(User::isActive)
                .orElseThrow(() -> new BusinessException(
                        AuthErrorCode.SESSION_INVALID));

        // 회원 상태와 탈퇴 시각을 기록합니다.
        user.withdraw(clock.instant());

        // 기존 로그인 세션을 삭제합니다.
        try {
            sessions.deleteByUserId(user.getId());
        } catch (DataAccessException exception) {
            throw new BusinessException(
                    AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE);
        }
    }
}
