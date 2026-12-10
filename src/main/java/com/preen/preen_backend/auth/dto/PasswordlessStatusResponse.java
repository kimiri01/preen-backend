package com.preen.preen_backend.auth.dto;

// 로그인한 회원이 패스워드리스에 등록되어 있는지 알려 줍니다.
public record PasswordlessStatusResponse(boolean registered) {}
