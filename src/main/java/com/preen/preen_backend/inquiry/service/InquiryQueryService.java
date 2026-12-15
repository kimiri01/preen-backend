package com.preen.preen_backend.inquiry.service;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.UserRole;
import com.preen.preen_backend.inquiry.dto.InquirySummaryResponse;
import com.preen.preen_backend.inquiry.entity.Inquiry;
import com.preen.preen_backend.inquiry.exception.InquiryErrorCode;
import com.preen.preen_backend.inquiry.repository.InquiryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 로그인 회원의 문의 목록 조회를 담당합니다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InquiryQueryService {

    private static final int MAX_PAGE_SIZE = 50;

    private final InquiryRepository inquiryRepository;

    /**
     * 본인이 작성한 문의를 최신순으로 조회합니다.
     */
    public PageResponse<InquirySummaryResponse> getMyInquiries(
            AuthenticatedUser authUser,
            int page,
            int size
    ) {
        // 게스트 회원만 문의 목록을 조회할 수 있도록 권한을 확인합니다.
        if (authUser.role() != UserRole.GUEST) {
            throw new BusinessException(
                    InquiryErrorCode.INQUIRY_LIST_ACCESS_DENIED
            );
        }

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        PageRequest pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );

        Page<Inquiry> inquiries =
                inquiryRepository.findByUserId(authUser.userId(), pageable);

        return PageResponse.of(inquiries, InquirySummaryResponse::of);
    }
}
