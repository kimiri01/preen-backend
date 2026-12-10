package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.entity.UserCredentials;
import com.preen.preen_backend.auth.event.SecurityNoticeEvent;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.RedisLoginSessionRepository;
import com.preen.preen_backend.auth.repository.UserCredentialsRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.util.TokenUtil;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 앱 승인 로그인 등록·해지에서 비밀번호를 바꾸는 곳. 비밀번호를 바꾸면 모든 로그인 세션을 끊고,
 * 커밋 뒤 알림 메일을 보내도록 이벤트를 남긴다. 호출하는 쪽 트랜잭션 안에서만 쓴다(MANDATORY).
 */
@Service
@RequiredArgsConstructor
public class CredentialChangeService {
    private final UserCredentialsRepository credentials;
    private final PasswordEncoder passwordEncoder;
    private final RedisLoginSessionRepository sessions;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    // 현재 비밀번호가 맞는지 확인합니다.
    public boolean matchesCurrentPassword(long userId, String password) {
        return credentials.findById(userId)
                .map(accountCredentials -> passwordEncoder.matches(password, accountCredentials.getPasswordHash()))
                .orElse(false);
    }

    // 회원이 모르는 랜덤 비밀번호로 바꿔 비밀번호 로그인을 막습니다.
    @Transactional(propagation = Propagation.MANDATORY)
    public void changeToRandom(long userId, SecurityNoticeEvent.Kind kind) {
        change(userId, TokenUtil.randomToken(), kind);
    }

    // 조건을 통과한 새 비밀번호로 바꿉니다.
    @Transactional(propagation = Propagation.MANDATORY)
    public void change(long userId, String rawPassword, SecurityNoticeEvent.Kind kind) {
        UserCredentials accountCredentials = credentials.findForUpdate(userId)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.SESSION_INVALID));
        accountCredentials.changePassword(passwordEncoder.encode(rawPassword), clock.instant());
        try {
            sessions.deleteByUserId(userId);
        } catch (DataAccessException exception) {
            throw new BusinessException(AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE);
        }
        events.publishEvent(new SecurityNoticeEvent(userId, kind));
    }
}
