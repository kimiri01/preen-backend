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

    //APPROVING : 토스에 승인을 요청하기 직전에 저장한다. 결과를 확인할 때까지 이 상태로 남는다.
    public enum Status { READY, APPROVING, PAID, FAILED, REFUNDED }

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

    //토스 승인 요청 전 결제 키와 함께 저장한다. 서버가 죽어도 대사 스케줄러가 이 키로 결과를 조회한다.
    public void startApproval(String paymentKey){
        this.paymentKey = paymentKey;
        this.status = Status.APPROVING;
    }

    // 토스 조회에서 해당 결제가 종료된 것으로 확인된 경우에만 호출합니다.
    public void markFailed() {
        this.status = Status.FAILED;
    }

    public void markPaid(String paymentKey, LocalDateTime paidAt) {
        this.paymentKey = paymentKey;
        this.paidAt = paidAt;
        this.status = Status.PAID;
    }

    // 토스 결제 취소가 끝난 뒤 호출합니다. 부분 환불도 REFUNDED로 두고, 금액은 refunds에 남깁니다.
    public void markRefunded() {
        this.status = Status.REFUNDED;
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
