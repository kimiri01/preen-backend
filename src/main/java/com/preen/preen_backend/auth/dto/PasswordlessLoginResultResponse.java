package com.preen.preen_backend.auth.dto;

// 패스워드리스 로그인 결과입니다. status가 APPROVED일 때만 accessToken이 들어 있습니다.
public record PasswordlessLoginResultResponse(PasswordlessLoginStatus status, String accessToken) {

    // 승인 대기·취소·시간초과 결과를 만듭니다.
    public static PasswordlessLoginResultResponse of(PasswordlessLoginStatus status) {
        return new PasswordlessLoginResultResponse(status, null);
    }

    // 승인되어 토큰을 발급한 결과를 만듭니다.
    public static PasswordlessLoginResultResponse approved(String accessToken) {
        return new PasswordlessLoginResultResponse(PasswordlessLoginStatus.APPROVED, accessToken);
    }

    @Override
    public String toString() {
        return "PasswordlessLoginResultResponse[status=" + status + "]";
    }
}
