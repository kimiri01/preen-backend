package com.preen.preen_backend.auth.dto;

// 패스워드리스 로그인 승인 상태: APPROVED(auth "Y"), CANCELLED(auth "C"), PENDING(그 외), EXPIRED(유효 시간 경과)
public enum PasswordlessLoginStatus {
    APPROVED, PENDING, CANCELLED, EXPIRED;

    // X1280 서버의 auth 값을 상태로 바꿉니다. "Y"와 "C"를 뺀 값은 모두 대기로 봅니다.
    public static PasswordlessLoginStatus fromAuth(String auth) {
        if ("Y".equals(auth)) {
            return APPROVED;
        }
        if ("C".equals(auth)) {
            return CANCELLED;
        }
        return PENDING;
    }
}
