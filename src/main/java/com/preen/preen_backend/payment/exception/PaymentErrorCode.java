
package com.preen.preen_backend.payment.exception;

import com.preen.preen_backend.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

// 결제 준비 과정에서 발생하는 업무 오류를 정의한다.
public enum PaymentErrorCode implements ErrorCode {

    INVALID_PAYMENT_REQUEST(
            HttpStatus.BAD_REQUEST,
            "잘못된 결제 요청입니다."
    ),
    RESERVATION_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "예약을 찾을 수 없습니다."
    ),
    RESERVATION_NOT_PENDING(
            HttpStatus.CONFLICT,
            "결제할 수 있는 예약 상태가 아닙니다."
    ),
    RESERVATION_HOLD_EXPIRED(
            HttpStatus.CONFLICT,
            "예약 대기 시간이 만료되었습니다."
    ),
    INVALID_PAYMENT_AMOUNT(
            HttpStatus.CONFLICT,
            "유효하지 않은 결제 금액입니다."
    ),
    PAYMENT_AMOUNT_MISMATCH(
            HttpStatus.CONFLICT,
            "기존 결제 금액과 예약 금액이 일치하지 않습니다."
    );

    private final HttpStatus status;
    private final String message;

    PaymentErrorCode(HttpStatus status, String message) {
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
