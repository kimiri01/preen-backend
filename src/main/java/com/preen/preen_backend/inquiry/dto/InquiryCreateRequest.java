package com.preen.preen_backend.inquiry.dto;

import com.preen.preen_backend.common.util.EmailUtil;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.nio.charset.StandardCharsets;

/** 문의 작성 요청 데이터입니다. */
public record InquiryCreateRequest(

        @NotBlank(message = "이름을 입력해 주세요.")
        @Size(max = 100, message = "이름은 100자 이하로 입력해 주세요.")
        String name,

        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "올바른 이메일 형식을 입력해 주세요.")
        @Size(max = 254, message = "이메일은 254자 이하로 입력해 주세요.")
        String email,

        @NotBlank(message = "문의 제목을 입력해 주세요.")
        @Size(max = 200, message = "제목은 200자 이하로 입력해 주세요.")
        String title,

        @NotBlank(message = "문의 내용을 입력해 주세요.")
        @Size(max = 5000, message = "문의 내용은 5000자 이하로 입력해 주세요.")
        String content

) {

    /** 정규화된 이메일의 암호화 저장 가능 길이를 검증합니다. */
    @AssertTrue(message = "이메일의 데이터 길이가 너무 깁니다.")
    public boolean isEmailStorageLengthValid() {
        if (email == null) {
            return true;
        }

        return EmailUtil.normalize(email)
                .getBytes(StandardCharsets.UTF_8).length <= 353;
    }
}
