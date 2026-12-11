package com.preen.preen_backend.inquiry.service;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.UserRole;
import com.preen.preen_backend.common.util.EmailUtil;
import com.preen.preen_backend.inquiry.dto.InquiryCreateRequest;
import com.preen.preen_backend.inquiry.dto.InquiryCreateResponse;
import com.preen.preen_backend.inquiry.entity.Inquiry;
import com.preen.preen_backend.inquiry.exception.InquiryErrorCode;
import com.preen.preen_backend.inquiry.repository.InquiryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 회원의 문의 등록을 처리합니다. */
@Service
@RequiredArgsConstructor
public class InquiryCommandService {

    private final InquiryRepository inquiryRepository;

    @Transactional
    public InquiryCreateResponse createInquiry(
            AuthenticatedUser authUser,
            InquiryCreateRequest request
    ) {
        // 게스트 회원만 문의를 작성할 수 있도록 권한을 확인합니다.
        if (authUser.role() != UserRole.GUEST) {
            throw new BusinessException(
                    InquiryErrorCode.INQUIRY_ACCESS_DENIED
            );
        }

        Inquiry inquiry = Inquiry.create(
                authUser.userId(),
                request.name().strip(),
                EmailUtil.normalize(request.email()),
                request.title().strip(),
                request.content().strip()
        );

        Inquiry savedInquiry = inquiryRepository.save(inquiry);

        return InquiryCreateResponse.of(savedInquiry);
    }
}
