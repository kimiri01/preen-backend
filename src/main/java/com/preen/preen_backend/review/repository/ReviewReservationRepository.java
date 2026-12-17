package com.preen.preen_backend.review.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 리뷰에 필요한 예약 정보를 읽는다. 리뷰를 쓸 예약을 예약 ID로 찾고(숙소 ID는 객실(rooms)에서 가져온다),
 * 리뷰 목록에 보여 줄 체크아웃 날짜를 읽는다.
 * 예약·숙소 기능의 Entity에 의존하지 않도록 필요한 값만 SQL로 읽는다 (payment의 PaymentReservationRepository와 같은 방식).
 */
@Repository
@RequiredArgsConstructor
public class ReviewReservationRepository {

    private final JdbcClient jdbcClient;

    /** 예약 ID로 리뷰 대상 예약을 찾는다. */
    public Optional<ReviewTarget> findByReservationId(long reservationId) {
        return jdbcClient.sql("""
                SELECT r.id, r.reservation_no, r.user_id, r.status, r.check_out, rm.accommodation_id
                FROM reservations r
                JOIN rooms rm ON rm.id = r.room_id
                WHERE r.id = :reservationId
                """)
                .param("reservationId", reservationId)
                .query((row, rowNum) -> new ReviewTarget(
                        row.getLong("id"),
                        row.getString("reservation_no"),
                        row.getLong("user_id"),
                        row.getString("status"),
                        row.getObject("check_out", LocalDate.class),
                        row.getLong("accommodation_id")))
                .optional();
    }

    /** 예약 ID별 체크아웃 날짜. 숙소 리뷰 목록에 "이용 완료" 날짜로 보여 준다. */
    public Map<Long, LocalDate> findCheckOutsByIds(Collection<Long> reservationIds) {
        if (reservationIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, LocalDate> checkOuts = new HashMap<>();
        jdbcClient.sql("SELECT id, check_out FROM reservations WHERE id IN (:ids)")
                .param("ids", reservationIds)
                .query(row -> {
                    checkOuts.put(row.getLong("id"), row.getObject("check_out", LocalDate.class));
                });
        return checkOuts;
    }

    /** 리뷰를 쓸 예약의 정보 */
    public record ReviewTarget(
            long reservationId,
            String reservationNo,
            long userId,
            String status,
            LocalDate checkOut,
            long accommodationId
    ) {
        /** 이용 완료 예약의 상태값. reservations.status에 저장된 Reservation.Status.COMPLETED와 같다. */
        private static final String COMPLETED_STATUS = "COMPLETED";

        public boolean isOwnedBy(long requestUserId) {
            return userId == requestUserId;
        }

        /**
         * 숙소 이용을 마쳤는지. 체크아웃 시각이 지나면 ReservationCompletionScheduler가
         * 예약을 이용 완료(COMPLETED)로 바꾸므로, COMPLETED인 예약만 이용을 마친 것으로 본다.
         */
        public boolean isStayCompleted() {
            return COMPLETED_STATUS.equals(status);
        }
    }
}
