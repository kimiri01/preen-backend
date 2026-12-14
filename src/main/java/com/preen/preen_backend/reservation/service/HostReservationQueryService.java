package com.preen.preen_backend.reservation.service;

import com.preen.preen_backend.accommodation.dto.RoomInfo;
import com.preen.preen_backend.accommodation.service.AccommodationOwnerQueryService;
import com.preen.preen_backend.accommodation.service.RoomQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.reservation.dto.ReservationDtos.HostReservationDetail;
import com.preen.preen_backend.reservation.dto.ReservationDtos.HostReservationSearch;
import com.preen.preen_backend.reservation.dto.ReservationDtos.HostReservationSummary;
import com.preen.preen_backend.reservation.dto.ReservationDtos.RefundInfo;
import com.preen.preen_backend.reservation.entity.Reservation;
import com.preen.preen_backend.reservation.entity.ReservationPriceItem;
import com.preen.preen_backend.reservation.exception.ReservationErrorCode;
import com.preen.preen_backend.reservation.repository.ReservationPriceItemRepository;
import com.preen.preen_backend.reservation.repository.ReservationRepository;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 호스트 본인 숙소의 예약 목록·상세를 조회한다. 남의 숙소 예약은 없는 예약으로 다룬다. */
@Service
@RequiredArgsConstructor
public class HostReservationQueryService {

    private final ReservationRepository reservationRepository;
    private final ReservationPriceItemRepository priceItemRepository;
    private final RoomQueryService roomQueryService;
    private final AccommodationOwnerQueryService accommodationOwnerQueryService;
    private final RefundInfoProvider refundInfoProvider;

    /** 호스트 본인 숙소의 예약 목록. 숙소·상태·체크인 기간으로 거른다. */
    @Transactional(readOnly = true)
    public PageResponse<HostReservationSummary> getForHost(Long hostUserId, HostReservationSearch search,
                                                           int page, int size) {
        if (search.from() != null && search.to() != null && search.from().isAfter(search.to())) {
            throw new BusinessException(ReservationErrorCode.INVALID_SEARCH_RANGE);
        }
        List<Long> roomIds = accommodationOwnerQueryService.getRoomIdsOfHost(hostUserId, search.accommodationId());
        if (roomIds.isEmpty()) {
            return PageResponse.of(Page.<Reservation>empty(ReservationQueryService.pageable(page, size)), r -> null);
        }

        Page<Reservation> reservations = reservationRepository.searchForHost(
                roomIds, search.status(), search.from(), search.to(), ReservationQueryService.pageable(page, size));
        Map<Long, RoomInfo> rooms = roomQueryService.getRoomInfos(
                reservations.stream().map(Reservation::getRoomId).distinct().toList());
        return PageResponse.of(reservations, r -> HostReservationSummary.of(r, rooms.get(r.getRoomId())));
    }

    /** 호스트 본인 숙소의 예약 상세. 예약번호로 찾는다. */
    @Transactional(readOnly = true)
    public HostReservationDetail getDetailForHost(Long hostUserId, String reservationNo) {
        Reservation r = reservationRepository.findByReservationNo(reservationNo)
                .orElseThrow(() -> new BusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));

        RoomInfo room = roomQueryService.getRoomInfo(r.getRoomId());

        // 남의 숙소 예약은 없는 예약으로 응답한다.
        boolean isOwner = accommodationOwnerQueryService.isOwnedBy(room.accommodationId(), hostUserId);
        if (!isOwner) {
            throw new BusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND);
        }

        List<ReservationPriceItem> items = priceItemRepository.findByReservationIdInOrderByIdAsc(List.of(r.getId()));
        RefundInfo refund = refundInfoProvider.findByReservationIds(List.of(r.getId())).get(r.getId());
        return HostReservationDetail.of(r, room, items, refund);
    }
}
