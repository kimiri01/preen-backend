package com.preen.preen_backend.accommodation.dto;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import com.preen.preen_backend.accommodation.entity.*;


/** 관리자 숙소 검수 목록의 한 줄 */
public record AdminAccommodationSummaryResponse(
		Long id,
		String name,
		String businessName,
		String regionName,
		String categoryName,
		Accommodation.ListingStatus listingStatus,
		long roomCount,
		boolean hasRefundPolicy,
		OffsetDateTime createdAt) {

	/** 응답의 시각은 한국 시간(+09:00)을 붙여 보낸다. */
	private static final ZoneOffset KST = ZoneOffset.ofHours(9);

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
				accommodation.getCreatedAt() == null ? null : accommodation.getCreatedAt().atOffset(KST));
	}
}
