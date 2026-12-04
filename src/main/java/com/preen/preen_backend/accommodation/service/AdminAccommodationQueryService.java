package com.preen.preen_backend.accommodation.service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.preen.preen_backend.accommodation.domain.Accommodation;
import com.preen.preen_backend.accommodation.domain.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.domain.AccommodationCategory;
import com.preen.preen_backend.accommodation.domain.RefundPolicy;
import com.preen.preen_backend.accommodation.domain.Region;
import com.preen.preen_backend.accommodation.domain.Room;
import com.preen.preen_backend.accommodation.dto.AdminAccommodationSummaryResponse;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.CategoryRepository;
import com.preen.preen_backend.accommodation.repository.HostAccountRepository;
import com.preen.preen_backend.accommodation.repository.HostAccountRepository.BusinessNameView;
import com.preen.preen_backend.accommodation.repository.RefundPolicyRepository;
import com.preen.preen_backend.accommodation.repository.RegionRepository;
import com.preen.preen_backend.accommodation.repository.RoomRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.UserRole;

import lombok.RequiredArgsConstructor;

/** 관리자 숙소 검수 목록 조회 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminAccommodationQueryService {

	private static final int MAX_PAGE_SIZE = 50;

	private final AccommodationRepository accommodationRepository;
	private final HostAccountRepository hostAccountRepository;
	private final RegionRepository regionRepository;
	private final CategoryRepository categoryRepository;
	private final RoomRepository roomRepository;
	private final RefundPolicyRepository refundPolicyRepository;

	/** 판매 상태별 숙소 목록을 오래된 등록 순으로 반환한다. ADMIN만 호출할 수 있다. */
	public PageResponse<AdminAccommodationSummaryResponse> getAccommodations(AuthenticatedUser user,
			ListingStatus status, int page, int size) {
		boolean isAdmin = user.role() == UserRole.ADMIN;
		if (!isAdmin) {
			throw new BusinessException(AccommodationErrorCode.ADMIN_ONLY);
		}

		int safePage = Math.max(page, 0);
		int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
		Page<Accommodation> result = accommodationRepository.findByListingStatus(status,
				PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.ASC, "createdAt", "id")));
		List<Accommodation> accommodations = result.getContent();
		if (accommodations.isEmpty()) {
			return PageResponse.of(result, accommodation -> null);
		}

		Set<Long> accommodationIds = accommodations.stream().map(Accommodation::getId).collect(Collectors.toSet());
		Set<Long> businessIds = accommodations.stream().map(Accommodation::getHostBusinessId)
				.collect(Collectors.toSet());
		Set<Long> regionIds = accommodations.stream().map(Accommodation::getRegionId).collect(Collectors.toSet());
		Set<Long> categoryIds = accommodations.stream().map(Accommodation::getCategoryId)
				.collect(Collectors.toSet());

		Map<Long, String> businessNames = hostAccountRepository.findBusinessNames(businessIds).stream()
				.collect(Collectors.toMap(BusinessNameView::getId, BusinessNameView::getBusinessName));
		Map<Long, String> regionNames = regionRepository.findAllById(regionIds).stream()
				.collect(Collectors.toMap(Region::getId, Region::getName));
		Map<Long, String> categoryNames = categoryRepository.findAllById(categoryIds).stream()
				.collect(Collectors.toMap(AccommodationCategory::getId, AccommodationCategory::getName));
		Map<Long, Long> roomCounts = roomRepository.findByAccommodationIdIn(accommodationIds).stream()
				.collect(Collectors.groupingBy(Room::getAccommodationId, Collectors.counting()));
		Set<Long> withRefundPolicy = refundPolicyRepository.findByAccommodationIdInAndActiveTrue(accommodationIds)
				.stream().map(RefundPolicy::getAccommodationId).collect(Collectors.toSet());

		Function<Accommodation, AdminAccommodationSummaryResponse> toResponse = accommodation ->
				AdminAccommodationSummaryResponse.of(
						accommodation,
						businessNames.get(accommodation.getHostBusinessId()),
						regionNames.get(accommodation.getRegionId()),
						categoryNames.get(accommodation.getCategoryId()),
						roomCounts.getOrDefault(accommodation.getId(), 0L),
						withRefundPolicy.contains(accommodation.getId()));
		return PageResponse.of(result, toResponse);
	}
}
