package com.preen.preen_backend.accommodation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 관리자가 숙소를 반려·정지할 때 보내는 사유. 호스트 화면에 그대로 보여 준다. */
public record ListingStatusReasonRequest(
        @NotBlank @Size(max = 500) String reason
) {
}
