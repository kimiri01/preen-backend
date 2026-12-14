
package com.preen.preen_backend.auth.controller;

import com.preen.preen_backend.auth.config.RefreshTokenCookie;
import com.preen.preen_backend.auth.dto.WithdrawalRequest;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.service.WithdrawalService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.SecurityProperties;
import jakarta.validation.Validation;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WithdrawalControllerTest {

    private static final String ORIGIN =
            "http://localhost:5173";

    private static final String PASSWORD =
            "TestPassword123!";

    private final WithdrawalService service =
            mock(WithdrawalService.class);

    private final RefreshTokenCookie cookies =
            mock(RefreshTokenCookie.class);

    private final SecurityProperties security =
            new SecurityProperties(List.of(ORIGIN));

    private final AuthenticatedUser principal =
            mock(AuthenticatedUser.class);

    private WithdrawalController controller;

    @BeforeEach
    void setUp() {
        controller = new WithdrawalController(
                service,
                cookies,
                security
        );
    }

    // 정상 탈퇴 시 204 응답과 쿠키 삭제 헤더를 반환합니다.
    @Test
    void returnsNoContentAndClearsCookie() {
        ResponseCookie clearedCookie =
                ResponseCookie.from("refreshToken", "")
                        .maxAge(0)
                        .httpOnly(true)
                        .build();

        when(cookies.clear()).thenReturn(clearedCookie);

        var response = controller.withdraw(
                ORIGIN,
                principal,
                new WithdrawalRequest(PASSWORD));

        assertEquals(
                HttpStatus.NO_CONTENT,
                response.getStatusCode());

        assertEquals(
                clearedCookie.toString(),
                response.getHeaders()
                        .getFirst(HttpHeaders.SET_COOKIE));

        assertEquals(
                "no-store",
                response.getHeaders().getCacheControl());

        verify(service).withdraw(principal, PASSWORD);
    }

    // 허용되지 않은 Origin의 요청을 거절합니다.
    @Test
    void rejectsDisallowedOrigin() {
        var exception = assertThrows(
                BusinessException.class,
                () -> controller.withdraw(
                        "https://invalid.example",
                        principal,
                        new WithdrawalRequest(PASSWORD)));

        assertEquals(
                AuthErrorCode.ORIGIN_NOT_ALLOWED,
                exception.getErrorCode());

        verifyNoInteractions(service, cookies);
    }

    // Origin이 없는 요청을 거절합니다.
    @Test
    void rejectsMissingOrigin() {
        var exception = assertThrows(
                BusinessException.class,
                () -> controller.withdraw(
                        null,
                        principal,
                        new WithdrawalRequest(PASSWORD)));

        assertEquals(
                AuthErrorCode.ORIGIN_NOT_ALLOWED,
                exception.getErrorCode());

        verifyNoInteractions(service, cookies);
    }

    // 비밀번호 불일치 시 쿠키를 삭제하지 않습니다.
    @Test
    void preservesCookieWhenPasswordIsIncorrect() {
        doThrow(new BusinessException(
                AuthErrorCode.WITHDRAWAL_PASSWORD_MISMATCH))
                .when(service)
                .withdraw(principal, PASSWORD);

        var exception = assertThrows(
                BusinessException.class,
                () -> controller.withdraw(
                        ORIGIN,
                        principal,
                        new WithdrawalRequest(PASSWORD)));

        assertEquals(
                AuthErrorCode.WITHDRAWAL_PASSWORD_MISMATCH,
                exception.getErrorCode());

        assertEquals(
                HttpStatus.BAD_REQUEST,
                AuthErrorCode.WITHDRAWAL_PASSWORD_MISMATCH.status());

        verifyNoInteractions(cookies);
    }

    // 비밀번호가 비어 있는 요청 DTO를 검증합니다.
    @Test
    void rejectsBlankPassword() {
        try (var factory =
                     Validation.buildDefaultValidatorFactory()) {

            var validator = factory.getValidator();

            assertFalse(validator.validate(
                    new WithdrawalRequest("")).isEmpty());

            assertFalse(validator.validate(
                    new WithdrawalRequest("   ")).isEmpty());

            assertFalse(validator.validate(
                    new WithdrawalRequest(null)).isEmpty());

            assertTrue(validator.validate(
                    new WithdrawalRequest(PASSWORD)).isEmpty());
        }
    }
}
