package com.preen.preen_backend.auth.dto;

// 패스워드리스 로그인 요청 결과입니다.
// loginToken으로 결과를 폴링하고, servicePassword는 화면에 보여 줘 앱 화면의 번호와 맞춰 보게 합니다. term은 유효 시간(초)입니다.
public record PasswordlessLoginResponse(String loginToken, String servicePassword, Integer term) {
    @Override
    public String toString() {
        return "PasswordlessLoginResponse[redacted]";
    }
}
