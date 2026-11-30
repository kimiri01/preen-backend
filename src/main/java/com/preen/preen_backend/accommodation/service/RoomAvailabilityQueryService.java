package com.preen.preen_backend.accommodation.service;



import com.preen.preen_backend.accommodation.domain.Accommodation;
import com.preen.preen_backend.accommodation.domain.Room;
import com.preen.preen_backend.accommodation.domain.RoomImage;
import com.preen.preen_backend.accommodation.dto.RoomAvailabilityDtos;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.RoomImageRepository;
import com.preen.preen_backend.accommodation.repository.RoomRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.accommodation.dto.RoomAvailabilityDtos.*;
import com.preen.preen_backend.inventory.exception.InventoryErrorCode;
import com.preen.preen_backend.inventory.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoomAvailabilityQueryService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final AccommodationRepository accommodationRepository;
    private final RoomRepository roomRepository;
    private final RoomImageRepository roomImageRepository;
    private final InventoryService inventoryService;
    private final Clock clock;

    public AvailabilityResponse get(Long accommodationId, LocalDate checkIn, LocalDate checkOut) {
        // 1) 공개 숙소인지 (상세 조회와 같은 404)
        accommodationRepository.findById(accommodationId)
                .filter(Accommodation::isListed)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "숙소를 찾을 수 없습니다."));

        // 2) 체크인은 한국 날짜 기준 오늘 이후
        if (checkIn.isBefore(LocalDate.now(clock.withZone(KST)))) {
            throw new BusinessException(InventoryErrorCode.INVALID_DATE_RANGE);
        }
        int nights =(int) ChronoUnit.DAYS.between(checkIn, checkOut);

        // 3) 활성 객실만
        List<Room> rooms = roomRepository.findByAccommodationIdOrderByIdAsc(accommodationId).stream()
                .filter(r -> r.getStatus() == Room.RoomStatus.ACTIVE)
                .toList();


        // 4) 재고 요약 (박수 검증 포함)
        Map<Long, InventoryService.StaySummary> summary = inventoryService.summarize(
                rooms.stream().map(Room::getId).toList(), checkIn, checkOut);

        //활성 객실이 없는 숙소는 먼저 반환한다.
        if(rooms.isEmpty()){
            return new AvailabilityResponse(accommodationId, checkIn, checkOut, nights, List.of());
        }

        // 5) 객실별 대표 사진(sort_order 오름차순 중 첫 번째)
        Map<Long, String> imageByRoom = roomImageRepository
                .findByRoomIdInOrderBySortOrderAsc(
                        rooms.stream().map(Room::getId).toList())
                .stream()
                .collect(Collectors.toMap(
                        RoomImage::getRoomId,
                        RoomImage::getImageUrl,
                        (first, next) -> first)
                );

        // 6) 합치기
        List<RoomAvailability> roomAvailabilities = rooms
                .stream()
                .map(room -> {
                    InventoryService.StaySummary s = summary.get(room.getId());
                    return new RoomAvailability(
                            room.getId(),
                            room.getName(),
                            room.getCapacity(),
                            room.getMaxCapacity(),
                            room.getExtraPersonFee(),
                            s.available(),
                            s.remainingRooms(),
                            s.totalPrice(),
                            room.getNightlyPrice(),
                            imageByRoom.get(room.getId())
                    );
                })
                .toList();

        return new AvailabilityResponse(accommodationId, checkIn, checkOut, nights,
                 roomAvailabilities);
    }
}