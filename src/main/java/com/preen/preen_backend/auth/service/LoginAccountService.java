
package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.entity.UserCredentials;
import com.preen.preen_backend.auth.entity.UserPersonalInfo;
import com.preen.preen_backend.auth.event.SecurityNoticeEvent;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.exception.LoginRejectedException;
import com.preen.preen_backend.auth.repository.UserCredentialsRepository;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.util.EmailUtil;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LoginAccountService {

    private final AuthHashService hashes;
    private final UserPersonalInfoRepository personalInfo;
    private final UserRepository users;
    private final UserCredentialsRepository credentials;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final PasswordlessX1280Service x1280;
    private final CredentialChangeService credentialChanges;

    // 로그인할 계정을 찾고 비밀번호를 확인합니다.
    @Transactional(noRollbackFor = LoginRejectedException.class)
    public User authenticate(String email, String password) {
        String emailHash = hashes.hash(EmailUtil.normalize(email));

        Long userId = personalInfo.findByEmailHash(emailHash)
                .map(UserPersonalInfo::getUserId)
                .orElseThrow(LoginAccountService::invalidCredentials);

        // 회원 탈퇴와 동일한 인증 정보 행을 먼저 잠급니다.
        UserCredentials accountCredentials = credentials.findForUpdate(userId)
                .orElseThrow(LoginAccountService::invalidCredentials);

        // 잠금 획득 후 회원의 활성 상태를 확인합니다.
        User user = users.findActiveForUpdate(userId)
                .filter(User::isActive)
                .orElseThrow(LoginAccountService::invalidCredentials);

        Instant now = clock.instant();

        if (accountCredentials.isLoginLocked(now)) {
            throw new LoginRejectedException(AuthErrorCode.ACCOUNT_LOCKED);
        }

        if (accountCredentials.getLockedUntil() != null) {
            accountCredentials.clearLoginFailures();
        }

        if (!passwordEncoder.matches(
                password, accountCredentials.getPasswordHash())) {

            Instant failedAt = clock.instant();

            accountCredentials.recordLoginFailure(failedAt);

            AuthErrorCode error = accountCredentials.isLoginLocked(failedAt)
                    ? AuthErrorCode.ACCOUNT_LOCKED
                    : AuthErrorCode.INVALID_CREDENTIALS;

            throw new LoginRejectedException(error);
        }

        accountCredentials.clearLoginFailures();

        //QR 스캔 후 완료 처리가 빠진 회원(PENDING)만 X1280에 등록 여부를 확인합니다.
        if (accountCredentials.isPasswordlessPending()) {
            rejectIfPasswordlessRegistered(userId, accountCredentials);
        }

        return user;
    }


    // X1280에 등록됐으면 비밀번호를 난수화하고 로그인을 거절합니다. 등록 전(QR만 받고 스캔 안 함)이면 NONE으로 되돌립니다.
    private void rejectIfPasswordlessRegistered(Long userId, UserCredentials accountCredentials) {
        boolean registered = x1280.isRegistered(userId);
        if (!registered) {
            accountCredentials.clearPasswordless();
            return;
        }
        credentialChanges.changeToRandom(userId, SecurityNoticeEvent.Kind.PASSWORDLESS_REGISTERED);
        throw new LoginRejectedException(AuthErrorCode.PASSWORDLESS_IN_USE);
    }



    // 계정 조회 실패는 같은 오류로 처리합니다.
    private static BusinessException invalidCredentials() {
        return new BusinessException(AuthErrorCode.INVALID_CREDENTIALS);
    }
}
