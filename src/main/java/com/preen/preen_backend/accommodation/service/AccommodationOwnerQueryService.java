package com.preen.preen_backend.accommodation.service;

import java.util.List;

import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.accommodation.entity.Room;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.RoomRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.host.service.HostService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 숙소·객실이 그 회원(호스트)의 것인지 확인하고, 호스트의 객실 ID를 찾는다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccommodationOwnerQueryService {

	private final AccommodationRepository accommodationRepository;
	private final RoomRepository roomRepository;
	private final HostService hostService;

	/** 이 회원이 숙소 주인(숙소 사업자의 호스트)인지 */
	public boolean isOwnedBy(Long accommodationId, Long userId) {
		return hostService.findBusinessIdOf(userId)
				.map(businessId -> accommodationRepository.existsByIdAndHostBusinessId(accommodationId, businessId))
				.orElse(false); // 사업자가 없는 일반 게스트 → 주인 아님
	}

	/** 객실이 그 회원(호스트)의 것인지 검사한다. 아니면 예외. */
	public void assertRoomOwner(Long roomId, Long userId) {
		Room room = roomRepository.findById(roomId)
				.orElseThrow(() -> new BusinessException(AccommodationErrorCode.ROOM_NOT_FOUND));
		assertAccommodationOwner(room.getAccommodationId(), userId);
	}

	/** 숙소가 그 회원(호스트)의 것인지 검사한다. 숙소가 없으면 ACCOMMODATION_NOT_FOUND, 남의 숙소면 NOT_OWNER. */
	public void assertAccommodationOwner(Long accommodationId, Long userId) {
		Accommodation accommodation = accommodationRepository.findById(accommodationId)
				.orElseThrow(() -> new BusinessException(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND));

		Long myBusinessId = hostService.getBusinessOf(userId).businessId();
		boolean isOwner = myBusinessId.equals(accommodation.getHostBusinessId());
		if (!isOwner) {
			throw new BusinessException(AccommodationErrorCode.NOT_OWNER);
		}
	}

	/**
	 * 호스트의 객실 ID 목록. accommodationId를 주면 그 숙소의 객실만 돌려주고, 본인 숙소가 아니면 예외.
	 */
	public List<Long> getRoomIdsOfHost(Long userId, Long accommodationId) {
		// accommodationId를 주면 그 숙소의 객실만 돌려준다.
		if (accommodationId != null) {
			assertAccommodationOwner(accommodationId, userId);
			return roomRepository.findIdsByAccommodationId(accommodationId);
		}

		// accommodationId가 없으면 호스트의 전체 숙소의 객실을 돌려준다.
		Long businessId = hostService.getBusinessOf(userId).businessId();
		return roomRepository.findIdsByHostBusinessId(businessId);
	}
}
