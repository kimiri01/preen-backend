package com.preen.preen_backend.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 앱 승인 로그인 등록 요청: 현재 비밀번호로 본인을 다시 확인합니다.
public record PasswordlessRegisterRequest(@NotBlank @Size(max = 50) String currentPassword) {
    @Override
    public String toString() {
        return "PasswordlessRegisterRequest[redacted]";
    }
}
