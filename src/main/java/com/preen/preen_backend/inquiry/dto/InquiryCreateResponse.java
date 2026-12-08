package com.preen.preen_backend.inquiry.dto;

import java.time.Instant;

/** 문의 작성 완료 응답 데이터입니다. */
public record InquiryCreateResponse(
        Long inquiryId,
        String status,
        Instant createdAt
) {
}
