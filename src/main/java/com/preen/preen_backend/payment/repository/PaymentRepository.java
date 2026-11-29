package com.preen.preen_backend.payment.repository;

import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.entity.Payment.Status;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findFirstByReservationIdAndStatusOrderByIdDesc(long reservationId, Status status);
}
