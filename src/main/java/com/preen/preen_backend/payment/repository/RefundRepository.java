package com.preen.preen_backend.payment.repository;

import com.preen.preen_backend.payment.entity.Refund;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    // 예약별 환불 내역. refunds에는 reservation_id가 없어서 payments와 조인하고, 최신 환불이 먼저 나온다.
    @Query("""
            select p.reservationId as reservationId, r.amount as amount, r.penaltyAmount as penaltyAmount,
                   r.status as status, r.refundedAt as refundedAt
            from Refund r join Payment p on p.id = r.paymentId
            where p.reservationId in :reservationIds
            order by r.id desc""")
    List<RefundRow> findRowsByReservationIds(@Param("reservationIds") Collection<Long> reservationIds);

    interface RefundRow {
        Long getReservationId();
        BigDecimal getAmount();
        BigDecimal getPenaltyAmount();
        Refund.Status getStatus();
        LocalDateTime getRefundedAt();
    }
}
