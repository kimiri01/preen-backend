package com.preen.preen_backend.payment.repository;

import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.entity.Payment.Status;
import jakarta.persistence.LockModeType;

import java.util.List;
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

    boolean existsByReservationIdAndStatus(long reservationId,Status status);

    //예약 행을 잠근 뒤 부른다. 잠금 이후에 커밋된 결제 상태 읽기 위해 결제 행도 잠근다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.reservationId = :reservationId and p.status = :status")
    List<Payment> findByReservationIdAndStatusForUpdate(@Param("reservationId") Long reservationId,
                                                        @Param("status") Status status);

    @Query("select p.id from Payment p where p.status = :status order by p.id")
    List<Long> findIdsByStatus(@Param("status") Status status);



}
