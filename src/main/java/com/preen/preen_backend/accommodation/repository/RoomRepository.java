package com.preen.preen_backend.accommodation.repository;

import com.preen.preen_backend.accommodation.domain.Room;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface RoomRepository extends JpaRepository<Room, Long> {

    List<Room> findByAccommodationIdOrderByIdAsc(Long accommodationId);

    List<Room> findByAccommodationIdIn(Collection<Long> accommodationIds);

    List<Room> findByStatus(Room.RoomStatus status);

    boolean existsByAccommodationIdAndStatus(Long accommodationId, Room.RoomStatus status);

    /** 숙소에서 해당 판매 상태인 객실 수 */
    long countByAccommodationIdAndStatus(Long accommodationId, Room.RoomStatus status);

    /** 숙소의 모든 객실 ID */
    @Query("select r.id from Room r where r.accommodationId = :accommodationId")
    List<Long> findIdsByAccommodationId(@Param("accommodationId") Long accommodationId);

    /** 사업자의 모든 객실 ID */
    @Query("""
            select r.id
            from Room r
            join Accommodation a on a.id = r.accommodationId
            where a.hostBusinessId = :businessId
            """)
    List<Long> findIdsByHostBusinessId(@Param("businessId") Long businessId);
}
