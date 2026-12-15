package com.preen.preen_backend.inquiry.dto;

import com.preen.preen_backend.inquiry.entity.Inquiry;

import java.time.Instant;

/** 내 문의 목록에서 사용하는 문의 요약 응답입니다. */
public record InquirySummaryResponse(
        Long inquiryId,
        String title,
        String status,
        Instant createdAt
) {

    /** 문의 Entity를 목록 응답 DTO로 변환합니다. */
    public static InquirySummaryResponse of(Inquiry inquiry) {
        return new InquirySummaryResponse(
                inquiry.getId(),
                inquiry.getTitle(),
                inquiry.getStatus().name(),
                inquiry.getCreatedAt()
        );
    }
}
