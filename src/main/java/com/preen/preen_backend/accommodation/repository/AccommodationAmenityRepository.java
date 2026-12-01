package com.preen.preen_backend.accommodation.repository;

import com.preen.preen_backend.accommodation.domain.AccommodationAmenity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;


/** [kny] 숙소-편의시설 연결(accommodation_amenities) 저장소. 숙소 등록 시 편의시설을 연결합니다. */
public interface AccommodationAmenityRepository
		extends JpaRepository<AccommodationAmenity, AccommodationAmenity.Key> {

    @Query("select l from AccommodationAmenity l where l.id.accommodationId = :accommodationId")
    List<AccommodationAmenity> findByAccommodationId(@Param("accommodationId") Long accommodationId);

    @Modifying
    @Query("delete from AccommodationAmenity l where l.id.accommodationId = :accommodationId")
    void deleteAllByAccommodationId(@Param("accommodationId") Long accommodationId);
}
