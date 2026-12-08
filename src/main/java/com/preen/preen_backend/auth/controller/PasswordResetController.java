package com.preen.preen_backend.auth.controller;

import com.preen.preen_backend.auth.dto.PasswordResetConfirmRequest;
import com.preen.preen_backend.auth.dto.PasswordResetLinkRequest;
import com.preen.preen_backend.auth.service.PasswordResetService;
import com.preen.preen_backend.common.util.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/password-reset")
@RequiredArgsConstructor
public class PasswordResetController {
    private static final int REQUESTS_PER_IP = 5;

    private final PasswordResetService passwordResetService;
    private final RateLimiter rateLimiter;

    /** 비밀번호 재설정 링크를 메일로 보낸다. 가입하지 않은 이메일이어도 같은 204로 응답한다. */
    @PostMapping("/request")
    public ResponseEntity<Void> requestLink(
            @Valid @RequestBody PasswordResetLinkRequest request, HttpServletRequest httpRequest) {
        rateLimiter.check("password-reset-ip:" + httpRequest.getRemoteAddr(), REQUESTS_PER_IP);
        passwordResetService.requestLink(request.email());
        return ResponseEntity.noContent().build();
    }

    /** 메일의 토큰으로 새 비밀번호를 저장하고, 모든 기기에서 로그아웃시킨다. */
    @PostMapping("/confirm")
    public ResponseEntity<Void> confirm(@Valid @RequestBody PasswordResetConfirmRequest request) {
        passwordResetService.changePassword(request.token(), request.newPassword());
        return ResponseEntity.noContent().build();
    }
}
