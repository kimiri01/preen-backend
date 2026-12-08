package com.preen.preen_backend.inquiry.controller;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.UserRole;
import com.preen.preen_backend.inquiry.dto.InquiryCreateRequest;
import com.preen.preen_backend.inquiry.dto.InquiryCreateResponse;
import com.preen.preen_backend.inquiry.exception.InquiryErrorCode;
import com.preen.preen_backend.inquiry.service.InquiryCommandService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 로그인한 게스트 회원의 문의 작성 API입니다. */
@RestController
@RequiredArgsConstructor
public class InquiryController {

    private final InquiryCommandService inquiryCommandService;

    @PostMapping("/api/inquiries")
    public ApiResponse<InquiryCreateResponse> createInquiry(
            @AuthenticationPrincipal AuthenticatedUser authUser,
            @Valid @RequestBody InquiryCreateRequest request
    ) {
        // 게스트 회원만 문의를 작성할 수 있도록 권한을 확인합니다.
        if (authUser.role() != UserRole.GUEST) {
            throw new BusinessException(
                    InquiryErrorCode.INQUIRY_ACCESS_DENIED
            );
        }

        return ApiResponse.ok(
                inquiryCommandService.createInquiry(
                        authUser.userId(),
                        request
                )
        );
    }
}
