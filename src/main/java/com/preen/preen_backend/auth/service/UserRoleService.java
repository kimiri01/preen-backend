package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.UserRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 다른 기능(사업자 등록 등)이 회원 권한을 바꿀 때 사용합니다.
@Service
@RequiredArgsConstructor
public class UserRoleService {
    private final UserRepository userRepository;

    /** 회원을 HOST로 바꾸고, 바뀐 뒤의 역할을 돌려준다. */
    @Transactional
    public UserRole promoteToHost(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.SESSION_INVALID));
        user.promoteToHost();
        return user.getRole();
    }
}
