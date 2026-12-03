package com.preen.preen_backend.mypage.dto;

/**
 * 계정 관리 "내 정보" 탭 (Should 02)
 *
 * @param phone 저장된 휴대전화. 없으면 null (회원가입에서 받지 않으므로 처음에는 비어 있음)
 */
public record MyProfileResponse(String name, String email, String phone) {
}
