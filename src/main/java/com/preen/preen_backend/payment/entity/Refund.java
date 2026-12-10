package com.preen.preen_backend.payment.entity;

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

/** 결제 1건에 대한 환불 기록. 환불액과 위약금을 함께 남긴다. */
@Entity
@Table(name = "refunds")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Refund {
    public enum Status { REQUESTED, COMPLETED, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payment_id", nullable = false)
    private Long paymentId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "penalty_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal penaltyAmount;

    @Column(length = 255)
    private String reason;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "refunded_at")
    private LocalDateTime refundedAt;

    // 토스 취소가 끝난(또는 환불액 0원인) 환불을 기록합니다.
    public static Refund completed(Long paymentId, BigDecimal amount, BigDecimal penaltyAmount,
                                   String reason, LocalDateTime refundedAt) {
        Refund refund = new Refund();
        refund.paymentId = paymentId;
        refund.amount = amount;
        refund.penaltyAmount = penaltyAmount;
        refund.reason = reason;
        refund.status = Status.COMPLETED;
        refund.refundedAt = refundedAt;
        return refund;
    }
}
