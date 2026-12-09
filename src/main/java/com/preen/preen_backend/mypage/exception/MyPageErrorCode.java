package com.preen.preen_backend.mypage.exception;

import com.preen.preen_backend.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/** 마이페이지 계정 관리에서 발생하는 오류 */
public enum MyPageErrorCode implements ErrorCode {
    CURRENT_PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST, "현재 비밀번호가 올바르지 않습니다."),
    PASSWORD_CONFIRM_MISMATCH(HttpStatus.BAD_REQUEST, "새 비밀번호와 비밀번호 확인이 일치하지 않습니다."),
    PASSWORD_SAME_AS_CURRENT(HttpStatus.BAD_REQUEST, "현재 비밀번호와 다른 비밀번호를 입력해 주세요."),
    PASSWORD_POLICY_VIOLATION(HttpStatus.BAD_REQUEST, "비밀번호는 영문·숫자·특수문자를 포함해 8~50자로 입력해 주세요.");

    private final HttpStatus status;
    private final String message;

    MyPageErrorCode(HttpStatus status, String message) {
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
