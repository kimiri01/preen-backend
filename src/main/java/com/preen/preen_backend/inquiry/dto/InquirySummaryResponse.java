package com.preen.preen_backend.inquiry.dto;

import java.time.Instant;

/** 내 문의 목록에서 사용하는 문의 요약 응답입니다. */
public record InquirySummaryResponse(
        Long inquiryId,
        String title,
        String status,
        Instant createdAt
) {
}
