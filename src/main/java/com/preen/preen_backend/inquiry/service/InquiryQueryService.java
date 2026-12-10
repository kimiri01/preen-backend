package com.preen.preen_backend.inquiry.service;

import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.inquiry.dto.InquirySummaryResponse;
import com.preen.preen_backend.inquiry.entity.Inquiry;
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

    /** 본인이 작성한 문의를 최신순으로 조회합니다. */
    public PageResponse<InquirySummaryResponse> getMyInquiries(
            long userId,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        PageRequest pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );

        Page<Inquiry> inquiries =
                inquiryRepository.findByUserId(userId, pageable);

        return PageResponse.of(inquiries, this::toSummaryResponse);
    }

    /** 문의 Entity를 목록 응답 DTO로 변환합니다. */
    private InquirySummaryResponse toSummaryResponse(Inquiry inquiry) {
        return new InquirySummaryResponse(
                inquiry.getId(),
                inquiry.getTitle(),
                inquiry.getStatus().name(),
                inquiry.getCreatedAt()
        );
    }
}
