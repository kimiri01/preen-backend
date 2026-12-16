package com.preen.preen_backend.auth.controller;

import com.preen.preen_backend.auth.config.RefreshTokenCookie;
import com.preen.preen_backend.auth.dto.AccessTokenResponse;
import com.preen.preen_backend.auth.dto.CurrentMemberResponse;
import com.preen.preen_backend.auth.dto.LoginRequest;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.service.LoginSessionService;
import com.preen.preen_backend.auth.service.LoginSessionService.SessionTokens;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.SecurityProperties;
import com.preen.preen_backend.auth.service.AuthHashService;
import com.preen.preen_backend.common.util.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class LoginController {
    private static final Logger IP_CHECK = LoggerFactory.getLogger("preen.ipcheck");
    private final LoginSessionService sessions;
    private final RefreshTokenCookie cookies;
    private final SecurityProperties security;

    private final RateLimiter rateLimiter;
    private final AuthHashService hashes;
    private static final int REQUESTS_PER_IP = 10;
    private static final int REQUESTS_PER_IP_AND_EMAIL = 4;

    // 같은 IP에서 한 계정으로 5회 연속 시도하기 전에 제한합니다.
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AccessTokenResponse>> login(
            @RequestHeader(value = HttpHeaders.ORIGIN, required = false) String origin,
            HttpServletRequest httpRequest,
            @Valid @RequestBody LoginRequest request) {
        verifyOrigin(origin);
        String ip = httpRequest.getRemoteAddr();
        if (IP_CHECK.isDebugEnabled()) {
            logIpCheck(ip, httpRequest.getHeader("X-Forwarded-For"));
        }
        rateLimiter.check("login:ip:" + ip, REQUESTS_PER_IP);
        rateLimiter.check("login:pair:" + ip + ":" + hashes.hash(request.email()), REQUESTS_PER_IP_AND_EMAIL);
        return tokenResponse(sessions.login(request.email(), request.password(),
                !Boolean.FALSE.equals(request.rememberMe())));
    }

    // 배포 검증용. Tomcat 처리 후 남은 헤더만 비교하고 IP 원문은 저장하지 않습니다.
    private void logIpCheck(String ip, String forwarded) {
        String remaining = "-";
        if (forwarded != null && !forwarded.isBlank()) {
            remaining = forwarded.length() > 512 ? "too-long" : java.util.Arrays.stream(forwarded.split(","))
                    .limit(5).map(String::strip).map(this::ipTag)
                    .collect(java.util.stream.Collectors.joining(","));
        }
        IP_CHECK.debug("LOGIN_IP_CHECK effective={} remainingXff={}", ipTag(ip), remaining);
    }

    private String ipTag(String ip) {
        return hashes.hash("ip-check:" + ip).substring(0, 12);
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<CurrentMemberResponse>> me(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(sessions.currentMember(principal)));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AccessTokenResponse>> refresh(
            @RequestHeader(value = HttpHeaders.ORIGIN, required = false) String origin,
            @CookieValue(value = RefreshTokenCookie.NAME, required = false) String refreshToken) {
        verifyOrigin(origin);
        return tokenResponse(sessions.refresh(refreshToken));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestHeader(value = HttpHeaders.ORIGIN, required = false) String origin,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        verifyOrigin(origin);
        sessions.logout(principal);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookies.clear().toString()).build();
    }

    // 쿠키를 발급하거나 사용하는 요청은 허용된 웹페이지에서 보낸 요청만 처리합니다.
    private void verifyOrigin(String origin) {
        if (origin == null || !security.allowedOrigins().contains(origin)) {
            throw new BusinessException(AuthErrorCode.ORIGIN_NOT_ALLOWED);
        }
    }

    private ResponseEntity<ApiResponse<AccessTokenResponse>> tokenResponse(SessionTokens tokens) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookies.create(tokens.refreshToken(), tokens.expiresAt(), tokens.rememberMe()).toString())
                .body(ApiResponse.ok(new AccessTokenResponse(tokens.accessToken())));
    }
}
