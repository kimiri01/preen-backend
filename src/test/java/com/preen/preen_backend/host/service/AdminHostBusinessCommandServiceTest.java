package com.preen.preen_backend.host.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.preen.preen_backend.auth.service.UserRoleService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.host.entity.HostBusiness;
import com.preen.preen_backend.host.event.HostBusinessReviewedEvent;
import com.preen.preen_backend.host.repository.HostBusinessRepository;

/** 관리자 사업자 심사(AdminHostBusinessCommandService) 단위 테스트. */
class AdminHostBusinessCommandServiceTest {

    private static final Long BUSINESS_ID = 100L;
    private static final Long USER_ID = 7L;

    @Mock private HostBusinessRepository businessRepository;
    @Mock private UserRoleService userRoleService;
    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks private AdminHostBusinessCommandService commandService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    private HostBusiness pendingBusiness() {
        HostBusiness business = HostBusiness.pending(USER_ID, "프린 스테이", "1234567890",
                LocalDateTime.of(2026, 12, 1, 0, 0));
        ReflectionTestUtils.setField(business, "id", BUSINESS_ID);
        when(businessRepository.findById(BUSINESS_ID)).thenReturn(Optional.of(business));
        return business;
    }

    @Test
    @DisplayName("승인하면 APPROVED로 바꾸고 HOST로 올린 뒤 승인 메일 이벤트를 낸다")
    void approve() {
        HostBusiness business = pendingBusiness();

        commandService.approve(BUSINESS_ID);

        assertEquals(HostBusiness.ApprovalStatus.APPROVED, business.getApprovalStatus());
        verify(userRoleService).promoteToHost(USER_ID);
        verify(eventPublisher).publishEvent(new HostBusinessReviewedEvent(USER_ID, true, null));
    }

    @Test
    @DisplayName("반려하면 앞뒤 공백을 뺀 사유를 저장하고 역할은 바꾸지 않는다")
    void reject() {
        HostBusiness business = pendingBusiness();

        commandService.reject(BUSINESS_ID, "  사업자등록번호가 상호와 다릅니다.  ");

        assertEquals(HostBusiness.ApprovalStatus.REJECTED, business.getApprovalStatus());
        assertEquals("사업자등록번호가 상호와 다릅니다.", business.getRejectReason());
        verify(userRoleService, never()).promoteToHost(any());
        verify(eventPublisher).publishEvent(
                new HostBusinessReviewedEvent(USER_ID, false, "사업자등록번호가 상호와 다릅니다."));
    }

    @Test
    @DisplayName("심사 대기 중이 아닌 신청은 승인할 수 없다")
    void approve_notPending() {
        HostBusiness business = pendingBusiness();
        business.approve(LocalDateTime.of(2026, 12, 2, 0, 0));

        assertThrows(BusinessException.class, () -> commandService.approve(BUSINESS_ID));
        verify(userRoleService, never()).promoteToHost(any());
    }
}
