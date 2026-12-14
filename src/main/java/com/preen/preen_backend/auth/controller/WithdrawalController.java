
package com.preen.preen_backend.auth.controller;

import com.preen.preen_backend.auth.config.RefreshTokenCookie;
import com.preen.preen_backend.auth.dto.WithdrawalRequest;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.service.WithdrawalService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.SecurityProperties;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class WithdrawalController {

    private final WithdrawalService withdrawalService;
    private final RefreshTokenCookie cookies;
    private final SecurityProperties security;

    // 현재 비밀번호를 확인하여 로그인한 회원 본인을 탈퇴 처리합니다.
    @PostMapping("/withdraw")
    public ResponseEntity<Void> withdraw(
            @RequestHeader(
                    value = HttpHeaders.ORIGIN,
                    required = false
            ) String origin,
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody WithdrawalRequest request) {

        boolean allowedOrigin = origin != null
                && security.allowedOrigins().contains(origin);

        if (!allowedOrigin) {
            throw new BusinessException(
                    AuthErrorCode.ORIGIN_NOT_ALLOWED);
        }

        withdrawalService.withdraw(principal, request.password());

        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .header(
                        HttpHeaders.SET_COOKIE,
                        cookies.clear().toString()
                )
                .build();
    }
}
