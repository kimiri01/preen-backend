package com.preen.preen_backend.review.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.review.dto.ReviewResponse;
import com.preen.preen_backend.review.entity.Review;
import com.preen.preen_backend.review.exception.ReviewErrorCode;
import com.preen.preen_backend.review.repository.ReviewRepository;
import com.preen.preen_backend.review.repository.ReviewReservationRepository;
import com.preen.preen_backend.review.repository.ReviewReservationRepository.ReviewTarget;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 내 예약 리뷰 조회(MyReviewQueryService) 단위 테스트 */
class MyReviewQueryServiceTest {

    private static final long RESERVATION_ID = 10L;
    private static final String RESERVATION_NO = "R261201-K7M2Q9XWPB4T";

    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final ReviewReservationRepository reviewReservations = mock(ReviewReservationRepository.class);
    private final MyReviewQueryService service = new MyReviewQueryService(reviews, reviewReservations);

    private void givenReservation(long ownerId) {
        when(reviewReservations.findByReservationId(RESERVATION_ID)).thenReturn(Optional.of(
                new ReviewTarget(RESERVATION_ID, RESERVATION_NO, ownerId, "COMPLETED", LocalDate.of(2026, 12, 3), 7L)));
    }

    @Test
    @DisplayName("내 예약에 남긴 리뷰를 예약번호와 함께 돌려준다")
    void getMyReview() {
        givenReservation(1L);
        when(reviews.findByReservationId(10L))
                .thenReturn(Optional.of(Review.create(10L, 7L, 1L, 4, "4uLU6hMCjMI75M1A2tKUQC")));

        ReviewResponse response = service.getMyReview(1L, RESERVATION_ID);

        assertEquals(RESERVATION_NO, response.reservationNo());
        assertEquals(7L, response.accommodationId());
        assertEquals(4, response.rating());
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", response.spotifyTrackId());
    }

    @Test
    @DisplayName("아직 리뷰를 남기지 않았으면 null")
    void returnNullWhenNotReviewed() {
        givenReservation(1L);
        when(reviews.findByReservationId(10L)).thenReturn(Optional.empty());

        assertNull(service.getMyReview(1L, RESERVATION_ID));
    }

    @Test
    @DisplayName("남의 예약이면 있는지 알려 주지 않도록 RESERVATION_NOT_FOUND")
    void hideOtherUsersReservation() {
        givenReservation(2L);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.getMyReview(1L, RESERVATION_ID));

        assertEquals(ReviewErrorCode.RESERVATION_NOT_FOUND, error.getErrorCode());
        verify(reviews, never()).findByReservationId(any());
    }
}
