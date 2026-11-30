package com.preen.preen_backend.accommodation.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class RoomAvailabilityDtos {

    private RoomAvailabilityDtos(){

    }


    /** 객실 하나의 기간 조회 결과. available=false면 remainingRooms·totalPrice는 null. */
    public record RoomAvailability(
            Long roomId, String roomName, int capacity, int maxCapacity,
            BigDecimal extraPersonFee, boolean available,
            Integer remainingRooms,  //기간 중 최소 잔여 개수
            BigDecimal totalPrice //날짜별 판매가 합(기준 인원 기준, 추가 인원 요금 미포함)
    ){

    }

    public record AvailabilityResponse(
            Long accommodationId, LocalDate checkIn, LocalDate checkOut, int nights,
            List<RoomAvailability> rooms){ }


}
