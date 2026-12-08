package com.preen.preen_backend.payment.exception;

import com.preen.preen_backend.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum PaymentErrorCode implements ErrorCode {
    PAYMENT_RESERVATION_NOT_FOUND(HttpStatus.NOT_FOUND, "결제할 예약을 찾을 수 없습니다."),
    PAYMENT_RESERVATION_EXPIRED(HttpStatus.CONFLICT, "예약의 결제 기한이 지났습니다."),
    PAYMENT_RESERVATION_NOT_PENDING(HttpStatus.CONFLICT, "현재 상태에서는 예약을 결제할 수 없습니다."),
    PAYMENT_INVALID_AMOUNT(HttpStatus.CONFLICT, "예약의 결제 금액을 확인해 주세요."),
    PAYMENT_ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "결제 주문을 찾을 수 없습니다."),
    PAYMENT_ORDER_NOT_READY(HttpStatus.CONFLICT, "현재 상태에서는 결제를 승인할 수 없습니다."),
    PAYMENT_HOLD_UNAVAILABLE(HttpStatus.CONFLICT, "예약의 객실 확보 상태를 확인할 수 없습니다."),
    PAYMENT_CONFIRM_MISMATCH(HttpStatus.CONFLICT, "이미 승인된 주문의 결제 정보와 일치하지 않습니다."),
    PAYMENT_TOSS_NOT_DONE(HttpStatus.CONFLICT, "토스에서 결제 완료 상태를 확인할 수 없습니다."),
    PAYMENT_TOSS_TEST_KEY_REQUIRED(HttpStatus.SERVICE_UNAVAILABLE, "토스 테스트 결제가 설정되지 않았습니다."),
    PAYMENT_TOSS_REJECTED(HttpStatus.PAYMENT_REQUIRED, "토스에서 결제 승인 요청을 거절했습니다."),
    PAYMENT_TOSS_RESULT_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "토스 결제 승인 결과를 확인할 수 없습니다."),
    PAYMENT_TOSS_CANCEL_FAILED(HttpStatus.BAD_GATEWAY, "결제 취소에 실패했습니다. 잠시 후 다시 시도해 주세요.");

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
