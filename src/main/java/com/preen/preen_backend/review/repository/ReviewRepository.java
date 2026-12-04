package com.preen.preen_backend.review.repository;

import com.preen.preen_backend.review.entity.Review;
import com.preen.preen_backend.review.entity.Review.ReviewStatus;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 리뷰 저장소 */
public interface ReviewRepository extends JpaRepository<Review, Long> {

    boolean existsByReservationId(Long reservationId);

    /** 예약에 남긴 리뷰 (예약당 최대 1개, uk_reviews_reservation) */
    Optional<Review> findByReservationId(Long reservationId);

    /** 숙소의 리뷰 한 페이지 (정렬은 Pageable로 받는다) */
    Page<Review> findByAccommodationIdAndStatus(Long accommodationId, ReviewStatus status, Pageable pageable);

    /** 숙소의 특정 별점 리뷰 한 페이지 (별점 필터) */
    Page<Review> findByAccommodationIdAndStatusAndRating(Long accommodationId, ReviewStatus status, int rating,
            Pageable pageable);

    /** 숙소의 평균 별점과 리뷰 수 (idx_reviews_accommodation_rating 인덱스 사용) */
    @Query("SELECT new com.preen.preen_backend.review.repository.RatingSummary(AVG(r.rating), COUNT(r)) "
            + "FROM Review r WHERE r.accommodationId = :accommodationId AND r.status = :status")
    RatingSummary summarizeRating(@Param("accommodationId") Long accommodationId,
            @Param("status") ReviewStatus status);
}
