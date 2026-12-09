package com.preen.preen_backend.favorite.exception;

import com.preen.preen_backend.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/** 찜 기능에서 발생하는 오류 */
public enum FavoriteErrorCode implements ErrorCode {
    ACCOMMODATION_NOT_FOUND(HttpStatus.NOT_FOUND, "숙소를 찾을 수 없습니다.");

    private final HttpStatus status;
    private final String message;

    FavoriteErrorCode(HttpStatus status, String message) {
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
