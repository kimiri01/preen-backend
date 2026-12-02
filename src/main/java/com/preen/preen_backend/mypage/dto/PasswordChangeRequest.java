package com.preen.preen_backend.mypage.dto;

import jakarta.validation.constraints.NotBlank;

/** 비밀번호 변경 요청 (계정 관리 "비밀번호 변경" 탭) */
public record PasswordChangeRequest(
        @NotBlank(message = "현재 비밀번호를 입력해 주세요.") String currentPassword,
        @NotBlank(message = "새 비밀번호를 입력해 주세요.") String newPassword,
        @NotBlank(message = "새 비밀번호 확인을 입력해 주세요.") String newPasswordConfirm
) {
}
