package com.preen.preen_backend.accommodation.dto;

import java.time.LocalDateTime;

import com.preen.preen_backend.accommodation.domain.Accommodation;
import com.preen.preen_backend.accommodation.domain.Accommodation.ListingStatus;

/** 관리자 숙소 검수 목록의 한 줄 */
public record AdminAccommodationSummaryResponse(
		Long id,
		String name,
		String businessName,
		String regionName,
		String categoryName,
		ListingStatus listingStatus,
		long roomCount,
		boolean hasRefundPolicy,
		LocalDateTime createdAt) {

	public static AdminAccommodationSummaryResponse of(Accommodation accommodation, String businessName,
			String regionName, String categoryName, long roomCount, boolean hasRefundPolicy) {
		return new AdminAccommodationSummaryResponse(
				accommodation.getId(),
				accommodation.getName(),
				businessName,
				regionName,
				categoryName,
				accommodation.getListingStatus(),
				roomCount,
				hasRefundPolicy,
				accommodation.getCreatedAt());
	}
}
