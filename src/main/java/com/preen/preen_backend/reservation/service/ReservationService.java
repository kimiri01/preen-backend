package com.preen.preen_backend.reservation.service;


import com.preen.preen_backend.accommodation.dto.RefundDtos.*;
import com.preen.preen_backend.accommodation.dto.RoomInfo;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.inventory.service.InventoryService;
import com.preen.preen_backend.payment.service.PaymentQueryService;
import com.preen.preen_backend.reservation.entity.ReservationPriceItem;
import com.preen.preen_backend.reservation.entity.ReservationPriceItem.ItemType;
import com.preen.preen_backend.reservation.entity.ReservationStatusHistory;
import com.preen.preen_backend.reservation.dto.ReservationDtos;
import com.preen.preen_backend.reservation.dto.ReservationDtos.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import tools.jackson.core.JacksonException; // JsonProcessingException 대신 사용
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.accommodation.service.AccommodationQueryService;
import com.preen.preen_backend.reservation.entity.Reservation;
import com.preen.preen_backend.reservation.entity.Reservation.Status;
import com.preen.preen_backend.reservation.exception.ReservationErrorCode;
import com.preen.preen_backend.reservation.repository.ReservationPriceItemRepository;
import com.preen.preen_backend.reservation.repository.ReservationRepository;
import com.preen.preen_backend.reservation.repository.ReservationStatusHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import com.preen.preen_backend.inventory.dto.InventoryDtos.NightPrice;
import com.preen.preen_backend.reservation.dto.ReservationDtos.*;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.preen.preen_backend.reservation.service.RefundCalculator.RefundAmount;
import com.preen.preen_backend.auth.service.UserProfileQueryService;
import com.preen.preen_backend.auth.service.UserProfileQueryService.UserProfile;




    @Slf4j
    @Service
    @RequiredArgsConstructor
    public class ReservationService {
        /** 날짜·시각은 서버 시간대와 상관없이 한국 시간으로 계산한다. */
        private static final ZoneId KST = ZoneId.of("Asia/Seoul");


        private static final int MAX_PAGE_SIZE = 50;
        private static final String NO_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        private static final int NO_RANDOM_LENGTH = 12;
        private static final SecureRandom RANDOM = new SecureRandom();

        private final ReservationRepository reservationRepository;
        private final ReservationPriceItemRepository priceItemRepository;
        private final ReservationStatusHistoryRepository historyRepository;
        private final UserProfileQueryService userProfileQueryService;
        private final AccommodationQueryService accommodationQueryService;
        private final InventoryService inventoryService;
        private final RefundInfoProvider refundInfoProvider;
        private final PaymentRefunder paymentRefunder;
        private final PaymentQueryService paymentQueryService;
        private final ApplicationEventPublisher eventPublisher;
        private final TransactionTemplate transactionTemplate;
        private final ReservationProperties properties;
        private final ObjectMapper objectMapper;


        // ---------- 생성 ----------

        /** 만 19세 이상인지 확인한다. 생년월일이 없으면 성인으로 보지 않는다. */
        static boolean isAdult(LocalDate birthDate, LocalDate today) {
            return birthDate != null && !birthDate.plusYears(19).isAfter(today);
        }

        /**
         * 예약 생성. 한 트랜잭션으로 예약 저장(PENDING), 재고 선점, 요금 항목 저장을 한다.
         * 재고 선점이 하루라도 실패하면 전체가 롤백된다.
         */
        @Transactional
        public ReservationResponse create(Long userId, CreateRequest request) {
            LocalDateTime now = LocalDateTime.now(KST);
            LocalDate today = now.toLocalDate();
            if (!request.checkOut().isAfter(request.checkIn()) || request.checkIn().isBefore(today)) {
                throw new BusinessException(ReservationErrorCode.INVALID_DATES);
            }
            UserProfile me = userProfileQueryService.findProfile(userId)
                    .orElseThrow(() -> new BusinessException(ReservationErrorCode.ADULT_ONLY));
            if (!isAdult(me.birthDate(), today)) {
                throw new BusinessException(ReservationErrorCode.ADULT_ONLY);
            }
            RoomInfo room = accommodationQueryService.getRoomInfo(request.roomId());
            if (accommodationQueryService.isOwnedBy(room.accommodationId(), userId)) {
                throw new BusinessException(ReservationErrorCode.SELF_RESERVATION_NOT_ALLOWED);
            }
            if (!room.sellable()) {
                throw new BusinessException(ReservationErrorCode.ROOM_NOT_AVAILABLE);
            }
            if (request.guestCount() > room.maxCapacity()) {
                throw new BusinessException(ReservationErrorCode.GUEST_COUNT_EXCEEDED);
            }
            RefundPolicyResponse policy = accommodationQueryService.getActiveRefundPolicy(room.accommodationId())
                    .orElseThrow(() -> new BusinessException(ReservationErrorCode.ROOM_NOT_AVAILABLE));

            String guestName = request.guestName() != null ? request.guestName().trim() : me.name();
            String guestPhone = request.guestPhone() != null ? request.guestPhone() : me.phone();
            LocalDateTime holdExpiresAt = now.plus(properties.holdDuration());

            Reservation reservation = reservationRepository.save(Reservation.pending(
                    newReservationNo(today), userId, room.roomId(), policy.id(), request.checkIn(), request.checkOut(),
                    request.guestCount(), guestName, guestPhone, toJson(policy), now, holdExpiresAt));

            List<NightPrice> nights = inventoryService.hold(reservation.getId(), room.roomId(),
                    request.checkIn(), request.checkOut(), holdExpiresAt);

            List<ReservationPriceItem> items = new ArrayList<>();
            BigDecimal roomAmount = nights.stream().map(NightPrice::price).reduce(BigDecimal.ZERO, BigDecimal::add);
            items.add(ReservationPriceItem.of(reservation.getId(), ItemType.ROOM,
                    "객실 요금 (" + nights.size() + "박)", roomAmount));
            int extraPersons = request.guestCount() - room.capacity();
            BigDecimal extraAmount = room.extraPersonFee()
                    .multiply(BigDecimal.valueOf(extraPersons))
                    .multiply(BigDecimal.valueOf(nights.size()));
            if (extraAmount.signum() > 0) {
                items.add(ReservationPriceItem.of(reservation.getId(), ItemType.EXTRA_PERSON,
                        "추가 인원 요금 (" + extraPersons + "명 × " + nights.size() + "박)", extraAmount));
            }
            priceItemRepository.saveAll(items);
            reservation.changeTotalPrice(items.stream().map(ReservationPriceItem::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add));

            recordHistory(reservation.getId(), userId, null, Status.PENDING, "예약 생성", now);
            return toResponse(reservation, items, room, null, null);
        }

        // ---------- 조회 ----------

        /** status가 없으면 전체, 있으면 그 상태만 거른 뒤 페이지를 나눈다. */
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

        // ---------- 취소 ----------

        /**
         * 본인 예약을 취소한다. 한 트랜잭션으로 상태 변경, 재고 해제, 이력 저장, 환불을 한다.
         * 결제된(CONFIRMED) 예약이면 예약 때 저장한 환불정책으로 환불액을 계산해 토스 결제를 취소한다.
         * 토스 취소가 실패하면 전체가 롤백되어 예약은 그대로 남는다.
         */
        @Transactional
        public ReservationResponse cancel(Long userId, Long reservationId, CancelRequest request) {
            LocalDateTime now = LocalDateTime.now(KST);
            Reservation reservation = reservationRepository.findByIdForUpdate(reservationId)
                    .filter(r -> r.getUserId().equals(userId))
                    .orElseThrow(() -> new BusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));
            if (!reservation.isCancellable(now.toLocalDate())) {
                throw new BusinessException(ReservationErrorCode.NOT_CANCELLABLE);
            }

            //결과를 모르는 결제가 있으면 대사 스케줄러가 정리할 때까지 취소하지 않는다.
            boolean approvalInProgress = reservation.isStatus(Status.PENDING)
                    && paymentRefunder.isApprovalInProgress(reservationId);
            if(approvalInProgress){
                throw new BusinessException(ReservationErrorCode.PAYMENT_IN_PROGRESS);
            }

            Status previous = reservation.getStatus();
            boolean hasReason = request != null && request.reason() != null && !request.reason().isBlank();
            String reason = hasReason ? request.reason().trim() : "사용자 취소";

            reservation.cancel(now);
            inventoryService.release(reservationId);
            recordHistory(reservationId, userId, previous, Status.CANCELLED, reason, now);

            boolean wasPaid = previous == Status.CONFIRMED;
            if (wasPaid) {
                RefundAmount amount = RefundCalculator.calculate(readRefundRules(reservation),
                        reservation.getTotalPrice(), now.toLocalDate(), reservation.getCheckIn());
                paymentRefunder.refund(reservationId, amount.refundAmount(), amount.penaltyAmount(), reason);
            }
            return toResponse(reservation);
        }

//--------------------만료

        /**
         * 결제 제한 시간(holdExpiresAt)이 지난 PENDING 예약을 취소하고 선점한 재고를 해제한다.
         * 예약마다 별도 트랜잭션으로 처리해, 한 건이 실패해도 나머지는 계속 처리한다.
         *
         * @return 만료 처리한 예약 수
         */
        public int expireOverdue() {
            LocalDateTime now = LocalDateTime.now(KST);
            int expired = 0;
            for (Long id : reservationRepository.findIdsByStatusAndHoldExpired(Status.PENDING, now)) {
                try {
                    if (Boolean.TRUE.equals(transactionTemplate.execute(tx -> expire(id, now)))) {
                        expired++;
                    }
                } catch (RuntimeException e) {
                    log.error("예약 만료 처리 실패 reservationId={}", id, e);
                }
            }
            return expired;
        }

        /** 행을 잠근 뒤 다시 확인한다. 그 사이 결제·취소로 상태가 바뀌었으면 건드리지 않는다. */
        private boolean expire(Long reservationId, LocalDateTime now) {
            Reservation reservation = reservationRepository.findByIdForUpdate(reservationId).orElse(null);
            if (reservation == null || !reservation.isStatus(Status.PENDING)
                    || reservation.getHoldExpiresAt().isAfter(now)) {
                return false;
            }
            if(paymentRefunder.isApprovalInProgress(reservationId)){
                return false;
            }
            reservation.cancel(now);
            inventoryService.release(reservationId);
            recordHistory(reservationId, null, Status.PENDING, Status.CANCELLED, "결제 시간 만료", now);
            return true;
        }




        //--------------------호스트--------------
        @Transactional(readOnly = true)
        public HostReservationDetail getDetailForHost(Long hostUserId, String reservationNo){
            Reservation r = reservationRepository.findByReservationNo(reservationNo)
                    .orElseThrow(() -> new BusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));

            RoomInfo room = accommodationQueryService.getRoomInfo(r.getRoomId());

            //남의 숙소 예약은 없는 예약으로 응답한다.
            boolean isOwner = accommodationQueryService.isOwnedBy(room.accommodationId(), hostUserId);
            if(!isOwner){
                throw new BusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND);
            }

            List<PriceItemResponse> items = priceItemRepository
                    .findByReservationIdInOrderByIdAsc(List.of(r.getId()))
                    .stream()
                    .map(PriceItemResponse::of)
                    .toList();
            RefundInfo refund = refundInfoProvider.findByReservationIds(List.of(r.getId()))
                    .get(r.getId());

            return new HostReservationDetail(
                    r.getReservationNo(),
                    room.accommodationId(), room.accommodationName(),
                    r.getRoomId(), room.roomName(),
                    r.getCheckIn(), r.getCheckOut(), r.getGuestCount(), r.getGuestName(), r.getGuestPhone(),
                    r.getTotalPrice(), r.getStatus().name(), ReservationDtos.toKst(r.getCancelledAt()),
                    ReservationDtos.toKst(r.getCreatedAt()),
                    items, refund);

        }


        /** 호스트 본인 숙소의 예약 목록. 숙소·상태·체크인 기간으로 거른다. */
        @Transactional(readOnly = true)
        public PageResponse<HostReservationSummary> getForHost(Long hostUserId, HostReservationSearch search,
                                                               int page, int size) {
            if (search.from() != null && search.to() != null && search.from().isAfter(search.to())) {
                throw new BusinessException(ReservationErrorCode.INVALID_SEARCH_RANGE);
            }
            List<Long> roomIds = accommodationQueryService.getRoomIdsOfHost(hostUserId, search.accommodationId());
            if (roomIds.isEmpty()) {
                return PageResponse.of(Page.<Reservation>empty(pageable(page, size)), r->null);
            }

            Page<Reservation> reservations = reservationRepository.searchForHost(
                    roomIds, search.status(), search.from(), search.to(), pageable(page, size));
            Map<Long, RoomInfo> rooms = accommodationQueryService.getRoomInfos(
                    reservations.stream().map(Reservation::getRoomId).distinct().toList());
            return PageResponse.of(reservations, r -> HostReservationSummary.of(r, rooms.get(r.getRoomId())));
        }




//--------------------내부


        private void recordHistory(Long reservationId, Long changedBy, Status previous, Status next, String reason,
                                   LocalDateTime now) {
            historyRepository.save(ReservationStatusHistory.of(reservationId, changedBy, previous, next, reason, now));
        }

        /** 추측하기 어려운 예약번호. 예: R261111-K7M2Q9XWPB4T */
        private static String newReservationNo(LocalDate today) {
            StringBuilder sb = new StringBuilder("R").append(today.format(DateTimeFormatter.ofPattern("yyMMdd")))
                    .append('-');
            for (int i = 0; i < NO_RANDOM_LENGTH; i++) {
                sb.append(NO_ALPHABET.charAt(RANDOM.nextInt(NO_ALPHABET.length())));
            }
            return sb.toString();
        }



        private String toJson(Object value) {
            try {
                return objectMapper.writeValueAsString(value);
            } catch (JacksonException e) {
                throw new IllegalStateException(e);
            }
        }

        /** 예약 때 저장한 환불정책 스냅샷(RefundPolicyResponse JSON)에서 규칙을 읽는다. */
        private List<RefundRule> readRefundRules(Reservation reservation) {
            List<RefundRule> rules;
            try {
                rules = objectMapper.readValue(reservation.getRefundPolicySnapshot(), RefundPolicyResponse.class).rules();
            } catch (JacksonException e) {
                throw new IllegalStateException("환불정책 스냅샷을 읽을 수 없습니다. reservationId=" + reservation.getId(), e);
            }
            // 규칙이 없을 때 0%로 계산하면 사용자가 전액을 잃으므로, 환불 계산 전에 실패시킨다.
            if (rules == null || rules.isEmpty()) {
                throw new IllegalStateException("환불정책 스냅샷에 환불 규칙이 없습니다. reservationId=" + reservation.getId());
            }
            return rules;
        }


        private PageRequest pageable(int page, int size) {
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
                return new ReservationSummaryResponse(
                        r.getId(),
                        r.getReservationNo(),
                        room.accommodationId(),
                        room.accommodationName(),
                        images.get(room.accommodationId()),
                        room.roomId(),
                        room.roomName(),
                        r.getCheckIn(),
                        r.getCheckOut(),
                        r.getGuestCount(),
                        r.getGuestName(),
                        r.getTotalPrice(),
                        r.getStatus().name(),
                        ReservationDtos.toKst(r.getHoldExpiresAt())
                );
            });
        }



        private ReservationResponse toResponse(Reservation reservation) {
            Long reservationId = reservation.getId();
            LocalDateTime approvedAt = paymentQueryService.findLatestPaidAt(reservationId)
                    .orElse(null);
            return toResponse(reservation,
                    priceItemRepository.findByReservationIdInOrderByIdAsc(List.of(reservationId)),
                    accommodationQueryService.getRoomInfo(reservation.getRoomId()),
                    refundInfoProvider.findByReservationIds(List.of(reservationId)).get(reservationId),
                    approvedAt);
        }

        private ReservationResponse toResponse(Reservation r, List<ReservationPriceItem> items, RoomInfo room,
                                               RefundInfo refund, LocalDateTime approvedAt) {
            JsonNode policy;
            try {
                policy = objectMapper.readTree(r.getRefundPolicySnapshot());
            } catch (JacksonException e) {
                policy = null;
            }
            return new ReservationResponse(r.getId(), r.getReservationNo(), room.accommodationId(),
                    room.accommodationName(), room.roomId(), room.roomName(), r.getCheckIn(), r.getCheckOut(),
                    r.getGuestCount(), r.getGuestName(), r.getGuestPhone(), r.getTotalPrice(), r.getStatus().name(),
                    ReservationDtos.toKst(r.getHoldExpiresAt()), ReservationDtos.toKst(r.getCancelledAt()),
                    ReservationDtos.toKst(r.getCreatedAt()), ReservationDtos.toKst(approvedAt),
                    items.stream().map(i -> new PriceItemResponse(i.getItemType().name(), i.getName(), i.getAmount()))
                            .toList(),
                    policy, refund);
        }



    }
