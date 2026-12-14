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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 결제 1건에 대해 토스와 주고받은 결과(승인·취소)를 시간순으로 남기는 기록. 추가만 하고 고치지 않는다. */
@Entity
@Table(name = "payment_logs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentLog extends BaseCreatedEntity {
    public enum EventType {
        CONFIRM_DONE,      // 승인 완료
        CONFIRM_REJECTED,  // 토스가 승인을 거절
        CONFIRM_UNKNOWN,   // 응답이 없어 승인 결과를 모름
        CANCEL_DONE,       // 결제 취소(환불) 완료
        CANCEL_FAILED      // 결제 취소 실패
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payment_id", nullable = false)
    private Long paymentId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "event_type", nullable = false, length = 50)
    private EventType eventType;

    // 토스 웹훅 중복 방지용. 우리가 호출한 승인·취소의 결과는 비워 둔다.
    @Column(name = "provider_event_id", length = 100)
    private String providerEventId;

    @Column(name = "response_code", length = 50)
    private String responseCode;

    public static PaymentLog of(Long paymentId, EventType eventType, String responseCode) {
        PaymentLog log = new PaymentLog();
        log.paymentId = paymentId;
        log.eventType = eventType;
        log.responseCode = responseCode;
        return log;
    }
}
