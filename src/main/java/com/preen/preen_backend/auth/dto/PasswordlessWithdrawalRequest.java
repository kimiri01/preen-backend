package com.preen.preen_backend.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 앱 승인 로그인 해지 확정: 앱 승인으로 재확인한 withdrawalToken과 해지 후 쓸 새 비밀번호를 받습니다.
public record PasswordlessWithdrawalRequest(
        @NotBlank @Size(max = 100) String withdrawalToken,
        @NotBlank @Size(max = 50) String newPassword,
        @NotBlank @Size(max = 50) String newPasswordConfirm) {
    @Override
    public String toString() {
        return "PasswordlessWithdrawalRequest[redacted]";
    }
}
