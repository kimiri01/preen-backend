package com.preen.preen_backend.host.service;


import com.preen.preen_backend.auth.service.UserRoleService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.host.dto.HostDtos.*;
import com.preen.preen_backend.host.entity.HostBusiness;
import com.preen.preen_backend.host.event.HostBusinessReviewedEvent;
import com.preen.preen_backend.host.exception.HostErrorCode;
import com.preen.preen_backend.host.repository.HostBusinessRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;


/** 관리자 사업자 심사(승인·반려). 결과는 DB에 저장된 뒤 메일로 알린다.*/
@Service
@RequiredArgsConstructor
public class AdminHostBusinessCommandService {
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private final HostBusinessRepository businessRepository;
    private final UserRoleService userRoleService;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 승인 : APPROVED로 바꾸고 회원 역할을 HOST로 올린다.
     * 새 역할은 다시 로그인하면 토큰에 들어간다.
     */

    @Transactional
    public AdminBusinessResponse approve(Long businessId){
        HostBusiness business = findPending(businessId);
        business.approve(LocalDateTime.now(KST));
        userRoleService.promoteToHost(business.getHostUserId());
        eventPublisher.publishEvent(
                new HostBusinessReviewedEvent(business.getHostUserId(), true, null)
        );
        return  AdminBusinessResponse.of(business);
    }



    /** 사업자 반려. 사유를 저장하고 결과 메일을 보낸다. */
    @Transactional
    public AdminBusinessResponse reject(Long businessId, String reason) {
        HostBusiness business = findPending(businessId);
        String trimmedReason = reason.trim();
        business.reject(trimmedReason, LocalDateTime.now(KST));
        eventPublisher.publishEvent(new HostBusinessReviewedEvent(business.getHostUserId(), false, trimmedReason));
        return AdminBusinessResponse.of(business);
    }

    private HostBusiness findPending(Long businessId) {
        HostBusiness business = businessRepository.findById(businessId)
                .orElseThrow(() -> new BusinessException(HostErrorCode.BUSINESS_NOT_FOUND));
        if (!business.isPending()) {
            throw new BusinessException(HostErrorCode.BUSINESS_NOT_PENDING);
        }
        return business;
    }
}
