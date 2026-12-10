package com.preen.preen_backend.auth.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// 패스워드리스(X1280) 인증 서버 주소를 읽어옵니다. ECS는 내부망 IP, 로컬 개발은 외부 IP를 씁니다.
@Validated
@ConfigurationProperties("app.auth.passwordless")
public record PasswordlessProperties(@NotBlank String baseUrl) {}
