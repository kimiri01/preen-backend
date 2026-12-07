package com.preen.preen_backend.accommodation.service;

import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.ListingStatusResponse;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 관리자의 숙소 검수·정지. 소유자 검사 없이 상태만 바꾼다. (권한은 SecurityConfig에서 ADMIN만) */
@Service
@RequiredArgsConstructor
@Transactional
public class AdminAccommodationService {

    private final AccommodationRepository accommodationRepository;

    /** 승인 (PENDING → LISTED) */
    public ListingStatusResponse approve(Long accommodationId) {
        Accommodation accommodation = loadForUpdate(accommodationId);
        accommodation.approve();
        return ListingStatusResponse.of(accommodation);
    }

    /** 반려 (PENDING → REJECTED) */
    public ListingStatusResponse reject(Long accommodationId) {
        Accommodation accommodation = loadForUpdate(accommodationId);
        accommodation.reject();
        return ListingStatusResponse.of(accommodation);
    }

    /** 정지 (LISTED·HIDDEN → SUSPENDED) */
    public ListingStatusResponse suspend(Long accommodationId) {
        Accommodation accommodation = loadForUpdate(accommodationId);
        accommodation.suspend();
        return ListingStatusResponse.of(accommodation);
    }

    /** 정지 해제 (SUSPENDED → HIDDEN). 바로 공개하지 않고 호스트가 확인 후 다시 공개한다. */
    public ListingStatusResponse unsuspend(Long accommodationId) {
        Accommodation accommodation = loadForUpdate(accommodationId);
        accommodation.unsuspend();
        return ListingStatusResponse.of(accommodation);
    }

    private Accommodation loadForUpdate(Long accommodationId) {
        return accommodationRepository.findByIdForUpdate(accommodationId)
                .orElseThrow(() -> new BusinessException(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND));
    }
}
