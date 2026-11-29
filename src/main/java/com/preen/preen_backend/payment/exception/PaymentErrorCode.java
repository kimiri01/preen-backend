package com.preen.preen_backend.payment.exception;

import com.preen.preen_backend.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum PaymentErrorCode implements ErrorCode {
    PAYMENT_RESERVATION_NOT_FOUND(HttpStatus.NOT_FOUND, "결제할 예약을 찾을 수 없습니다."),
    PAYMENT_RESERVATION_EXPIRED(HttpStatus.CONFLICT, "예약의 결제 기한이 지났습니다."),
    PAYMENT_RESERVATION_NOT_PENDING(HttpStatus.CONFLICT, "현재 상태에서는 예약을 결제할 수 없습니다."),
    PAYMENT_INVALID_AMOUNT(HttpStatus.CONFLICT, "예약의 결제 금액을 확인해 주세요.");

    private final HttpStatus status;
    private final String message;

    PaymentErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() { return status; }

    @Override
    public String message() { return message; }
}
