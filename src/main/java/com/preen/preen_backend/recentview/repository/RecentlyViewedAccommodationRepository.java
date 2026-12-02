package com.preen.preen_backend.recentview.repository;

import com.preen.preen_backend.recentview.entity.RecentlyViewedAccommodation;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 회원별 최근 본 숙소 저장소 */
public interface RecentlyViewedAccommodationRepository extends JpaRepository<RecentlyViewedAccommodation, Long> {

    /** 회원의 최근 본 숙소 ID를 최근에 본 순서로 조회한다. */
    @Query("SELECT r.accommodationId FROM RecentlyViewedAccommodation r WHERE r.userId = :userId "
            + "ORDER BY r.viewedAt DESC, r.id DESC")
    List<Long> findAccommodationIdsByUserId(@Param("userId") Long userId, Pageable pageable);

    /**
     * 처음 본 숙소면 새로 저장하고, 이미 본 숙소면 본 시각만 바꾼다.
     * 같은 숙소를 동시에 두 번 기록해도 유니크 키 덕분에 한 줄만 남는다.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "INSERT INTO recently_viewed_accommodations (user_id, accommodation_id, viewed_at) "
            + "VALUES (:userId, :accommodationId, :viewedAt) "
            + "ON DUPLICATE KEY UPDATE viewed_at = VALUES(viewed_at)", nativeQuery = true)
    void upsert(@Param("userId") Long userId, @Param("accommodationId") Long accommodationId,
            @Param("viewedAt") LocalDateTime viewedAt);

    /** 최근에 본 keep개만 남기고 그보다 오래된 기록을 지운다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "DELETE FROM recently_viewed_accommodations WHERE user_id = :userId AND id NOT IN ("
            + "SELECT id FROM (SELECT id FROM recently_viewed_accommodations WHERE user_id = :userId "
            + "ORDER BY viewed_at DESC, id DESC LIMIT :keep) AS recent)", nativeQuery = true)
    int deleteOlderThanRecent(@Param("userId") Long userId, @Param("keep") int keep);
}
