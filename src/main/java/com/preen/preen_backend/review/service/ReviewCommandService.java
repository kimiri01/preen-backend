package com.preen.preen_backend.review.service;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.review.dto.ReviewCreateRequest;
import com.preen.preen_backend.review.dto.ReviewResponse;
import com.preen.preen_backend.review.entity.Review;
import com.preen.preen_backend.review.exception.ReviewErrorCode;
import com.preen.preen_backend.review.repository.ReviewRepository;
import com.preen.preen_backend.review.repository.ReviewReservationRepository;
import com.preen.preen_backend.review.repository.ReviewReservationRepository.ReviewTarget;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/** 로그인 회원의 음악 리뷰 작성 */
@Service
@RequiredArgsConstructor
public class ReviewCommandService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final ReviewRepository reviews;
    private final ReviewReservationRepository reviewReservations;
    private final Clock clock;

    /**
     * 이용을 마친 내 예약에 리뷰를 남긴다. 예약 1건당 리뷰 1개.
     * 같은 예약으로 동시에 두 번 요청하면 DB 유니크 키(uk_reviews_reservation)가 한 건만 남기고, 나머지는 "이미 작성함" 오류로 바꾼다.
     * 그래서 이 메서드에는 @Transactional을 붙이지 않는다 (저장 실패가 바깥 트랜잭션을 망치지 않게).
     */
    public ReviewResponse createReview(long userId, String reservationNo, ReviewCreateRequest request) {
        // 남의 예약도 "없음"으로 응답해서 예약번호가 있는지 알려 주지 않는다
        ReviewTarget target = reviewReservations.findByReservationNo(reservationNo)
                .filter(reservation -> reservation.isOwnedBy(userId))
                .orElseThrow(() -> new BusinessException(ReviewErrorCode.RESERVATION_NOT_FOUND));

        LocalDate today = LocalDate.now(clock.withZone(KST));
        if (!target.isStayCompleted(today)) {
            throw new BusinessException(ReviewErrorCode.REVIEW_NOT_ALLOWED);
        }
        boolean alreadyReviewed = reviews.existsByReservationId(target.reservationId());
        if (alreadyReviewed) {
            throw new BusinessException(ReviewErrorCode.REVIEW_ALREADY_EXISTS);
        }

        Review review = Review.create(target.reservationId(), target.accommodationId(), userId,
                request.rating(), request.spotifyTrackId().trim());
        try {
            reviews.saveAndFlush(review);
        } catch (DataIntegrityViolationException savedAtTheSameTime) {
            throw new BusinessException(ReviewErrorCode.REVIEW_ALREADY_EXISTS);
        }
        return ReviewResponse.of(review, reservationNo);
    }
}
