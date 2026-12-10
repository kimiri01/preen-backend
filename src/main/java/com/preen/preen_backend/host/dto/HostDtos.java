package com.preen.preen_backend.host.dto;


import com.preen.preen_backend.host.entity.HostBusiness;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** host 요청·응답 모음. */
public class HostDtos {
    private HostDtos(){
    }

    public record RegisterRequest(
            @NotBlank(message = "상호를 입력해 주세요.") @Size(max = 100) String businessName,
            @NotBlank(message = "사업자등록번호를 입력해 주세요.") @Size(max = 20) String businessRegistrationNo
    ) {
    }

    public record BusinessResponse(
            Long id,
            String businessName,
            String businessRegistrationNo,
            String approvalStatus,
            String rejectReason,
            OffsetDateTime createdAt,
            OffsetDateTime reviewedAt
    ) {

        /** 응답의 시각은 한국 시간(+09:00)을 붙여 보낸다. */
        private static final ZoneOffset KST = ZoneOffset.ofHours(9);

        public static BusinessResponse from(HostBusiness business) {
            return new BusinessResponse(business.getId(), business.getBusinessName(),
                    business.getBusinessRegistrationNo(), business.getApprovalStatus().name(),
                    business.getRejectReason(),
                    toKst(business.getCreatedAt()), toKst(business.getReviewedAt()));
        }
        private static OffsetDateTime toKst(LocalDateTime time){
            return time ==  null ?  null : time.atOffset(KST);
        }
    }

    /** 다른 feature가 소유 여부 검사에 쓰는 요약. */
    public record BusinessInfo(Long businessId, Long hostUserId){
    }

    /** 관리자가 사업자 신청을 반려할 때 보내는 사유. 호스트 화면에 그대로 보여 준다. */
    public record RejectRequest(
            @NotBlank(message = "반려 사유를 입력해 주세요.")
            @Size(max=500) String reason
    ){
    }

    /** 관리자 사업자 심사 목록, 상세 항목. 신청한 회원 ID를 함께 준다. */
    public record AdminBusinessResponse(Long hostUserId, BusinessResponse business){
        public static AdminBusinessResponse of(HostBusiness business){
            return new AdminBusinessResponse(business.getHostUserId(), BusinessResponse.from(business));
        }
    }


}
