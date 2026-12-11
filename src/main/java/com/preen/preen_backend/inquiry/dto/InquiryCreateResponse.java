package com.preen.preen_backend.inquiry.dto;

import com.preen.preen_backend.inquiry.entity.Inquiry;
import java.time.Instant;

/** 문의 작성 완료 응답 데이터입니다. */
public record InquiryCreateResponse(
        Long inquiryId,
        String status,
        Instant createdAt
) {

    /** 저장된 문의 엔티티를 응답 DTO로 변환합니다. */
    public static InquiryCreateResponse of(Inquiry inquiry) {
        return new InquiryCreateResponse(
                inquiry.getId(),
                inquiry.getStatus().name(),
                inquiry.getCreatedAt()
        );
    }
}
