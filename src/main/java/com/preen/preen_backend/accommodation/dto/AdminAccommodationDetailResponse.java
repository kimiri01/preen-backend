package com.preen.preen_backend.accommodation.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

import com.preen.preen_backend.accommodation.entity.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.AmenityResponse;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.HostAccommodationDetail;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.RoomResponse;
import com.preen.preen_backend.accommodation.dto.RefundDtos.RefundPolicyResponse;

/** 관리자 검수용 숙소 상세: 호스트 숙소 상세(HostAccommodationDetail)와 같은 필드 + 사업자 정보 */
public record AdminAccommodationDetailResponse(
		Long id,
		String name,
		String description,
		String address,
		Long regionId,
		String regionName,
		Long categoryId,
		String categoryName,
		BigDecimal latitude,
		BigDecimal longitude,
		LocalTime checkInTime,
		LocalTime checkOutTime,
		ListingStatus listingStatus,
		String statusReason,
		List<String> imageUrls,
		List<AmenityResponse> amenities,
		List<RoomResponse> rooms,
		RefundPolicyResponse refundPolicy,
		Business business) {

	/** 숙소를 운영하는 사업자 */
	public record Business(String businessName, String businessRegistrationNo) {
	}

	public static AdminAccommodationDetailResponse of(HostAccommodationDetail detail, Business business) {
		return new AdminAccommodationDetailResponse(
				detail.id(),
				detail.name(),
				detail.description(),
				detail.address(),
				detail.regionId(),
				detail.regionName(),
				detail.categoryId(),
				detail.categoryName(),
				detail.latitude(),
				detail.longitude(),
				detail.checkInTime(),
				detail.checkOutTime(),
				detail.listingStatus(),
				detail.statusReason(),
				detail.imageUrls(),
				detail.amenities(),
				detail.rooms(),
				detail.refundPolicy(),
				business);
	}
}
