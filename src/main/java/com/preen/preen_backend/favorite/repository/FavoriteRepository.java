package com.preen.preen_backend.favorite.repository;

import com.preen.preen_backend.favorite.entity.Favorite;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 회원별 찜 저장소 */
public interface FavoriteRepository extends JpaRepository<Favorite, Long> {

    boolean existsByUserIdAndAccommodationId(Long userId, Long accommodationId);

    /** 회원이 찜한 숙소 ID를 최근에 찜한 순서로 조회한다. */
    @Query("SELECT f.accommodationId FROM Favorite f WHERE f.userId = :userId "
            + "ORDER BY f.createdAt DESC, f.id DESC")
    List<Long> findAccommodationIdsByUserId(@Param("userId") Long userId);

    /** 찜 해제. 찜하지 않은 숙소면 아무것도 지우지 않는다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Favorite f WHERE f.userId = :userId AND f.accommodationId = :accommodationId")
    int deleteByUserIdAndAccommodationId(@Param("userId") Long userId,
            @Param("accommodationId") Long accommodationId);
}
