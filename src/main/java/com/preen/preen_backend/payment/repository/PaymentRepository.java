package com.preen.preen_backend.payment.repository;

import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.entity.Payment.Status;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    @Query("select p.reservationId from Payment p where p.orderId = :orderId")
    Optional<Long> findReservationIdByOrderId(@Param("orderId") String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.orderId = :orderId")
    Optional<Payment> findByOrderIdForUpdate(@Param("orderId") String orderId);

    Optional<Payment> findFirstByReservationIdAndPaidAtIsNotNullOrderByPaidAtDesc(long reservationId);

    Optional<Payment> findFirstByReservationIdAndStatusOrderByIdDesc(long reservationId, Status status);
}
