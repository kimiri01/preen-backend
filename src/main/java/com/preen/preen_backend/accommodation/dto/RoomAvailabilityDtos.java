package com.preen.preen_backend.accommodation.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** 숙소 상세의 기간별 객실 예약 가능 여부·요금 조회 응답 (GET /api/accommodations/{id}/availability). */
public final class RoomAvailabilityDtos {

    private RoomAvailabilityDtos(){

    }


    /**
     * 객실 하나의 기간 조회 결과. available=false면 remainingRooms·totalPrice는 null.
     *
     * @param remainingRooms 기간 중 최소 잔여 개수
     * @param totalPrice     날짜별 판매가 합 (기준 인원 기준, 추가 인원 요금 미포함)
     * @param nightlyPrice   객실 기본 1박 요금
     * @param imageUrl       대표 사진 (sort_order 첫 번째). 없으면 null
     */
    public record RoomAvailability(
            Long roomId, String roomName, int capacity, int maxCapacity,
            BigDecimal extraPersonFee, boolean available,
            Integer remainingRooms,
            BigDecimal totalPrice,
            BigDecimal nightlyPrice,
            String imageUrl
    ) { }

    /** 조회 기간과 객실별 결과. 활성 객실이 없으면 rooms는 빈 목록. */
    public record AvailabilityResponse(
            Long accommodationId, LocalDate checkIn, LocalDate checkOut, int nights,
            List<RoomAvailability> rooms){ }


}
