package com.preen.preen_backend.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 패스워드리스 로그인 결과 확인·취소 요청: 로그인 요청 때 받은 loginToken을 보냅니다.
public record PasswordlessLoginTokenRequest(@NotBlank @Size(max = 100) String loginToken) {
    @Override
    public String toString() {
        return "PasswordlessLoginTokenRequest[redacted]";
    }
}
