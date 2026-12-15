package com.preen.preen_backend.inquiry.service;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.UserRole;
import com.preen.preen_backend.inquiry.dto.InquirySummaryResponse;
import com.preen.preen_backend.inquiry.entity.Inquiry;
import com.preen.preen_backend.inquiry.exception.InquiryErrorCode;
import com.preen.preen_backend.inquiry.repository.InquiryRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** 내 문의 목록 조회 로직과 권한을 검증합니다. */
@ExtendWith(MockitoExtension.class)
class InquiryQueryServiceTest {

    @Mock
    private InquiryRepository inquiryRepository;

    @InjectMocks
    private InquiryQueryService inquiryQueryService;

    private final AuthenticatedUser guestUser =
            new AuthenticatedUser(7L, UserRole.GUEST, "test-session");

    private PageRequest pageable(int page, int size) {
        return PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );
    }

    @Test
    @DisplayName("본인의 문의 목록을 요약 DTO로 반환한다")
    void getMyInquiries() {
        long userId = guestUser.userId();

        Instant createdAt =
                Instant.parse("2026-12-08T01:00:00Z");

        Inquiry inquiry = mock(Inquiry.class);

        when(inquiry.getId()).thenReturn(10L);
        when(inquiry.getTitle()).thenReturn("예약 문의");
        when(inquiry.getStatus())
                .thenReturn(Inquiry.InquiryStatus.PENDING);
        when(inquiry.getCreatedAt()).thenReturn(createdAt);

        PageRequest pageable = pageable(0, 20);

        when(inquiryRepository.findByUserId(userId, pageable))
                .thenReturn(new PageImpl<>(
                        List.of(inquiry),
                        pageable,
                        1L
                ));

        PageResponse<InquirySummaryResponse> result =
                inquiryQueryService.getMyInquiries(guestUser, 0, 20);

        assertThat(result.content()).containsExactly(
                new InquirySummaryResponse(
                        10L,
                        "예약 문의",
                        "PENDING",
                        createdAt
                )
        );

        assertThat(result.page()).isZero();
        assertThat(result.size()).isEqualTo(20);
        assertThat(result.totalElements()).isEqualTo(1L);
        assertThat(result.totalPages()).isEqualTo(1);
        assertThat(result.hasNext()).isFalse();

        verify(inquiryRepository)
                .findByUserId(userId, pageable);
    }

    @Test
    @DisplayName("작성한 문의가 없으면 빈 목록을 반환한다")
    void returnsEmptyList() {
        long userId = guestUser.userId();
        PageRequest pageable = pageable(0, 20);

        when(inquiryRepository.findByUserId(userId, pageable))
                .thenReturn(Page.empty(pageable));

        PageResponse<InquirySummaryResponse> result =
                inquiryQueryService.getMyInquiries(guestUser, 0, 20);

        assertThat(result.content()).isEmpty();
        assertThat(result.totalElements()).isZero();
        assertThat(result.totalPages()).isZero();
        assertThat(result.hasNext()).isFalse();

        verify(inquiryRepository)
                .findByUserId(userId, pageable);
    }

    @Test
    @DisplayName("음수 페이지와 0개 요청을 최소값으로 보정한다")
    void correctsInvalidPageAndSize() {
        long userId = guestUser.userId();
        PageRequest pageable = pageable(0, 1);

        when(inquiryRepository.findByUserId(userId, pageable))
                .thenReturn(Page.empty(pageable));

        PageResponse<InquirySummaryResponse> result =
                inquiryQueryService.getMyInquiries(guestUser, -3, 0);

        assertThat(result.page()).isZero();
        assertThat(result.size()).isEqualTo(1);

        verify(inquiryRepository)
                .findByUserId(userId, pageable);
    }

    @Test
    @DisplayName("최대 페이지 크기를 50개로 제한한다")
    void limitsMaximumPageSize() {
        long userId = guestUser.userId();
        PageRequest pageable = pageable(0, 50);

        when(inquiryRepository.findByUserId(userId, pageable))
                .thenReturn(Page.empty(pageable));

        PageResponse<InquirySummaryResponse> result =
                inquiryQueryService.getMyInquiries(guestUser, 0, 1000);

        assertThat(result.size()).isEqualTo(50);

        verify(inquiryRepository)
                .findByUserId(userId, pageable);
    }

    @Test
    @DisplayName("요청한 페이지와 최신순 정렬 조건을 전달한다")
    void passesPageAndSortCondition() {
        long userId = guestUser.userId();
        PageRequest pageable = pageable(2, 10);

        when(inquiryRepository.findByUserId(userId, pageable))
                .thenReturn(Page.empty(pageable));

        PageResponse<InquirySummaryResponse> result =
                inquiryQueryService.getMyInquiries(guestUser, 2, 10);

        assertThat(result.page()).isEqualTo(2);
        assertThat(result.size()).isEqualTo(10);

        verify(inquiryRepository)
                .findByUserId(userId, pageable);
    }

    @Test
    @DisplayName("호스트 회원은 게스트 문의 목록 조회 권한이 없다")
    void hostCannotGetMyInquiries() {
        AuthenticatedUser authUser =
                new AuthenticatedUser(2L, UserRole.HOST, "test-session");

        assertThatThrownBy(() ->
                inquiryQueryService.getMyInquiries(authUser, 0, 20))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(
                                        InquiryErrorCode.INQUIRY_LIST_ACCESS_DENIED
                                )
                );

        verifyNoInteractions(inquiryRepository);
    }

    @Test
    @DisplayName("관리자는 게스트 문의 목록 조회 권한이 없다")
    void adminCannotGetMyInquiries() {
        AuthenticatedUser authUser =
                new AuthenticatedUser(3L, UserRole.ADMIN, "test-session");

        assertThatThrownBy(() ->
                inquiryQueryService.getMyInquiries(authUser, 0, 20))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(
                                        InquiryErrorCode.INQUIRY_LIST_ACCESS_DENIED
                                )
                );

        verifyNoInteractions(inquiryRepository);
    }
}
