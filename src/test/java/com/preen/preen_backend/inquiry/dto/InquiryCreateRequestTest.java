package com.preen.preen_backend.inquiry.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 문의 작성 요청의 입력값 검증 규칙을 테스트합니다. */
class InquiryCreateRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    @DisplayName("정상적인 문의 작성 요청은 검증을 통과한다")
    void validRequest() {
        InquiryCreateRequest request = new InquiryCreateRequest(
                "홍길동",
                "test@example.com",
                "예약 문의",
                "예약 정보를 확인하고 싶습니다."
        );

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    @DisplayName("이름이 비어 있으면 검증에 실패한다")
    void blankName() {
        InquiryCreateRequest request = new InquiryCreateRequest(
                "",
                "test@example.com",
                "예약 문의",
                "문의 내용입니다."
        );

        assertThat(validator.validate(request))
                .anyMatch(error ->
                        error.getPropertyPath().toString().equals("name"));
    }

    @Test
    @DisplayName("이메일 형식이 잘못되면 검증에 실패한다")
    void invalidEmail() {
        InquiryCreateRequest request = new InquiryCreateRequest(
                "홍길동",
                "invalid-email",
                "예약 문의",
                "문의 내용입니다."
        );

        assertThat(validator.validate(request))
                .anyMatch(error ->
                        error.getPropertyPath().toString().equals("email"));
    }

    @Test
    @DisplayName("제목이 비어 있으면 검증에 실패한다")
    void blankTitle() {
        InquiryCreateRequest request = new InquiryCreateRequest(
                "홍길동",
                "test@example.com",
                "",
                "문의 내용입니다."
        );

        assertThat(validator.validate(request))
                .anyMatch(error ->
                        error.getPropertyPath().toString().equals("title"));
    }

    @Test
    @DisplayName("문의 내용이 비어 있으면 검증에 실패한다")
    void blankContent() {
        InquiryCreateRequest request = new InquiryCreateRequest(
                "홍길동",
                "test@example.com",
                "예약 문의",
                ""
        );

        assertThat(validator.validate(request))
                .anyMatch(error ->
                        error.getPropertyPath().toString().equals("content"));
    }

    @Test
    @DisplayName("문의 내용이 5000자를 초과하면 검증에 실패한다")
    void contentTooLong() {
        InquiryCreateRequest request = new InquiryCreateRequest(
                "홍길동",
                "test@example.com",
                "예약 문의",
                "가".repeat(5001)
        );

        assertThat(validator.validate(request))
                .anyMatch(error ->
                        error.getPropertyPath().toString().equals("content"));
    }

    @Test
    @DisplayName("이메일의 암호화 저장 가능 길이를 초과하면 검증에 실패한다")
    void emailStorageLengthExceeded() {
        InquiryCreateRequest request = new InquiryCreateRequest(
                "홍길동",
                "가".repeat(120) + "@example.com",
                "예약 문의",
                "문의 내용입니다."
        );

        assertThat(validator.validate(request))
                .anyMatch(error ->
                        error.getPropertyPath().toString()
                                .equals("emailStorageLengthValid"));
    }
}
