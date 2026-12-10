package com.preen.preen_backend.inquiry.controller;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.UserRole;
import com.preen.preen_backend.inquiry.dto.InquiryCreateRequest;
import com.preen.preen_backend.inquiry.dto.InquiryCreateResponse;
import com.preen.preen_backend.inquiry.dto.InquirySummaryResponse;
import com.preen.preen_backend.inquiry.exception.InquiryErrorCode;
import com.preen.preen_backend.inquiry.service.InquiryCommandService;
import com.preen.preen_backend.inquiry.service.InquiryQueryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** 문의 작성 및 목록 조회 API의 회원 권한을 검증합니다. */
@ExtendWith(MockitoExtension.class)
class InquiryControllerTest {

    @Mock
    private InquiryCommandService inquiryCommandService;

    @Mock
    private InquiryQueryService inquiryQueryService;

    @InjectMocks
    private InquiryController inquiryController;

    private final InquiryCreateRequest request =
            new InquiryCreateRequest(
                    "홍길동",
                    "test@example.com",
                    "예약 문의",
                    "문의 내용입니다."
            );

    // 69번 문의 작성 테스트

    @Test
    @DisplayName("게스트 회원은 문의를 작성할 수 있다")
    void guestCanCreateInquiry() {
        AuthenticatedUser authUser =
                new AuthenticatedUser(1L, UserRole.GUEST, "test-session");

        when(inquiryCommandService.createInquiry(1L, request))
                .thenReturn(new InquiryCreateResponse(
                        10L,
                        "PENDING",
                        Instant.parse("2026-12-08T01:00:00Z")
                ));

        assertThat(inquiryController.createInquiry(authUser, request))
                .isNotNull();

        verify(inquiryCommandService).createInquiry(1L, request);
    }

    @Test
    @DisplayName("호스트 회원은 문의 작성 권한이 없다")
    void hostCannotCreateInquiry() {
        AuthenticatedUser authUser =
                new AuthenticatedUser(2L, UserRole.HOST, "test-session");

        assertThatThrownBy(() ->
                inquiryController.createInquiry(authUser, request))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(InquiryErrorCode.INQUIRY_ACCESS_DENIED)
                );

        verifyNoInteractions(inquiryCommandService);
    }

    @Test
    @DisplayName("관리자는 게스트 문의 작성 권한이 없다")
    void adminCannotCreateInquiry() {
        AuthenticatedUser authUser =
                new AuthenticatedUser(3L, UserRole.ADMIN, "test-session");

        assertThatThrownBy(() ->
                inquiryController.createInquiry(authUser, request))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(InquiryErrorCode.INQUIRY_ACCESS_DENIED)
                );

        verifyNoInteractions(inquiryCommandService);
    }

    // 70번 내 문의 목록 조회 테스트

    @Test
    @DisplayName("게스트 회원은 본인의 문의 목록을 조회할 수 있다")
    void guestCanGetMyInquiries() {
        AuthenticatedUser authUser =
                new AuthenticatedUser(1L, UserRole.GUEST, "test-session");

        InquirySummaryResponse inquiry =
                new InquirySummaryResponse(
                        10L,
                        "예약 문의",
                        "PENDING",
                        Instant.parse("2026-12-08T01:00:00Z")
                );

        PageResponse<InquirySummaryResponse> response =
                new PageResponse<>(
                        List.of(inquiry),
                        0,
                        20,
                        1L,
                        1,
                        false
                );

        when(inquiryQueryService.getMyInquiries(1L, 0, 20))
                .thenReturn(response);

        assertThat(inquiryController.getMyInquiries(authUser, 0, 20))
                .isNotNull();

        verify(inquiryQueryService).getMyInquiries(1L, 0, 20);
        verifyNoInteractions(inquiryCommandService);
    }

    @Test
    @DisplayName("호스트 회원은 게스트 문의 목록 조회 권한이 없다")
    void hostCannotGetMyInquiries() {
        AuthenticatedUser authUser =
                new AuthenticatedUser(2L, UserRole.HOST, "test-session");

        assertThatThrownBy(() ->
                inquiryController.getMyInquiries(authUser, 0, 20))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(
                                        InquiryErrorCode.INQUIRY_LIST_ACCESS_DENIED
                                )
                );

        verifyNoInteractions(inquiryQueryService);
    }

    @Test
    @DisplayName("관리자는 게스트 문의 목록 조회 권한이 없다")
    void adminCannotGetMyInquiries() {
        AuthenticatedUser authUser =
                new AuthenticatedUser(3L, UserRole.ADMIN, "test-session");

        assertThatThrownBy(() ->
                inquiryController.getMyInquiries(authUser, 0, 20))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(
                                        InquiryErrorCode.INQUIRY_LIST_ACCESS_DENIED
                                )
                );

        verifyNoInteractions(inquiryQueryService);
    }
}
