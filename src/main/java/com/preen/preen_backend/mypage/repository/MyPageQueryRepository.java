package com.preen.preen_backend.mypage.repository;

import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 마이페이지 요약 숫자를 조회하는 저장소
 * 예약·찜 엔티티(팀원 코드)를 건드리지 않도록 조회 전용 SQL만 사용한다.
 */
@Repository
@RequiredArgsConstructor
public class MyPageQueryRepository {

    private static final String CONFIRMED = "CONFIRMED";

    private final JdbcTemplate jdbcTemplate;

    /** 예약 확정 상태이면서 체크인이 오늘 이후인 예약 수 */
    public long countUpcomingReservations(long userId, LocalDate today) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM reservations WHERE user_id = ? AND status = ? AND check_in >= ?",
                Long.class, userId, CONFIRMED, today);
        return count == null ? 0 : count;
    }

    /** 체크인이 가장 가까운 다가오는 예약 ID. 없으면 null */
    public Long findNextReservationId(long userId, LocalDate today) {
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT id FROM reservations WHERE user_id = ? AND status = ? AND check_in >= ? "
                        + "ORDER BY check_in ASC, id ASC LIMIT 1",
                Long.class, userId, CONFIRMED, today);
        return ids.isEmpty() ? null : ids.get(0);
    }

    /** 찜한 숙소 수 */
    public long countFavorites(long userId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM favorites WHERE user_id = ?", Long.class, userId);
        return count == null ? 0 : count;
    }
}
