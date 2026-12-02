
package com.preen.preen_backend.payment.entity;

import com.preen.preen_backend.common.entity.BaseCreatedEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 예약에 대한 결제 정보와 결제 진행 상태를 관리한다.
 */
@Entity
@Table(name = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment extends BaseCreatedEntity {

    public enum PaymentStatus {
        READY,
        PAID,
        FAILED,
        REFUNDED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reservation_id", nullable = false)
    private Long reservationId;

    @Column(name = "order_id", nullable = false, unique = true, length = 64)
    private String orderId;

    @Column(name = "pg_provider", nullable = false, length = 30)
    private String pgProvider;

    @Column(name = "payment_key", unique = true, length = 200)
    private String paymentKey;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(length = 30)
    private String method;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    /**
     * 예약 정보를 기반으로 결제 준비 상태의 결제 정보를 생성한다.
     */
    public static Payment prepare(
            Long reservationId,
            String orderId,
            String pgProvider,
            BigDecimal amount
    ) {
        Payment payment = new Payment();
        payment.reservationId = reservationId;
        payment.orderId = orderId;
        payment.pgProvider = pgProvider;
        payment.amount = amount;
        payment.status = PaymentStatus.READY;
        return payment;
    }
}
