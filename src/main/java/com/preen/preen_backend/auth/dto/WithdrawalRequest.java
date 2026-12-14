
package com.preen.preen_backend.auth.dto;

import jakarta.validation.constraints.NotBlank;

// 회원 탈퇴 시 현재 비밀번호를 확인하기 위한 요청입니다.
public record WithdrawalRequest(
        @NotBlank String password
) {
    @Override
    public String toString() {
        return "WithdrawalRequest[redacted]";
    }
}
