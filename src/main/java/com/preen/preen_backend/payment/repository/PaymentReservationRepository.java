package com.preen.preen_backend.payment.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PaymentReservationRepository {
    private final JdbcClient jdbcClient;

    public Optional<PaymentReservation> findOwnedReservationForUpdate(long reservationId, long userId) {
        return jdbcClient.sql("""
                SELECT reservation_no, total_price, status, hold_expires_at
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
                        row.getObject("hold_expires_at", LocalDateTime.class)))
                .optional();
    }

    public record PaymentReservation(
            String reservationNo,
            BigDecimal totalPrice,
            String status,
            LocalDateTime holdExpiresAt
    ) {}
}
