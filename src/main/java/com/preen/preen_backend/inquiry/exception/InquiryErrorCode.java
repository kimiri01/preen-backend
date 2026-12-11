package com.preen.preen_backend.inquiry.exception;

import com.preen.preen_backend.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/** 문의 기능에서 발생하는 업무 오류를 정의합니다. */
public enum InquiryErrorCode implements ErrorCode {

    INQUIRY_ACCESS_DENIED(
            HttpStatus.FORBIDDEN,
            "문의 작성 권한이 없습니다."
    ),

    INQUIRY_LIST_ACCESS_DENIED(
            HttpStatus.FORBIDDEN,
            "문의 목록 조회 권한이 없습니다."
    );

    private final HttpStatus status;
    private final String message;

    InquiryErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String message() {
        return message;
    }
}
