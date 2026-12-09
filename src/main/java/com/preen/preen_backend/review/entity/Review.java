package com.preen.preen_backend.review.entity;

import com.preen.preen_backend.common.entity.BaseCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 예약 1건에 남기는 음악 리뷰 (별점 + Spotify 트랙). 이미 RDS에 있는 reviews 테이블(V5, V7)을 그대로 쓴다.
 * 예약·숙소·회원 Entity 대신 ID만 갖는다 (기능끼리 Entity를 직접 참조하지 않는 팀 규칙).
 */
@Entity
@Table(name = "reviews")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Review extends BaseCreatedEntity {

    /** VISIBLE: 숙소 리뷰 목록에 보임, HIDDEN: 관리자가 숨김 */
    public enum ReviewStatus {
        VISIBLE,
        HIDDEN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reservation_id", nullable = false)
    private Long reservationId;

    @Column(name = "accommodation_id", nullable = false)
    private Long accommodationId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "spotify_track_id", nullable = false, length = 64)
    private String spotifyTrackId;

    // DB 컬럼이 TINYINT라서 columnDefinition을 맞춘다 (ddl-auto=validate)
    @Column(nullable = false, columnDefinition = "tinyint")
    private int rating;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ReviewStatus status;

    /** 새 리뷰를 바로 보이는 상태로 만든다. */
    public static Review create(Long reservationId, Long accommodationId, Long userId,
            int rating, String spotifyTrackId) {
        Review review = new Review();
        review.reservationId = reservationId;
        review.accommodationId = accommodationId;
        review.userId = userId;
        review.rating = rating;
        review.spotifyTrackId = spotifyTrackId;
        review.status = ReviewStatus.VISIBLE;
        return review;
    }

    /** 관리자가 리뷰를 숨긴다. 이미 숨긴 리뷰면 그대로 둔다. */
    public void hide() {
        this.status = ReviewStatus.HIDDEN;
    }
}
