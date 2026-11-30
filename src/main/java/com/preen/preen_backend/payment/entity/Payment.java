package com.preen.preen_backend.payment.entity;

import com.preen.preen_backend.common.entity.BaseCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment extends BaseCreatedEntity {
    public enum Status { READY, PAID, FAILED, REFUNDED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reservation_id", nullable = false)
    private Long reservationId;

    @Column(name = "order_id", nullable = false, length = 64)
    private String orderId;

    @Column(name = "pg_provider", nullable = false, length = 30)
    private String pgProvider;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "payment_key", length = 200)
    private String paymentKey;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    public void markPaid(String paymentKey, LocalDateTime paidAt) {
        this.paymentKey = paymentKey;
        this.paidAt = paidAt;
        this.status = Status.PAID;
    }

    public static Payment prepareTossPayment(long reservationId, String orderId, BigDecimal amount) {
        Payment payment = new Payment();
        payment.reservationId = reservationId;
        payment.orderId = orderId;
        payment.pgProvider = "TOSS_PAYMENTS";
        payment.amount = amount;
        payment.status = Status.READY;
        return payment;
    }
}
