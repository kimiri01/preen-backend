package com.preen.preen_backend.accommodation.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.preen.preen_backend.common.storage.StorageClient;
import com.preen.preen_backend.accommodation.dto.RoomInfo;
import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.accommodation.entity.AccommodationImage;
import com.preen.preen_backend.accommodation.entity.Room;
import com.preen.preen_backend.accommodation.entity.RoomImage;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationImageRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.RoomImageRepository;
import com.preen.preen_backend.accommodation.repository.RoomRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 다른 기능(예약·재고)이 쓰는 객실 정보와 숙소·객실 대표 사진 조회 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoomQueryService {

	private final RoomRepository roomRepository;
	private final AccommodationRepository accommodationRepository;
	private final AccommodationImageRepository accommodationImageRepository;
	private final RoomImageRepository roomImageRepository;
    /** DB의 사진 key를 화면용 URL로 바꾼다 (S3면 Presigned URL). */
    private final StorageClient storageClient;

	/** 객실 하나의 정보. 객실이 없으면 ROOM_NOT_FOUND, 숙소가 없으면 ACCOMMODATION_NOT_FOUND. */
	public RoomInfo getRoomInfo(Long roomId) {
		Room room = roomRepository.findById(roomId)
				.orElseThrow(() -> new BusinessException(AccommodationErrorCode.ROOM_NOT_FOUND));

		Accommodation accommodation = accommodationRepository.findById(room.getAccommodationId())
				.orElseThrow(() -> new BusinessException(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND));

		return toRoomInfo(room, accommodation);
	}

	/**여러 객실의 정보를 한 번에 조회한다(예약 목록용). 객실, 숙소가 없으면 결과에서 빠진다.*/
	public Map<Long, RoomInfo> getRoomInfos(Collection<Long> roomIds){
		if(roomIds.isEmpty()){
			return Map.of();
		}
		List<Room> rooms = roomRepository.findAllById(roomIds);
		Map<Long, Accommodation> accommodations = accommodationRepository
				.findAllById(rooms.stream().map(Room::getAccommodationId).distinct().toList())
				.stream()
				.collect(Collectors.toMap(Accommodation::getId, Function.identity()));

		return rooms.stream()
				.filter(room->accommodations.containsKey(room.getAccommodationId()))
				.collect(Collectors.toMap(Room::getId,
						room -> toRoomInfo(room, accommodations.get(room.getAccommodationId()))));
	}

	/** 숙소별 대표 사진 (sort_order 첫 번째). 사진이 없는 숙소는 결과에 없다. */
	public Map<Long, String> getMainImageUrls(Collection<Long> accommodationIds){
		if(accommodationIds.isEmpty()){
			return Map.of();
		}
		return accommodationImageRepository.findAllByAccommodationIdInOrderBySortOrderAsc(accommodationIds)
				.stream()
				.collect(Collectors.toMap(AccommodationImage::getAccommodationId, image -> storageClient.urlFor(image.getImageUrl()),(first,next)->first));
	}

	/** 공개(LISTED) 숙소의 판매 중(ACTIVE) 객실을 id 순으로 돌려준다. 없거나 공개되지 않은 숙소면 ACCOMMODATION_NOT_FOUND(상세 조회와 같은 404). */
	public List<RoomInfo> getActiveRoomsOfListedAccommodation(Long accommodationId) {
		Accommodation accommodation = accommodationRepository.findById(accommodationId)
				.filter(Accommodation::isListed)
				.orElseThrow(() -> new BusinessException(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND));
		return roomRepository.findByAccommodationIdOrderByIdAsc(accommodationId).stream()
				.filter(Room::isActive)
				.map(room -> toRoomInfo(room, accommodation))
				.toList();
	}

	/** 객실별 대표 사진 (sort_order 첫 번째). 사진이 없는 객실은 결과에 없다. */
	public Map<Long, String> getRoomMainImageUrls(Collection<Long> roomIds) {
		if (roomIds.isEmpty()) {
			return Map.of();
		}
		return roomImageRepository.findByRoomIdInOrderBySortOrderAsc(roomIds).stream()
				.collect(Collectors.toMap(RoomImage::getRoomId, image -> storageClient.urlFor(image.getImageUrl()), (first, next) -> first));
	}

	/** 판매 중(ACTIVE)인 모든 객실. 재고 자동 생성 스케줄러가 쓴다. */
	public List<RoomInfo> getAllActiveRooms() {
		List<Room> rooms = roomRepository.findByStatus(Room.RoomStatus.ACTIVE);
		Map<Long, Accommodation> accommodations = accommodationRepository
				.findAllById(rooms.stream().map(Room::getAccommodationId).distinct().toList()).stream()
				.collect(Collectors.toMap(Accommodation::getId, Function.identity()));
		return rooms.stream()
				.filter(r -> accommodations.containsKey(r.getAccommodationId()))
				.map(r -> toRoomInfo(r, accommodations.get(r.getAccommodationId())))
				.toList();
	}

	private RoomInfo toRoomInfo(Room room, Accommodation accommodation) {
		return new RoomInfo(room.getId(), accommodation.getId(), accommodation.getName(), room.getName(),
				room.getCapacity(), room.getMaxCapacity(), room.getExtraPersonFee(), room.getNightlyPrice(),
				room.isActive() && accommodation.isListed());
	}
}
