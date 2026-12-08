package com.preen.preen_backend.review.repository;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 리뷰 작성자의 이름과 탈퇴 여부를 회원 ID로 한 번에 읽는다.
 * 회원 기능의 Entity에 의존하지 않도록 필요한 값만 SQL로 읽는다.
 */
@Repository
@RequiredArgsConstructor
public class ReviewerRepository {

    private final JdbcClient jdbcClient;

    /** 회원 ID별 작성자 정보. 없는 회원은 결과에 들어가지 않는다. */
    public Map<Long, Reviewer> findByUserIds(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return jdbcClient.sql("""
                SELECT u.id, p.name, u.deleted_at
                FROM users u
                LEFT JOIN user_personal_info p ON p.user_id = u.id
                WHERE u.id IN (:userIds)
                """)
                .param("userIds", userIds)
                .query((row, rowNum) -> new Reviewer(
                        row.getLong("id"),
                        row.getString("name"),
                        row.getObject("deleted_at") != null))
                .list()
                .stream()
                .collect(Collectors.toMap(Reviewer::userId, reviewer -> reviewer));
    }

    /** 리뷰 작성자 정보 */
    public record Reviewer(long userId, String name, boolean withdrawn) {
    }
}
