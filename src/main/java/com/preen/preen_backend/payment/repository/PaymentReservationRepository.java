package com.preen.preen_backend.payment.repository;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.payment.exception.PaymentErrorCode;
import java.math.BigDecimal;
import java.util.List;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PaymentReservationRepository {
    /** 날짜·시각은 서버 시간대와 상관없이 한국 시간으로 계산한다. */
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final JdbcClient jdbcClient;

    public Optional<PaymentReservation> findOwnedReservationForUpdate(long reservationId, long userId) {
        return jdbcClient.sql("""
                SELECT reservation_no, total_price, status, hold_expires_at, DATEDIFF(check_out, check_in) AS nights
                FROM reservations
                WHERE id = :reservationId AND user_id = :userId
                FOR UPDATE
                """)
                .param("reservationId", reservationId)
                .param("userId", userId)
                .query((row, rowNum) -> new PaymentReservation(
                        row.getString("reservation_no"),
                        row.getBigDecimal("total_price"),
                        row.getString("status"),
                        row.getObject("hold_expires_at", LocalDateTime.class),
                        row.getInt("nights")))
                .optional();
    }

    public List<Long> findHeldInventoryIds(long reservationId) {
        return jdbcClient.sql("""
                SELECT room_inventory_id FROM inventory_holds
                WHERE reservation_id = :reservationId AND status = 'HELD'
                ORDER BY room_inventory_id
                FOR UPDATE
                """)
                .param("reservationId", reservationId)
                .query(Long.class)
                .list();
    }

    public void confirmReservation(long reservationId, long userId, List<Long> inventoryIds) {
        for (long inventoryId : inventoryIds) {
            int updated = jdbcClient.sql("""
                    UPDATE room_inventories
                    SET held_count = held_count - 1, booked_count = booked_count + 1
                    WHERE id = :inventoryId AND held_count > 0
                    """).param("inventoryId", inventoryId).update();
            if (updated != 1) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_HOLD_UNAVAILABLE);
            }
        }
        int confirmedHolds = jdbcClient.sql("""
                UPDATE inventory_holds SET status = 'CONFIRMED'
                WHERE reservation_id = :reservationId AND status = 'HELD'
                """).param("reservationId", reservationId).update();
        int confirmedReservations = jdbcClient.sql("""
                UPDATE reservations SET status = 'CONFIRMED'
                WHERE id = :reservationId AND status = 'PENDING'
                """).param("reservationId", reservationId).update();
        if (confirmedHolds != inventoryIds.size() || confirmedReservations != 1) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_HOLD_UNAVAILABLE);
        }
        jdbcClient.sql("""
                INSERT INTO reservation_status_history
                    (reservation_id, changed_by, previous_status, new_status, reason, created_at)
                VALUES (:reservationId, :userId, 'PENDING', 'CONFIRMED', '결제 승인', :now)
                """).param("reservationId", reservationId)
                .param("userId", userId)
                .param("now", LocalDateTime.now(KST))
                .update();
    }

    public Optional<Long> findUserId(long reservationId){
        return jdbcClient.sql("SELECT user_id FROM reservations WHERE id= :reservationId")
                .param("reservationId", reservationId)
                .query(Long.class)
                .optional();
    }

    public record PaymentReservation(
            String reservationNo,
            BigDecimal totalPrice,
            String status,
            LocalDateTime holdExpiresAt,
            int nights
    ) {}
}
