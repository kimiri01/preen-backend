package com.preen.preen_backend.review.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.review.dto.ReviewCreateRequest;
import com.preen.preen_backend.review.dto.ReviewResponse;
import com.preen.preen_backend.review.entity.Review;
import com.preen.preen_backend.review.entity.Review.ReviewStatus;
import com.preen.preen_backend.review.exception.ReviewErrorCode;
import com.preen.preen_backend.review.repository.ReviewRepository;
import com.preen.preen_backend.review.repository.ReviewReservationRepository;
import com.preen.preen_backend.review.repository.ReviewReservationRepository.ReviewTarget;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

/** 음악 리뷰 작성(ReviewCommandService) 단위 테스트 */
class ReviewCommandServiceTest {

    private static final long RESERVATION_ID = 10L;
    private static final String RESERVATION_NO = "R261201-K7M2Q9XWPB4T";
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);
    private static final ReviewCreateRequest REQUEST = new ReviewCreateRequest(5, " 4uLU6hMCjMI75M1A2tKUQC ");

    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final ReviewReservationRepository reviewReservations = mock(ReviewReservationRepository.class);
    private final ReviewCommandService service = new ReviewCommandService(reviews, reviewReservations);

    private void givenReservation(long ownerId, String status, LocalDate checkOut) {
        when(reviewReservations.findByReservationId(RESERVATION_ID))
                .thenReturn(Optional.of(new ReviewTarget(RESERVATION_ID, RESERVATION_NO, ownerId, status, checkOut, 7L)));
    }

    @Test
    @DisplayName("이용 완료(COMPLETED)한 내 예약에 리뷰를 저장한다")
    void createReviewForCompletedReservation() {
        givenReservation(1L, "COMPLETED", TODAY.minusDays(3));

        ReviewResponse response = service.createReview(1L, RESERVATION_ID, REQUEST);

        ArgumentCaptor<Review> saved = ArgumentCaptor.forClass(Review.class);
        verify(reviews).saveAndFlush(saved.capture());
        Review review = saved.getValue();
        assertEquals(10L, review.getReservationId());
        assertEquals(7L, review.getAccommodationId());
        assertEquals(1L, review.getUserId());
        assertEquals(5, review.getRating());
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", review.getSpotifyTrackId());
        assertEquals(ReviewStatus.VISIBLE, review.getStatus());
        assertEquals(RESERVATION_NO, response.reservationNo());
        assertEquals(7L, response.accommodationId());
    }

    @Test
    @DisplayName("체크아웃 날이어도 아직 이용 완료로 바뀌지 않은 결제 완료(CONFIRMED) 예약은 REVIEW_NOT_ALLOWED")
    void rejectConfirmedReservationOnCheckOutDay() {
        givenReservation(1L, "CONFIRMED", TODAY);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createReview(1L, RESERVATION_ID, REQUEST));

        assertEquals(ReviewErrorCode.REVIEW_NOT_ALLOWED, error.getErrorCode());
        verify(reviews, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("체크아웃 전이면 REVIEW_NOT_ALLOWED")
    void rejectBeforeCheckOut() {
        givenReservation(1L, "CONFIRMED", TODAY.plusDays(1));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createReview(1L, RESERVATION_ID, REQUEST));

        assertEquals(ReviewErrorCode.REVIEW_NOT_ALLOWED, error.getErrorCode());
        verify(reviews, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("취소된 예약은 체크아웃 날이 지나도 REVIEW_NOT_ALLOWED")
    void rejectCancelledReservation() {
        givenReservation(1L, "CANCELLED", TODAY.minusDays(1));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createReview(1L, RESERVATION_ID, REQUEST));

        assertEquals(ReviewErrorCode.REVIEW_NOT_ALLOWED, error.getErrorCode());
    }

    @Test
    @DisplayName("남의 예약이면 있는지 알려 주지 않도록 RESERVATION_NOT_FOUND")
    void hideOtherUsersReservation() {
        givenReservation(2L, "COMPLETED", TODAY.minusDays(1));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createReview(1L, RESERVATION_ID, REQUEST));

        assertEquals(ReviewErrorCode.RESERVATION_NOT_FOUND, error.getErrorCode());
        verify(reviews, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("없는 예약 ID면 RESERVATION_NOT_FOUND")
    void rejectUnknownReservation() {
        when(reviewReservations.findByReservationId(RESERVATION_ID)).thenReturn(Optional.empty());

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createReview(1L, RESERVATION_ID, REQUEST));

        assertEquals(ReviewErrorCode.RESERVATION_NOT_FOUND, error.getErrorCode());
    }

    @Test
    @DisplayName("이미 리뷰를 남긴 예약이면 REVIEW_ALREADY_EXISTS")
    void rejectSecondReview() {
        givenReservation(1L, "COMPLETED", TODAY.minusDays(1));
        when(reviews.existsByReservationId(10L)).thenReturn(true);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createReview(1L, RESERVATION_ID, REQUEST));

        assertEquals(ReviewErrorCode.REVIEW_ALREADY_EXISTS, error.getErrorCode());
        verify(reviews, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("동시에 들어온 요청이 먼저 저장해서 유니크 키 오류가 나면 REVIEW_ALREADY_EXISTS")
    void treatDuplicateKeyAsAlreadyExists() {
        givenReservation(1L, "COMPLETED", TODAY.minusDays(1));
        when(reviews.saveAndFlush(any(Review.class)))
                .thenThrow(new DataIntegrityViolationException("uk_reviews_reservation"));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createReview(1L, RESERVATION_ID, REQUEST));

        assertEquals(ReviewErrorCode.REVIEW_ALREADY_EXISTS, error.getErrorCode());
    }
}
