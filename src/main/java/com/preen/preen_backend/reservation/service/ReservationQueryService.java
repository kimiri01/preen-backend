package com.preen.preen_backend.reservation.service;

import com.preen.preen_backend.accommodation.dto.RoomInfo;
import com.preen.preen_backend.accommodation.service.AccommodationQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.reservation.dto.ReservationDtos.RefundInfo;
import com.preen.preen_backend.reservation.dto.ReservationDtos.ReservationResponse;
import com.preen.preen_backend.reservation.dto.ReservationDtos.ReservationSummaryResponse;
import com.preen.preen_backend.reservation.entity.Reservation;
import com.preen.preen_backend.reservation.entity.Reservation.Status;
import com.preen.preen_backend.reservation.entity.ReservationPriceItem;
import com.preen.preen_backend.reservation.exception.ReservationErrorCode;
import com.preen.preen_backend.reservation.repository.ReservationPriceItemRepository;
import com.preen.preen_backend.reservation.repository.ReservationRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 손님 본인의 예약 목록·상세를 조회하고, 예약을 상세 응답으로 바꾼다. */
@Service
@RequiredArgsConstructor
public class ReservationQueryService {

    private static final int MAX_PAGE_SIZE = 50;

    private final ReservationRepository reservationRepository;
    private final ReservationPriceItemRepository priceItemRepository;
    private final AccommodationQueryService accommodationQueryService;
    private final RefundInfoProvider refundInfoProvider;
    private final PaidAtProvider paidAtProvider;
    private final ObjectMapper objectMapper;

    /** 내 예약 목록. status가 없으면 전체, 있으면 그 상태만 거른 뒤 페이지를 나눈다. */
    @Transactional(readOnly = true)
    public PageResponse<ReservationSummaryResponse> getMine(Long userId, Status status, int page, int size) {
        PageRequest pageable = pageable(page, size);
        return toSummaryPage(status == null
                ? reservationRepository.findByUserId(userId, pageable)
                : reservationRepository.findByUserIdAndStatus(userId, status, pageable));
    }

    /** 본인 예약만 볼 수 있다. 남의 예약은 없는 예약으로 응답한다. 환불 내역이 있으면 함께 준다. */
    @Transactional(readOnly = true)
    public ReservationResponse getDetail(Long userId, Long reservationId) {
        Reservation reservation = reservationRepository.findById(reservationId)
                .filter(r -> r.getUserId().equals(userId))
                .orElseThrow(() -> new BusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));
        return toResponse(reservation);
    }

    /** 예약 하나를 요금 항목·객실·환불 내역·결제 승인 시각과 함께 상세 응답으로 바꾼다. 취소 응답에도 쓴다. */
    public ReservationResponse toResponse(Reservation reservation) {
        Long reservationId = reservation.getId();
        LocalDateTime approvedAt = paidAtProvider.findLatestPaidAt(reservationId)
                .orElse(null);
        return toResponse(reservation,
                priceItemRepository.findByReservationIdInOrderByIdAsc(List.of(reservationId)),
                accommodationQueryService.getRoomInfo(reservation.getRoomId()),
                refundInfoProvider.findByReservationIds(List.of(reservationId)).get(reservationId),
                approvedAt);
    }

    /** 이미 조회한 요금 항목·객실로 상세 응답을 만든다. 예약 생성 응답처럼 다시 조회할 필요가 없을 때 쓴다. */
    public ReservationResponse toResponse(Reservation reservation, List<ReservationPriceItem> items, RoomInfo room,
                                          RefundInfo refund, LocalDateTime approvedAt) {
        JsonNode policy;
        try {
            policy = objectMapper.readTree(reservation.getRefundPolicySnapshot());
        } catch (JacksonException e) {
            policy = null;
        }
        return ReservationResponse.of(reservation, items, room, policy, refund, approvedAt);
    }

    /** 최신 예약순 페이지. page는 0 이상, size는 1~50으로 맞춘다. 호스트 예약 목록도 같은 기준을 쓴다. */
    static PageRequest pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "id"));
    }

    /**
     * 목록 한 페이지. 객실·숙소·사진을 ID로 모아 한 번씩만 조회한다.
     * (예전에는 예약마다 getRoomInfo로 객실·숙소를 따로 조회해서 쿼리가 예약 수만큼 늘었다)
     */
    private PageResponse<ReservationSummaryResponse> toSummaryPage(Page<Reservation> page) {
        List<Long> roomIds = page.getContent().stream()
                .map(Reservation::getRoomId)
                .distinct().toList();
        Map<Long, RoomInfo> rooms = accommodationQueryService.getRoomInfos(roomIds);
        Map<Long, String> images = accommodationQueryService.getMainImageUrls(
                rooms.values().stream().map(RoomInfo::accommodationId).distinct().toList());

        return PageResponse.of(page, r -> {
            RoomInfo room = rooms.get(r.getRoomId());
            return ReservationSummaryResponse.of(r, room, images.get(room.accommodationId()));
        });
    }
}
