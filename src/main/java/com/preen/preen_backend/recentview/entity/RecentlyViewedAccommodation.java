package com.preen.preen_backend.recentview.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 로그인 회원이 최근에 본 숙소 1건. (user_id, accommodation_id) 유니크.
 * 저장·갱신은 RecentlyViewedAccommodationRepository의 upsert SQL로만 한다.
 * 숙소 Entity 대신 ID만 갖는다 (기능끼리 Entity를 직접 참조하지 않는 팀 규칙).
 */
@Entity
@Table(name = "recently_viewed_accommodations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecentlyViewedAccommodation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "accommodation_id", nullable = false)
    private Long accommodationId;

    /** 마지막으로 본 시각 (Asia/Seoul) */
    @Column(name = "viewed_at", nullable = false)
    private LocalDateTime viewedAt;
}
