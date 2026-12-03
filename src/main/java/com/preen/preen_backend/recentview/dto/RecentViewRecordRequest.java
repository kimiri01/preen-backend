package com.preen.preen_backend.recentview.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 최근 본 숙소 기록 요청 (POST /api/me/recently-viewed)
 *
 * @param accommodationId 방금 본 숙소 ID
 */
public record RecentViewRecordRequest(
        @NotNull @Positive Long accommodationId
) {
}
