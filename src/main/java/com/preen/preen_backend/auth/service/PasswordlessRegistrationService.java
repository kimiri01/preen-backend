package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.dto.PasswordlessRegisterResponse;
import com.preen.preen_backend.auth.dto.PasswordlessStatusResponse;
import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 로그인한 회원의 패스워드리스 등록 여부 확인, 신규 등록, 등록 해지를 처리한다.
 * 다른 회원을 등록·해지하지 못하도록 회원 ID는 항상 Access Token(AuthenticatedUser)에서 꺼낸다.
 */
@Service
@RequiredArgsConstructor
public class PasswordlessRegistrationService {

    private final UserRepository users;
    private final PasswordlessX1280Service x1280;

    // 로그인한 회원이 패스워드리스에 등록되어 있는지 확인합니다. QR 등록 완료 확인(폴링)에도 씁니다.
    public PasswordlessStatusResponse getStatus(AuthenticatedUser principal) {
        User user = activeUser(principal);
        return new PasswordlessStatusResponse(x1280.isRegistered(user.getId()));
    }

    // 로그인한 회원을 패스워드리스에 새로 등록하고 앱으로 스캔할 QR 정보를 돌려줍니다.
    public PasswordlessRegisterResponse register(AuthenticatedUser principal) {
        User user = activeUser(principal);
        if (x1280.isRegistered(user.getId())) {
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_ALREADY_REGISTERED);
        }
        return x1280.register(user.getId());
    }

    // 로그인한 회원의 패스워드리스 등록을 해지합니다.
    public void unregister(AuthenticatedUser principal) {
        User user = activeUser(principal);
        if (!x1280.isRegistered(user.getId())) {
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_NOT_REGISTERED);
        }
        x1280.withdraw(user.getId());
    }

    // 토큰의 회원이 서비스 DB에 실제로 있고 탈퇴하지 않았는지 확인합니다.
    private User activeUser(AuthenticatedUser principal) {
        return users.findById(principal.userId())
                .filter(User::isActive)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.SESSION_INVALID));
    }
}
