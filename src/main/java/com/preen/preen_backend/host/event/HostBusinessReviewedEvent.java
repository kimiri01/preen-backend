package com.preen.preen_backend.host.event;




/** 관리자가 사업자 신청을 승인, 반려했을 때 결과 메일을 보내기 위한 이벤트 */
public record HostBusinessReviewedEvent(Long hostUserId, boolean approved, String rejectReason) {
}
