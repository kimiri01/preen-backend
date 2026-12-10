package com.preen.preen_backend.auth.service;

import java.util.regex.Pattern;

// 비밀번호 조건(영문·숫자·특수문자 포함, 공백 없이 8~50자)을 확인합니다.
public final class PasswordPolicy {
    private static final Pattern PASSWORD_PATTERN = Pattern.compile(
            "(?U)(?=.*[A-Za-z])(?=.*[0-9])(?=.*[^A-Za-z0-9\\s])(?!.*\\s).{8,50}");

    private PasswordPolicy() {}

    public static boolean isValid(String password) {
        return password != null && PASSWORD_PATTERN.matcher(password).matches();
    }
}
