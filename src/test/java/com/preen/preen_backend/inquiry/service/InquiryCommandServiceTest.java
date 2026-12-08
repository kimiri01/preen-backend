package com.preen.preen_backend.inquiry.service;

import com.preen.preen_backend.inquiry.dto.InquiryCreateRequest;
import com.preen.preen_backend.inquiry.dto.InquiryCreateResponse;
import com.preen.preen_backend.inquiry.entity.Inquiry;
import com.preen.preen_backend.inquiry.repository.InquiryRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 문의 작성 서비스의 동작을 DB 연결 없이 검증합니다. */
@ExtendWith(MockitoExtension.class)
class InquiryCommandServiceTest {

    @Mock
    private InquiryRepository inquiryRepository;

    @InjectMocks
    private InquiryCommandService inquiryCommandService;

    @Test
    @DisplayName("회원이 문의를 작성하면 답변 대기 상태로 저장된다")
    void createInquirySuccess() {

        // given: 문의 작성에 필요한 데이터를 준비합니다.
        long userId = 1L;
        Instant createdAt = Instant.parse("2026-12-08T01:00:00Z");

        InquiryCreateRequest request = new InquiryCreateRequest(
                "홍길동",
                "Test@Example.COM",
                "예약 문의",
                "예약 정보를 확인하고 싶습니다."
        );

        Inquiry savedInquiry = mock(Inquiry.class);

        when(savedInquiry.getId()).thenReturn(10L);
        when(savedInquiry.getStatus())
                .thenReturn(Inquiry.InquiryStatus.PENDING);
        when(savedInquiry.getCreatedAt()).thenReturn(createdAt);

        when(inquiryRepository.save(any(Inquiry.class)))
                .thenReturn(savedInquiry);

        // when: 문의 작성 서비스를 실행합니다.
        InquiryCreateResponse response =
                inquiryCommandService.createInquiry(userId, request);

        // then: 등록 결과가 예상한 값과 일치하는지 검증합니다.
        assertThat(response.inquiryId()).isEqualTo(10L);
        assertThat(response.status()).isEqualTo("PENDING");
        assertThat(response.createdAt()).isEqualTo(createdAt);

        // 실제 Repository에 전달된 문의 객체를 검증합니다.
        ArgumentCaptor<Inquiry> captor =
                ArgumentCaptor.forClass(Inquiry.class);

        verify(inquiryRepository).save(captor.capture());

        Inquiry inquiry = captor.getValue();

        assertThat(inquiry.getUserId()).isEqualTo(userId);
        assertThat(inquiry.getName()).isEqualTo("홍길동");
        assertThat(inquiry.getEmail()).isEqualTo("test@example.com");
        assertThat(inquiry.getTitle()).isEqualTo("예약 문의");
        assertThat(inquiry.getContent())
                .isEqualTo("예약 정보를 확인하고 싶습니다.");
        assertThat(inquiry.getStatus())
                .isEqualTo(Inquiry.InquiryStatus.PENDING);
    }
}
