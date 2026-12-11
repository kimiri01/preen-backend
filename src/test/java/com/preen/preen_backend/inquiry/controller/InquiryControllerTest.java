package com.preen.preen_backend.inquiry.controller;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.UserRole;
import com.preen.preen_backend.inquiry.dto.InquiryCreateRequest;
import com.preen.preen_backend.inquiry.dto.InquiryCreateResponse;
import com.preen.preen_backend.inquiry.exception.InquiryErrorCode;
import com.preen.preen_backend.inquiry.service.InquiryCommandService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** 문의 작성 API의 요청 전달 및 응답 처리를 검증합니다. */
@ExtendWith(MockitoExtension.class)
class InquiryControllerTest {

    @Mock
    private InquiryCommandService inquiryCommandService;

    @InjectMocks
    private InquiryController inquiryController;

    private final InquiryCreateRequest request =
            new InquiryCreateRequest(
                    "홍길동",
                    "test@example.com",
                    "예약 문의",
                    "문의 내용입니다."
            );

    @Test
    @DisplayName("인증된 회원과 문의 작성 요청을 서비스에 전달한다")
    void guestCanCreateInquiry() {
        AuthenticatedUser authUser =
                new AuthenticatedUser(1L, UserRole.GUEST, "test-session");

        InquiryCreateResponse response = new InquiryCreateResponse(
                10L,
                "PENDING",
                Instant.parse("2026-12-08T01:00:00Z")
        );

        when(inquiryCommandService.createInquiry(authUser, request))
                .thenReturn(response);

        assertThat(inquiryController.createInquiry(authUser, request))
                .isNotNull();

        verify(inquiryCommandService).createInquiry(authUser, request);
    }

    @Test
    @DisplayName("서비스에서 발생한 문의 작성 권한 오류를 전달한다")
    void propagatesAccessDeniedException() {
        AuthenticatedUser authUser =
                new AuthenticatedUser(2L, UserRole.HOST, "test-session");

        when(inquiryCommandService.createInquiry(authUser, request))
                .thenThrow(new BusinessException(
                        InquiryErrorCode.INQUIRY_ACCESS_DENIED
                ));

        assertThatThrownBy(() ->
                inquiryController.createInquiry(authUser, request))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(InquiryErrorCode.INQUIRY_ACCESS_DENIED)
                );

        verify(inquiryCommandService).createInquiry(authUser, request);
    }
}
