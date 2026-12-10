package com.preen.preen_backend.auth.controller;

import com.preen.preen_backend.auth.config.RefreshTokenCookie;
import com.preen.preen_backend.auth.dto.PasswordlessLoginRequest;
import com.preen.preen_backend.auth.dto.PasswordlessLoginResponse;
import com.preen.preen_backend.auth.dto.PasswordlessLoginResultResponse;
import com.preen.preen_backend.auth.dto.PasswordlessLoginStatus;
import com.preen.preen_backend.auth.dto.PasswordlessLoginTokenRequest;
import com.preen.preen_backend.auth.dto.PasswordlessRegisterRequest;
import com.preen.preen_backend.auth.dto.PasswordlessRegisterResponse;
import com.preen.preen_backend.auth.dto.PasswordlessStatusResponse;
import com.preen.preen_backend.auth.dto.PasswordlessWithdrawalRequest;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.service.LoginSessionService.SessionTokens;
import com.preen.preen_backend.auth.service.PasswordlessLoginService;
import com.preen.preen_backend.auth.service.PasswordlessLoginService.LoginResult;
import com.preen.preen_backend.auth.service.PasswordlessRegistrationService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.SecurityProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 패스워드리스(앱 승인) 등록·해지와 로그인 API를 제공합니다.
// 등록 여부 확인·등록·해지는 로그인한 회원만, 로그인 요청·결과 확인·취소는 로그인 없이 호출합니다.
// 비밀번호가 바뀌는 등록 완료·해지 확정은 서버가 모든 세션을 끊으므로 Refresh 쿠키도 지웁니다.
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth/passwordless")
public class PasswordlessController {
    private final PasswordlessRegistrationService registrations;
    private final PasswordlessLoginService logins;
    private final RefreshTokenCookie cookies;
    private final SecurityProperties security;

    // 로그인한 회원의 패스워드리스 등록 여부를 반환합니다. QR 등록 후 완료 여부를 1~2초 간격으로 확인할 때도 씁니다.
    @GetMapping
    public ResponseEntity<ApiResponse<PasswordlessStatusResponse>> getStatus(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(registrations.getStatus(principal)));
    }

    // 현재 비밀번호로 본인을 다시 확인하고 앱으로 스캔할 QR 정보를 반환합니다.
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<PasswordlessRegisterResponse>> register(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody PasswordlessRegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(registrations.register(principal, request.currentPassword())));
    }

    // QR 등록 완료를 확인하고 비밀번호를 랜덤값으로 바꿉니다. 모든 로그인 세션이 끊깁니다.
    @PostMapping("/register/complete")
    public ResponseEntity<Void> completeRegistration(@AuthenticationPrincipal AuthenticatedUser principal) {
        registrations.completeRegistration(principal);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookies.clear().toString()).build();
    }

    // 해지 전 본인 재확인: 회원의 앱으로 승인 요청을 보냅니다.
    @PostMapping("/withdrawal/request")
    public ResponseEntity<ApiResponse<PasswordlessLoginResponse>> requestWithdrawal(
            @AuthenticationPrincipal AuthenticatedUser principal, HttpServletRequest servletRequest) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                registrations.requestWithdrawal(principal, servletRequest.getRemoteAddr())));
    }

    // 해지 재확인(앱 승인) 결과를 반환합니다. 1~2초 간격으로 폴링합니다.
    @PostMapping("/withdrawal/result")
    public ResponseEntity<ApiResponse<PasswordlessLoginStatus>> checkWithdrawal(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody PasswordlessLoginTokenRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                registrations.checkWithdrawal(principal, request.loginToken())));
    }

    // 앱 승인으로 재확인된 요청으로 새 비밀번호를 저장하고 해지합니다. 모든 로그인 세션이 끊깁니다.
    @PostMapping("/withdrawal/confirm")
    public ResponseEntity<Void> confirmWithdrawal(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody PasswordlessWithdrawalRequest request) {
        registrations.confirmWithdrawal(principal, request);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookies.clear().toString()).build();
    }

    // 이메일로 패스워드리스 로그인을 요청합니다. 회원의 앱으로 승인 요청이 갑니다.
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<PasswordlessLoginResponse>> requestLogin(
            @RequestHeader(value = HttpHeaders.ORIGIN, required = false) String origin,
            @Valid @RequestBody PasswordlessLoginRequest request,
            HttpServletRequest servletRequest) {
        verifyOrigin(origin);
        PasswordlessLoginResponse response = logins.requestLogin(
                request.email(), !Boolean.FALSE.equals(request.rememberMe()), servletRequest.getRemoteAddr());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(response));
    }

    // 로그인 승인 결과를 확인합니다. APPROVED면 Access Token과 Refresh Token 쿠키를 함께 줍니다.
    @PostMapping("/login/result")
    public ResponseEntity<ApiResponse<PasswordlessLoginResultResponse>> checkResult(
            @RequestHeader(value = HttpHeaders.ORIGIN, required = false) String origin,
            @Valid @RequestBody PasswordlessLoginTokenRequest request) {
        verifyOrigin(origin);
        LoginResult result = logins.checkResult(request.loginToken());
        if (!result.isApproved()) {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(ApiResponse.ok(PasswordlessLoginResultResponse.of(result.status())));
        }
        SessionTokens tokens = result.tokens();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookies.create(tokens.refreshToken(), tokens.expiresAt(), tokens.rememberMe()).toString())
                .body(ApiResponse.ok(PasswordlessLoginResultResponse.approved(tokens.accessToken())));
    }

    // 승인을 기다리는 로그인 요청을 취소합니다.
    @PostMapping("/login/cancel")
    public ResponseEntity<Void> cancel(
            @RequestHeader(value = HttpHeaders.ORIGIN, required = false) String origin,
            @Valid @RequestBody PasswordlessLoginTokenRequest request) {
        verifyOrigin(origin);
        logins.cancel(request.loginToken());
        return ResponseEntity.noContent().build();
    }

    // 쿠키를 발급하는 로그인 흐름은 허용된 웹페이지에서 보낸 요청만 처리합니다.
    private void verifyOrigin(String origin) {
        if (origin == null || !security.allowedOrigins().contains(origin)) {
            throw new BusinessException(AuthErrorCode.ORIGIN_NOT_ALLOWED);
        }
    }
}
