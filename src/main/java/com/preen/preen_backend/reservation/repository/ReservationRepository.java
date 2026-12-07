package com.preen.preen_backend.reservation.repository;

import com.preen.preen_backend.reservation.entity.Reservation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    /**
     * 상태를 바꾸기 전에 행을 잠그고 읽는다 (SELECT ... FOR UPDATE).
     * 결제 확정, 사용자 취소, 만료 스케줄러가 같은 예약을 동시에 바꾸지 못하게 한다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.id = :id")
    Optional<Reservation> findByIdForUpdate(@Param("id") Long id);

    Optional<Reservation> findByReservationNo(String reservationNo);

    Page<Reservation> findByUserId(Long userId, Pageable pageable);

    /** 상태로 먼저 거른 뒤 페이지를 나눈다. page·size·totalPages도 거른 결과 기준이다. */
    Page<Reservation> findByUserIdAndStatus(Long userId, Reservation.Status status, Pageable pageable);

    Page<Reservation> findByRoomIdIn(Collection<Long> roomIds, Pageable pageable);

    @Query("select r.id from Reservation r where r.status = :status and r.holdExpiresAt <= :now order by r.id")
    List<Long> findIdsByStatusAndHoldExpired(@Param("status") Reservation.Status status,
                                             @Param("now") LocalDateTime now);

    @Query("select r.id from Reservation r where r.status = :status and r.checkOut < :today order by r.id")
    List<Long> findIdsByStatusAndCheckOutBefore(@Param("status") Reservation.Status status,
                                                @Param("today") LocalDate today);

    /** 호스트 예약 검색. null인 조건은 적용하지 않는다. from·to는 체크인 날짜 기준(양 끝 포함). */
    @Query("""
        select r from Reservation r
        where r.roomId in :roomIds
          and (:status is null or r.status = :status)
          and (:from is null or r.checkIn >= :from)
          and (:to is null or r.checkIn <= :to)
        """)
    Page<Reservation> searchForHost(@Param("roomIds") Collection<Long> roomIds,
                                    @Param("status") Reservation.Status status,
                                    @Param("from") LocalDate from,
                                    @Param("to") LocalDate to,
                                    Pageable pageable);

    /**
     * 숙소 체크아웃 시각이 지난 예약 ID. 체크아웃 날짜가 오늘이면 숙소의 체크아웃 시각(check_out_time)까지 비교한다.
     * today·nowTime은 한국 시간이다. 숙소 Entity와는 ID로만 이어 붙인다 (객실 → 숙소).
     */
    @Query("""
            select r.id from Reservation r, Room rm, Accommodation a
            where rm.id = r.roomId and a.id = rm.accommodationId
              and r.status = :status
              and (r.checkOut < :today or (r.checkOut = :today and a.checkOutTime <= :nowTime))
            order by r.id""")
    List<Long> findIdsByStatusAndCheckOutTimePassed(@Param("status") Reservation.Status status,
                                                    @Param("today") LocalDate today,
                                                    @Param("nowTime") LocalTime nowTime);

    /** 호스트 예약 검색. null인 조건은 적용하지 않는다. from·to는 체크인 날짜 기준(양 끝 포함). */
    @Query("""
        select r from Reservation r
        where r.roomId in :roomIds
          and (:status is null or r.status = :status)
          and (:from is null or r.checkIn >= :from)
          and (:to is null or r.checkIn <= :to)
        """)
    Page<Reservation> searchForHost(@Param("roomIds") Collection<Long> roomIds,
                                    @Param("status") Reservation.Status status,
                                    @Param("from") LocalDate from,
                                    @Param("to") LocalDate to,
                                    Pageable pageable);
}
