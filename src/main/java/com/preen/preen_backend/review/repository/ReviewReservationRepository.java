package com.preen.preen_backend.review.repository;

import java.time.LocalDate;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 리뷰를 쓸 예약을 예약번호로 찾는다. 숙소 ID는 객실(rooms)에서 가져온다.
 * 예약·숙소 기능의 Entity에 의존하지 않도록 필요한 값만 SQL로 읽는다 (payment의 PaymentReservationRepository와 같은 방식).
 */
@Repository
@RequiredArgsConstructor
public class ReviewReservationRepository {

    private final JdbcClient jdbcClient;

    /** 예약번호로 리뷰 대상 예약을 찾는다. */
    public Optional<ReviewTarget> findByReservationNo(String reservationNo) {
        return jdbcClient.sql("""
                SELECT r.id, r.user_id, r.status, r.check_out, rm.accommodation_id
                FROM reservations r
                JOIN rooms rm ON rm.id = r.room_id
                WHERE r.reservation_no = :reservationNo
                """)
                .param("reservationNo", reservationNo)
                .query((row, rowNum) -> new ReviewTarget(
                        row.getLong("id"),
                        row.getLong("user_id"),
                        row.getString("status"),
                        row.getObject("check_out", LocalDate.class),
                        row.getLong("accommodation_id")))
                .optional();
    }

    /** 리뷰를 쓸 예약의 정보 */
    public record ReviewTarget(
            long reservationId,
            long userId,
            String status,
            LocalDate checkOut,
            long accommodationId
    ) {
        public boolean isOwnedBy(long requestUserId) {
            return userId == requestUserId;
        }

        /**
         * 숙소 이용을 마쳤는지. 아직 예약을 COMPLETED로 바꾸는 작업이 없어서
         * 결제 완료(CONFIRMED)이고 체크아웃 날짜가 되었으면 이용을 마친 것으로 본다.
         */
        public boolean isStayCompleted(LocalDate today) {
            boolean isCompleted = "COMPLETED".equals(status);
            boolean isCheckedOut = "CONFIRMED".equals(status) && !checkOut.isAfter(today);
            return isCompleted || isCheckedOut;
        }
    }
}
