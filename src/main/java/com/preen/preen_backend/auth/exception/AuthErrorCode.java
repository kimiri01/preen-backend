package com.preen.preen_backend.auth.exception;

import com.preen.preen_backend.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

// 이메일 인증과 회원가입에서 발생하는 오류를 정의합니다.
public enum AuthErrorCode implements ErrorCode {
    // 회원이나 자격 증명 정보를 찾지 못한 경우에도 같은 로그인 오류를 사용합니다.
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호를 확인해 주세요."),
    ACCOUNT_LOCKED(HttpStatus.TOO_MANY_REQUESTS, "로그인 시도가 잠겼어요. 잠금 해제 후 다시 시도해 주세요."),
    SESSION_INVALID(HttpStatus.UNAUTHORIZED, "다시 로그인해 주세요."),
    SESSION_LOOKUP_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "로그인 상태를 확인할 수 없어요. 잠시 후 다시 시도해 주세요."),
    ORIGIN_NOT_ALLOWED(HttpStatus.FORBIDDEN, "허용되지 않은 주소에서 보낸 요청입니다."),
    SIGNUP_PROOF_INVALID(HttpStatus.BAD_REQUEST, "이메일 인증이 유효하지 않습니다. 다시 인증해 주세요."),
    PASSWORD_RESET_TOKEN_INVALID(HttpStatus.BAD_REQUEST, "재설정 링크가 유효하지 않거나 만료되었습니다. 새 링크를 요청해 주세요."),
    PASSWORD_INVALID(HttpStatus.BAD_REQUEST, "비밀번호 조건 또는 비밀번호 확인이 올바르지 않습니다."),
    WITHDRAWAL_PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST, "현재 비밀번호가 일치하지 않습니다."),
    AGE_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "만 14세 이상부터 가입할 수 있습니다."),
    TERMS_INVALID(HttpStatus.BAD_REQUEST, "약관 버전과 필수 동의 항목을 확인해 주세요."),
    EMAIL_ALREADY_REGISTERED(HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
    RESEND_TOO_SOON(HttpStatus.TOO_MANY_REQUESTS, "인증번호는 60초 후 다시 받을 수 있습니다."),
    CODE_EXPIRED(HttpStatus.BAD_REQUEST, "인증번호가 만료되었습니다. 다시 발송해 주세요."),
    CODE_INVALID(HttpStatus.BAD_REQUEST, "인증번호가 올바르지 않습니다."),
    CODE_ATTEMPTS_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "인증 시도 횟수를 초과했습니다. 다시 발송해 주세요."),
    CODE_ALREADY_VERIFIED(HttpStatus.CONFLICT, "이미 인증이 완료된 요청입니다."),
    MAIL_SEND_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "인증메일을 발송하지 못했습니다. 잠시 후 다시 시도해 주세요."),
    PASSWORDLESS_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Passwordless 인증 서버에 연결할 수 없어요. 잠시 후 다시 시도해 주세요."),
    PASSWORDLESS_REQUEST_FAILED(HttpStatus.BAD_REQUEST, "Passwordless 요청을 처리하지 못했어요. 다시 시도해 주세요."),
    PASSWORDLESS_ALREADY_REGISTERED(HttpStatus.CONFLICT, "이미 Passwordless 로그인에 등록된 계정이에요."),
    PASSWORDLESS_NOT_REGISTERED(HttpStatus.BAD_REQUEST, "Passwordless 로그인에 등록되지 않은 계정이에요."),
    // 가입 여부가 드러나지 않도록, 없는 이메일과 미등록 계정에 같은 오류를 씁니다.
    PASSWORDLESS_LOGIN_UNAVAILABLE(HttpStatus.BAD_REQUEST, "Passwordless 로그인을 사용할 수 없어요. 이메일과 Passwordless 등록 여부를 확인해 주세요."),
    PASSWORDLESS_LOGIN_INVALID(HttpStatus.BAD_REQUEST, "Passwordless 로그인 요청이 만료되었거나 올바르지 않아요. 다시 시도해 주세요."),
    PASSWORDLESS_IN_USE(HttpStatus.FORBIDDEN, "Passwordless 로그인을 사용하는 계정이에요. Passwordless 로그인으로 로그인해 주세요.");

    private final HttpStatus status;
    private final String message;
    AuthErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }
    public HttpStatus status() { return status; }
    public String message() { return message; }
}
