package com.preen.preen_backend.favorite.entity;

import com.preen.preen_backend.common.entity.BaseCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원이 찜한 숙소 1건. 이미 RDS에 있는 favorites 테이블(V5)을 그대로 쓴다. (user_id, accommodation_id) 유니크.
 * 숙소·회원 Entity 대신 ID만 갖는다 (기능끼리 Entity를 직접 참조하지 않는 팀 규칙).
 */
@Entity
@Table(name = "favorites")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Favorite extends BaseCreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "accommodation_id", nullable = false)
    private Long accommodationId;

    public static Favorite of(Long userId, Long accommodationId) {
        Favorite favorite = new Favorite();
        favorite.userId = userId;
        favorite.accommodationId = accommodationId;
        return favorite;
    }
}
