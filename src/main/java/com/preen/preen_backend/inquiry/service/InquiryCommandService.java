package com.preen.preen_backend.inquiry.service;

import com.preen.preen_backend.common.util.EmailUtil;
import com.preen.preen_backend.inquiry.dto.InquiryCreateRequest;
import com.preen.preen_backend.inquiry.dto.InquiryCreateResponse;
import com.preen.preen_backend.inquiry.entity.Inquiry;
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
            long userId,
            InquiryCreateRequest request
    ) {
        Inquiry inquiry = Inquiry.create(
                userId,
                request.name().strip(),
                EmailUtil.normalize(request.email()),
                request.title().strip(),
                request.content().strip()
        );

        Inquiry savedInquiry = inquiryRepository.save(inquiry);

        return new InquiryCreateResponse(
                savedInquiry.getId(),
                savedInquiry.getStatus().name(),
                savedInquiry.getCreatedAt()
        );
    }
}
