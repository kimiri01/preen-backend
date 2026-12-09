package com.preen.preen_backend.mypage.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 내 정보 저장 요청. 이메일은 로그인 아이디라서 받지 않는다.
 *
 * @param phone 비우면(빈 문자열·null) 저장된 휴대전화를 지운다
 */
public record MyProfileUpdateRequest(
        @NotBlank(message = "이름을 입력해 주세요.")
        @Size(max = 50, message = "이름은 50자 이하로 입력해 주세요.") String name,
        @Pattern(regexp = "^$|^01[016789]-?\\d{3,4}-?\\d{4}$",
                message = "휴대전화 번호 형식이 올바르지 않습니다. (예: 010-1234-5678)") String phone
) {
}
