package com.preen.preen_backend.review.service;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.review.dto.ReviewResponse;
import com.preen.preen_backend.review.exception.ReviewErrorCode;
import com.preen.preen_backend.review.repository.ReviewRepository;
import com.preen.preen_backend.review.repository.ReviewReservationRepository;
import com.preen.preen_backend.review.repository.ReviewReservationRepository.ReviewTarget;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 로그인 회원이 내 예약에 남긴 리뷰 조회 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MyReviewQueryService {

    private final ReviewRepository reviews;
    private final ReviewReservationRepository reviewReservations;

    /**
     * 내 예약에 남긴 리뷰를 돌려준다. 아직 리뷰를 남기지 않았으면 null.
     * 숨김(HIDDEN) 처리된 리뷰도 작성자 본인에게는 보여 준다 (다시 작성할 수 없으므로).
     */
    public ReviewResponse getMyReview(long userId, long reservationId) {
        // 남의 예약도 "없음"으로 응답해서 예약이 있는지 알려 주지 않는다
        ReviewTarget target = reviewReservations.findByReservationId(reservationId)
                .filter(reservation -> reservation.isOwnedBy(userId))
                .orElseThrow(() -> new BusinessException(ReviewErrorCode.RESERVATION_NOT_FOUND));

        return reviews.findByReservationId(target.reservationId())
                .map(review -> ReviewResponse.of(review, target.reservationNo()))
                .orElse(null);
    }
}
