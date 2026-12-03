package com.preen.preen_backend.auth.dto;

// 다른 기능(예약 등)에 넘기는 회원의 이름, 휴대전화(복호화한 값, 없으면 null)와 성인 여부입니다.
public record MemberProfileResponse(String name, String phone, boolean adult) {
    @Override
    public String toString() {
        return "MemberProfileResponse[redacted]";
    }
}
