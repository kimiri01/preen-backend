package com.preen.preen_backend.reservation.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import com.preen.preen_backend.accommodation.dto.RoomInfo;
import com.preen.preen_backend.reservation.entity.Reservation;
import com.preen.preen_backend.reservation.entity.ReservationPriceItem;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import tools.jackson.databind.JsonNode;


public class ReservationDtos {

    /** 응답의 시각은 한국 시간(+09:00)을 붙여 보낸다. */
    private static final ZoneOffset KST = ZoneOffset.ofHours(9);

    /** DB의 LocalDateTime(한국 시간)을 +09:00이 붙은 시각으로 바꾼다. null이면 null. */
    public static OffsetDateTime toKst(LocalDateTime dateTime) {
        return dateTime == null ? null : dateTime.atOffset(KST);
    }


    /**
     * guestName, guestPhone을 보내지 않으면 회원 정보의 이름과 전화번호를 쓴다.
     */
    public record CreateRequest(
            @NotNull(message = "객실을 선택해 주세요.") Long roomId,
            @NotNull(message = "체크인 날짜를 입력해 주세요.") LocalDate checkIn,
            @NotNull(message = "체크아웃 날짜를 입력해 주세요.") LocalDate checkOut,
            @NotNull @Min(value = 1, message = "인원은 1명 이상이어야 합니다.")
            @Max(value = 100, message = "인원이 너무 많습니다.") Integer guestCount,
            @Size(max = 50) @Pattern(regexp = "\\s*+\\S.*", message = "예약자 이름을 입력해 주세요.") String guestName,
            @Pattern(regexp = "^[0-9\\-+ ]{9,20}$", message = "전화번호 형식이 올바르지 않습니다.") String guestPhone
    ) {
    }


    /** 취소 사유. 본문 없이 보내면 "사용자 취소"로 기록한다. 토스 취소 사유는 200자까지다. */
    public record CancelRequest(@Size(max = 200, message = "취소 사유는 200자 이하로 입력해 주세요.") String reason) {
    }


    public record PriceItemResponse(String itemType, String name, BigDecimal amount) {
        public static PriceItemResponse of(ReservationPriceItem item) {
            return new PriceItemResponse(item.getItemType().name(),
                    item.getName(), item.getAmount());

        }
    }

    /**
     * 호스트 예약 목록 검색 조건. 모두 선택값이며, 보내지 않은 조건은 적용하지 않는다. from·to는 체크인 날짜 기준.
     */
    public record HostReservationSearch(
            Long accommodationId,
            Reservation.Status status,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
    }

    /**
     * 환불 내역.
     *
     * @param refundAmount  환불액
     * @param penaltyAmount 위약금 (결제 금액 - 환불액)
     * @param status        REQUESTED(처리 중), COMPLETED(환불 완료), FAILED(환불 실패, 수동 처리 대상)
     * @param refundedAt    환불 완료 시각. 완료 전이면 null
     */
    public record RefundInfo(BigDecimal refundAmount, BigDecimal penaltyAmount, String status,
                             OffsetDateTime refundedAt) {
    }


    /**
     * 내 예약 목록의 한 줄. 상세(ReservationResponse)에서 요금 항목·환불정책·환불 내역·전화번호를 뺐다.
     *
     * @param accommodationImageUrl 숙소 대표 사진 (sort_order 첫 번째). 없으면 null
     * @param holdExpiresAt         PENDING 상태에서 결제를 마쳐야 하는 시각 (만료 표시용)
     */
    public record ReservationSummaryResponse(
            Long id,
            String reservationNo,
            Long accommodationId,
            String accommodationName,
            String accommodationImageUrl,
            Long roomId,
            String roomName,
            LocalDate checkIn,
            LocalDate checkOut,
            int guestCount,
            String guestName,
            BigDecimal totalPrice,
            String status,
            OffsetDateTime holdExpiresAt

    ){
        /** 예약 한 건을 목록 한 줄로 바꾼다. imageUrl은 숙소 대표 사진이고 없으면 null. */
        public static ReservationSummaryResponse of(Reservation r, RoomInfo room, String imageUrl) {
            return new ReservationSummaryResponse(r.getId(), r.getReservationNo(), room.accommodationId(),
                    room.accommodationName(), imageUrl, room.roomId(), room.roomName(), r.getCheckIn(),
                    r.getCheckOut(), r.getGuestCount(), r.getGuestName(), r.getTotalPrice(), r.getStatus().name(),
                    toKst(r.getHoldExpiresAt()));
        }
    }



    /**
     * @param holdExpiresAt PENDING 상태에서 결제를 마쳐야 하는 시각
     * @param approvedAt   결제 승인 시각. 승인 기록이 없거나 상세 조회가 아니면 null.
     * @param refundPolicy  예약 시점의 환불정책 스냅샷
     * @param refund        환불 내역. 환불이 없었으면(결제 전 취소 포함) null.
     *                      취소 요청의 응답에는 방금 저장한 환불 내역이 들어 있다
     */
    public record ReservationResponse(
            Long id,
            String reservationNo,
            Long accommodationId,
            String accommodationName,
            Long roomId,
            String roomName,
            LocalDate checkIn,
            LocalDate checkOut,
            int guestCount,
            String guestName,
            String guestPhone,
            BigDecimal totalPrice,
            String status,
            OffsetDateTime holdExpiresAt,
            OffsetDateTime cancelledAt,
            OffsetDateTime createdAt,
            OffsetDateTime approvedAt,
            List<PriceItemResponse> priceItems,
            JsonNode refundPolicy,
            RefundInfo refund
    ) {
        /** 예약과 요금 항목·객실·환불 내역·결제 승인 시각을 상세 응답으로 바꾼다. refund·approvedAt은 null일 수 있다. */
        public static ReservationResponse of(Reservation r, List<ReservationPriceItem> items, RoomInfo room,
                                             JsonNode refundPolicy, RefundInfo refund, LocalDateTime approvedAt) {
            return new ReservationResponse(r.getId(), r.getReservationNo(), room.accommodationId(),
                    room.accommodationName(), room.roomId(), room.roomName(), r.getCheckIn(), r.getCheckOut(),
                    r.getGuestCount(), r.getGuestName(), r.getGuestPhone(), r.getTotalPrice(), r.getStatus().name(),
                    toKst(r.getHoldExpiresAt()), toKst(r.getCancelledAt()), toKst(r.getCreatedAt()), toKst(approvedAt),
                    items.stream().map(PriceItemResponse::of).toList(), refundPolicy, refund);
        }
    }

    public record HostReservationSummary(
            Long id,
            String reservationNo,
            Long accommodationId,
            String accommodationName,
            Long roomId,
            String roomName,
            LocalDate checkIn,
            LocalDate checkOut,
            int guestCount,
            String guestName,
            BigDecimal totalPrice,
            String status,
            OffsetDateTime createdAt
    ) {
        public static HostReservationSummary of(Reservation r, RoomInfo room) {
            return new HostReservationSummary(r.getId(), r.getReservationNo(), room.accommodationId(),
                    room.accommodationName(), r.getRoomId(), room.roomName(), r.getCheckIn(), r.getCheckOut(),
                    r.getGuestCount(), r.getGuestName(), r.getTotalPrice(), r.getStatus().name(), toKst(r.getCreatedAt()));

        }

    }


    public record HostReservationDetail(
            Long id,
            String reservationNo,
            Long accommodationId,
            String accommodationName,
            Long roomId,
            String roomName,
            LocalDate checkIn,
            LocalDate checkOut,
            int guestCount,
            String guestName,
            String guestPhone,
            BigDecimal totalPrice,
            String status,
            OffsetDateTime cancelledAt,
            OffsetDateTime createdAt,
            List<PriceItemResponse> priceItems,
            RefundInfo refund
    ){
        /** 호스트가 보는 예약 상세. refund는 환불이 없었으면 null. */
        public static HostReservationDetail of(Reservation r, RoomInfo room, List<ReservationPriceItem> items,
                                               RefundInfo refund) {
            return new HostReservationDetail(r.getId(), r.getReservationNo(), room.accommodationId(), room.accommodationName(),
                    r.getRoomId(), room.roomName(), r.getCheckIn(), r.getCheckOut(), r.getGuestCount(),
                    r.getGuestName(), r.getGuestPhone(), r.getTotalPrice(), r.getStatus().name(),
                    toKst(r.getCancelledAt()), toKst(r.getCreatedAt()),
                    items.stream().map(PriceItemResponse::of).toList(), refund);
        }
    }
}
