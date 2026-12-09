
package com.preen.preen_backend.auth.repository;

import com.preen.preen_backend.auth.entity.User;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

// 회원 기본 정보를 저장하고 조회합니다.
public interface UserRepository extends JpaRepository<User, Long> {

    // 로그인과 회원 탈퇴가 동시에 진행될 때 최신 활성 회원 상태를 확인합니다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select u from User u
            where u.id = :userId
              and u.status = 'ACTIVE'
              and u.deletedAt is null
            """)
    Optional<User> findActiveForUpdate(
            @Param("userId") Long userId);

    // 세션 정리가 필요한 최근 탈퇴 회원의 ID를 조회합니다.
    @Query("""
            select u.id from User u
            where u.status = 'WITHDRAWN'
              and u.deletedAt >= :since
              and u.id > :afterId
            order by u.id asc
            """)
    List<Long> findWithdrawnUserIds(
            @Param("since") Instant since,
            @Param("afterId") Long afterId,
            Pageable pageable);
}
