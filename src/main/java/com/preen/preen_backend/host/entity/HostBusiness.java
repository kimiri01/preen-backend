package com.preen.preen_backend.host.entity;


import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "host_businesses")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HostBusiness {

    public enum ApprovalStatus{
        PENDING,
        APPROVED,
        REJECTED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long hostUserId;


    @Column(nullable = false, length = 100)
    private String businessName;

    @Column(nullable = false, length = 20)
    private String businessRegistrationNo;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ApprovalStatus approvalStatus;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(length = 500)
    private String rejectReason;

    private LocalDateTime reviewedAt;


    /** 1차는 심사 없이 바로 승인 상태로 만든다. approval_status는 이후 심사 기능을 위해 남겨 둔다. */
    public static HostBusiness approved(Long hostUserId, String businessName, String registrationNo,
                                        LocalDateTime now){
        HostBusiness business = new HostBusiness();
        business.hostUserId = hostUserId;
        business.businessName = businessName;
        business.businessRegistrationNo = registrationNo;
        business.approvalStatus = ApprovalStatus.APPROVED;
        business.createdAt = now;
        return  business;
    }
    /** 사업자 신청. 관리자가 승인하기 전까지 PENDING으로 둔다. */
    public static HostBusiness pending(Long hostUserId, String businessName, String registrationNo,
                                       LocalDateTime now){
        HostBusiness business = new HostBusiness();
        business.hostUserId = hostUserId;
        business.businessName = businessName;
        business.businessRegistrationNo = registrationNo;
        business.approvalStatus = ApprovalStatus.PENDING;
        business.createdAt = now;
        return business;
    }

    /** 심사 대기 중인지 확인한다. 승인·반려는 대기 중인 신청에만 할 수 있다. */
    public boolean isPending(){
        return approvalStatus == ApprovalStatus.PENDING;
    }

    /** 반려된 신청인지 확인한다. 반려된 회원만 다시 신청할 수 있다. */
    public boolean isRejected(){
        return approvalStatus == ApprovalStatus.REJECTED;
    }


    /** 관리자 승인 */
    public void approve(LocalDateTime now){
        approvalStatus = ApprovalStatus.APPROVED;
        reviewedAt = now;
    }

    /** 관리자 반려. 사유는 호스트 화면에 그대로 보여 준다. */
    public void reject(String reason, LocalDateTime now){
        approvalStatus = ApprovalStatus.REJECTED;
        rejectReason = reason;
        reviewedAt = now;
    }

    /** 반려된 신청을 고쳐 다시 신청한다. 사업자등록번호 UNIQUE 제약이 있어 새 행을 만들지 않고 이 행을 고친다. */
    public void reapply(String businessName, String registrationNo){
        this.businessName = businessName;
        this.businessRegistrationNo = registrationNo;
        approvalStatus = ApprovalStatus.PENDING;
        rejectReason = null;
        reviewedAt = null;
    }








}
