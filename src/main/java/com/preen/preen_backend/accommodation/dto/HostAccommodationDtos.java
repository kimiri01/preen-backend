package com.preen.preen_backend.accommodation.dto;


import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.accommodation.entity.Room;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

//host 페이지에서 사용하는 accommodation 요청, 응답 모음
public final class HostAccommodationDtos {

    private static final String BLANK_ONLY = "\\s*+\\S.*";


    private HostAccommodationDtos(){
    }


    // ---------- 요청 ----------

    public record AccommodationCreateRequest(
            @NotNull(message = "지역을 선택해 주세요.") Long regionId,
            @NotNull(message = "카테고리를 선택해 주세요.") Long categoryId,
            @NotBlank(message = "숙소 이름을 입력해 주세요.") @Size(max = 100) String name,
            @Size(max = 5000) String description,
            @NotBlank(message = "주소를 입력해 주세요.") @Size(max = 255) String address,
            @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
            @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
            @NotNull(message = "체크인 시각을 입력해 주세요.") LocalTime checkInTime,
            @NotNull(message = "체크아웃 시각을 입력해 주세요.") LocalTime checkOutTime,
            @Size(max = 20, message = "이미지는 20장까지 등록할 수 있습니다.")
            List<@NotBlank @Size(max = 2048) String> imageUrls,
            List<@NotNull Long> amenityIds,
            @NotEmpty(message = "객실을 1개 이상 등록해 주세요.")
            List<@Valid RoomCreateRequest> rooms
    ) {
    }


    /**
     * 숙소 세부사항 수정. 보내지 않은(null) 항목은 바꾸지 않는다. imageUrls, amenityIds는 보내면 통째로 교체한다.
     * 공개 상태는 여기서 바꾸지 않고 {link ListingStatusRequest}로 바꾼다.
     */
    public record AccommodationUpdateRequest(
            Long regionId,
            Long categoryId,
            @Size(max = 100) @Pattern(regexp = BLANK_ONLY, message = "숙소 이름을 입력해 주세요.") String name,
            @Size(max = 5000) String description,
            @Size(max = 255) @Pattern(regexp = BLANK_ONLY, message = "주소를 입력해 주세요.") String address,
            @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
            @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
            LocalTime checkInTime,
            LocalTime checkOutTime,
            @Size(max = 20, message = "이미지는 20장까지 등록할 수 있습니다.")
            List<@NotBlank @Size(max = 2048) String> imageUrls,
            List<@NotNull Long> amenityIds
    ) {
    }




    public record RoomCreateRequest(
            @NotBlank(message = "객실 이름을 입력해 주세요.") @Size(max = 100) String name,
            @NotNull @Min(value = 1, message = "기준 인원은 1명 이상이어야 합니다.") Integer capacity,
            @NotNull @Min(value = 1, message = "최대 인원은 1명 이상이어야 합니다.") Integer maxCapacity,
            @NotNull @DecimalMin(value = "0", message = "추가 인원 요금은 0 이상이어야 합니다.")
            @Digits(integer = 10, fraction = 2) BigDecimal extraPersonFee,
            @NotNull @DecimalMin(value = "0", inclusive = false, message = "기본가는 0보다 커야 합니다.")
            @Digits(integer = 10, fraction = 2) BigDecimal nightlyPrice,
            @Size(max = 20, message = "이미지는 20장까지 등록할 수 있습니다.")
            List<@NotBlank @Size(max = 2048) String> imageUrls
    ) {
    }


    /** 보내지 않은(null) 항목은 바꾸지 않는다. */
    public record RoomUpdateRequest(
            @Size(max = 100) @Pattern(regexp = BLANK_ONLY, message = "객실 이름을 입력해 주세요.") String name,
            @Min(value = 1, message = "기준 인원은 1명 이상이어야 합니다.") Integer capacity,
            @Min(value = 1, message = "최대 인원은 1명 이상이어야 합니다.") Integer maxCapacity,
            @DecimalMin(value = "0", message = "추가 인원 요금은 0 이상이어야 합니다.")
            @Digits(integer = 10, fraction = 2) BigDecimal extraPersonFee,
            @DecimalMin(value = "0", inclusive = false, message = "기본가는 0보다 커야 합니다.")
            @Digits(integer = 10, fraction = 2) BigDecimal nightlyPrice,
            @Size(max = 20, message = "이미지는 20장까지 등록할 수 있습니다.")
            List<@NotBlank @Size(max = 2048) String> imageUrls
    ) {
    }

    /** 객실 판매 상태 변경. ACTIVE(판매 중) 또는 INACTIVE(판매 중지) */
    public record RoomStatusUpdateRequest(
            @NotNull(message = "객실 판매 상태를 선택해 주세요.") Room.RoomStatus status
    ) {
    }

    /**
     * 호스트의 내 숙소 목록 한 줄. 공개 상태와 관계없이 모두 나온다.
     *
     * @param readyToList 판매 중인 객실과 환불정책이 있어 공개할 수 있는지
     */
    public record HostAccommodationSummary (Long id, String name, String address, Long regionId,
                                            String regionName, Long categoryId, String categoryName,
                                            String thumbnailUrl, Accommodation.ListingStatus listingStatus,
                                            int roomCount, int activeRoomCount, boolean hasRefundPolicy, boolean readyToList)

    { }


    //--------------응답


    public record AmenityResponse(Long id, String name) {
    }

    public record RoomResponse(Long id, String name, int capacity, int maxCapacity, BigDecimal extraPersonFee,
                               BigDecimal nightlyPrice, Room.RoomStatus status, List<String> imageUrls) {
    }


    //일반 detailResponse와 다른 점은 체크인, 체크아웃 날짜가 포함되어있다.
    // 호스트의 숙소 등록용이다.
    //객실이 포함되어 있는 이유는 객실이 1개 이상 포함되어야 관리자 승인 요청이 가능하다.
    public record HostAccommodationDetail(
            Long id,
            String name,
            String description,
            String address,
            Long regionId,
            String regionName,
            Long categoryId,
            String categoryName,
            BigDecimal latitude,
            BigDecimal longitude,
            LocalTime checkInTime,
            LocalTime checkOutTime,
            Accommodation.ListingStatus listingStatus,
            // 반려·정지 상태일 때 관리자가 남긴 사유. 그 밖의 상태면 null
            String statusReason,
            List<String> imageUrls,
            List<AmenityResponse> amenities,
            List<RoomResponse> rooms,
            RefundDtos.RefundPolicyResponse refundPolicy
    ) {
    }


    /**상태 변경 결과*/
    public record ListingStatusResponse(Long accommodationId,
                                        Accommodation.ListingStatus listingStatus){
        public static ListingStatusResponse of(Accommodation a){
            return new ListingStatusResponse(a.getId(), a.getListingStatus());
        }
    }


}
