package com.preen.preen_backend.auth.event;

// 비밀번호·앱 승인 로그인 상태가 바뀌었음을 회원에게 메일로 알리기 위한 이벤트입니다.
public record SecurityNoticeEvent(long userId, Kind kind) {
    public enum Kind { PASSWORDLESS_REGISTERED, PASSWORDLESS_WITHDRAWN, PASSWORD_RESET }
}
