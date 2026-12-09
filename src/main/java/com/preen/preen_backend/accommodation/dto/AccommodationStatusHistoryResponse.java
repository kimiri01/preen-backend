package com.preen.preen_backend.accommodation.dto;

import java.time.Instant;

import com.preen.preen_backend.accommodation.entity.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.entity.AccommodationStatusHistory;

/** 숙소 판매 상태 변경 이력 한 건 (관리자 숙소 상세용) */
public record AccommodationStatusHistoryResponse(
		Long id,
		ListingStatus previousStatus,
		ListingStatus newStatus,
		String reason,
		ChangedByType changedByType,
		Long changedBy,
		Instant createdAt) {

	/** 상태를 바꾼 주체. 숙소 호스트면 HOST, 다른 회원이면 ADMIN, 회원 없이 바뀌었으면 SYSTEM */
	public enum ChangedByType { HOST, ADMIN, SYSTEM }

	/** 이력 한 건을 응답으로 바꾼다. hostUserId는 숙소 사업자의 회원 ID로, 바꾼 사람이 호스트인지 가리는 데 쓴다. */
	public static AccommodationStatusHistoryResponse of(AccommodationStatusHistory history, Long hostUserId) {
		return new AccommodationStatusHistoryResponse(
				history.getId(),
				history.getPreviousStatus(),
				history.getNewStatus(),
				history.getReason(),
				changedByType(history.getChangedBy(), hostUserId),
				history.getChangedBy(),
				history.getCreatedAt());
	}

	private static ChangedByType changedByType(Long changedBy, Long hostUserId) {
		if (changedBy == null) {
			return ChangedByType.SYSTEM;
		}
		boolean isHost = changedBy.equals(hostUserId);
		return isHost ? ChangedByType.HOST : ChangedByType.ADMIN;
	}
}
