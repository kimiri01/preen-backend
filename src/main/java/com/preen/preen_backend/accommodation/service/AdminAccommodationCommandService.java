package com.preen.preen_backend.accommodation.service;

import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.accommodation.entity.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.entity.AccommodationStatusHistory;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.ListingStatusResponse;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationStatusHistoryRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자의 숙소 검수·정지. 소유자 검사 없이 상태만 바꾼다. (권한은 SecurityConfig에서 ADMIN만)
 * 상태를 바꿀 때마다 처리한 관리자와 사유를 상태 변경 이력에 남긴다.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class AdminAccommodationCommandService {

    private final AccommodationRepository accommodationRepository;
    private final AccommodationStatusHistoryRepository statusHistoryRepository;

    /** 승인 (PENDING → LISTED) */
    public ListingStatusResponse approve(Long adminUserId, Long accommodationId) {
        Accommodation accommodation = loadForUpdate(accommodationId);
        ListingStatus before = accommodation.getListingStatus();
        accommodation.approve();
        return recordHistory(accommodation, before, adminUserId, null);
    }

    /** 반려 (PENDING → REJECTED). 사유는 호스트 화면에 보여 준다. */
    public ListingStatusResponse reject(Long adminUserId, Long accommodationId, String reason) {
        Accommodation accommodation = loadForUpdate(accommodationId);
        ListingStatus before = accommodation.getListingStatus();
        accommodation.reject();
        return recordHistory(accommodation, before, adminUserId, reason.strip());
    }

    /** 정지 (LISTED·HIDDEN → SUSPENDED). 사유는 호스트 화면에 보여 준다. */
    public ListingStatusResponse suspend(Long adminUserId, Long accommodationId, String reason) {
        Accommodation accommodation = loadForUpdate(accommodationId);
        ListingStatus before = accommodation.getListingStatus();
        accommodation.suspend();
        return recordHistory(accommodation, before, adminUserId, reason.strip());
    }

    /** 정지 해제 (SUSPENDED → HIDDEN). 바로 공개하지 않고 호스트가 확인 후 다시 공개한다. */
    public ListingStatusResponse unsuspend(Long adminUserId, Long accommodationId) {
        Accommodation accommodation = loadForUpdate(accommodationId);
        ListingStatus before = accommodation.getListingStatus();
        accommodation.unsuspend();
        return recordHistory(accommodation, before, adminUserId, null);
    }

    private Accommodation loadForUpdate(Long accommodationId) {
        return accommodationRepository.findByIdForUpdate(accommodationId)
                .orElseThrow(() -> new BusinessException(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND));
    }

    private ListingStatusResponse recordHistory(Accommodation accommodation, ListingStatus before,
                                                Long adminUserId, String reason) {
        statusHistoryRepository.save(AccommodationStatusHistory.of(
                accommodation.getId(), adminUserId, before, accommodation.getListingStatus(), reason));
        return ListingStatusResponse.of(accommodation);
    }
}
