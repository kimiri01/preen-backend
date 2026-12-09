package com.preen.preen_backend.accommodation.repository;

import com.preen.preen_backend.accommodation.entity.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.entity.AccommodationStatusHistory;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** 숙소 판매 상태 변경 이력 */
public interface AccommodationStatusHistoryRepository extends JpaRepository<AccommodationStatusHistory, Long> {

    /** 숙소가 그 상태가 된 가장 최근 이력. 지금 반려·정지된 이유를 찾을 때 쓴다. */
    Optional<AccommodationStatusHistory> findFirstByAccommodationIdAndNewStatusOrderByIdDesc(
            Long accommodationId, ListingStatus newStatus);

    /** 숙소의 상태 변경 이력 전체, 최근 것부터 */
    List<AccommodationStatusHistory> findByAccommodationIdOrderByIdDesc(Long accommodationId);
}
