package com.preen.preen_backend.inventory.service;

import com.preen.preen_backend.accommodation.dto.RoomInfo;
import com.preen.preen_backend.accommodation.service.AccommodationQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.inventory.dto.RoomAvailabilityDtos.*;
import com.preen.preen_backend.inventory.exception.InventoryErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * 숙소 상세의 기간별 객실 예약 가능 여부·요금 조회. 객실 정보(accommodation)와 재고 요약(inventory)을 합친다.
 * 재고가 숙소를 보는 방향(inventory → accommodation)만 두려고 inventory에 있다. 숙소 정보는 AccommodationQueryService로만 읽는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoomAvailabilityQueryService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final AccommodationQueryService accommodationQueryService;
    private final InventoryService inventoryService;
    private final Clock clock;

    /** 공개 숙소의 활성 객실별로 checkIn~checkOut(체크아웃 날짜 제외) 예약 가능 여부·잔여·요금을 돌려준다. 조회만 하고 재고를 선점하지 않는다. */
    public AvailabilityResponse get(Long accommodationId, LocalDate checkIn, LocalDate checkOut) {
        // 1) 공개 숙소의 활성 객실 (없거나 공개되지 않은 숙소면 상세 조회와 같은 404)
        List<RoomInfo> rooms = accommodationQueryService.getActiveRoomsOfListedAccommodation(accommodationId);

        // 2) 체크인은 한국 날짜 기준 오늘 이후
        if (checkIn.isBefore(LocalDate.now(clock.withZone(KST)))) {
            throw new BusinessException(InventoryErrorCode.INVALID_DATE_RANGE);
        }
        int nights = (int) ChronoUnit.DAYS.between(checkIn, checkOut);

        // 3) 재고 요약 (박수 검증 포함)
        List<Long> roomIds = rooms.stream().map(RoomInfo::roomId).toList();
        Map<Long, InventoryService.StaySummary> summary = inventoryService.summarize(roomIds, checkIn, checkOut);

        // 활성 객실이 없으면 날짜 검증(3) 후 빈 목록을 돌려준다.
        if (rooms.isEmpty()) {
            return new AvailabilityResponse(accommodationId, checkIn, checkOut, nights, List.of());
        }

        // 4) 객실별 대표 사진(sort_order 오름차순 중 첫 번째)
        Map<Long, String> imageByRoom = accommodationQueryService.getRoomMainImageUrls(roomIds);

        // 5) 합치기
        List<RoomAvailability> roomAvailabilities = rooms.stream()
                .map(room -> {
                    InventoryService.StaySummary s = summary.get(room.roomId());
                    return new RoomAvailability(
                            room.roomId(),
                            room.roomName(),
                            room.capacity(),
                            room.maxCapacity(),
                            room.extraPersonFee(),
                            s.available(),
                            s.remainingRooms(),
                            s.totalPrice(),
                            room.nightlyPrice(),
                            imageByRoom.get(room.roomId())
                    );
                })
                .toList();

        return new AvailabilityResponse(accommodationId, checkIn, checkOut, nights, roomAvailabilities);
    }
}
