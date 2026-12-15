package com.preen.preen_backend.host.service;


import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.host.dto.HostDtos.*;
import com.preen.preen_backend.host.entity.HostBusiness;
import com.preen.preen_backend.host.exception.HostErrorCode;
import com.preen.preen_backend.host.repository.HostBusinessRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


/** 관리자 사업자 심사 목록 · 상세 조회 */
@Service
@RequiredArgsConstructor
public class AdminHostBusinessQueryService {
    private static final int MAX_PAGE_SIZE = 50;

    private final HostBusinessRepository businessRepository;


    /** 상태별 신청 목록. 먼저 신청한 순서로 준다. */
    @Transactional(readOnly = true)
    public PageResponse<AdminBusinessResponse> getBusinesses(HostBusiness.ApprovalStatus status, int page, int size){
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE), Sort.by("id").ascending());
        return PageResponse.of(businessRepository.findByApprovalStatus(status, pageable), AdminBusinessResponse::of);
    }

    /** 신청 한 건 상세. */
    @Transactional(readOnly = true)
    public AdminBusinessResponse getBusiness(Long businessId) {
        return businessRepository.findById(businessId)
                .map(AdminBusinessResponse::of)
                .orElseThrow(() -> new BusinessException(HostErrorCode.BUSINESS_NOT_FOUND));
    }

}
