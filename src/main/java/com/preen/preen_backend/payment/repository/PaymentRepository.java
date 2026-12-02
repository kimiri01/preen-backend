
package com.preen.preen_backend.payment.repository;

import com.preen.preen_backend.payment.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findFirstByReservationIdAndStatusOrderByIdDesc(
            Long reservationId,
            Payment.PaymentStatus status
    );

    boolean existsByOrderId(String orderId);
}
