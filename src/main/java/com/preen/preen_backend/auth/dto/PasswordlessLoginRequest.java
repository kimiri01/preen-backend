package com.preen.preen_backend.auth.dto;

import com.preen.preen_backend.common.util.EmailUtil;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 패스워드리스 로그인 요청: 이메일로 회원을 찾아 앱으로 승인 요청을 보냅니다.
public record PasswordlessLoginRequest(
        @NotBlank @Email @Size(max = 254) String email,
        Boolean rememberMe) {

    public PasswordlessLoginRequest {
        if (email != null) {
            email = EmailUtil.normalize(email);
        }
    }

    @Override
    public String toString() {
        return "PasswordlessLoginRequest[redacted]";
    }
}
