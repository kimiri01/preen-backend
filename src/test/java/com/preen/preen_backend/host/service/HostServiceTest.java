package com.preen.preen_backend.host.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

import com.preen.preen_backend.host.entity.HostBusiness;
import com.preen.preen_backend.host.repository.HostBusinessRepository;

/**
 * 사업자 조회(HostService) 단위 테스트.
 */
class HostServiceTest {

    private static final Long USER_ID = 7L;

    @Mock private HostBusinessRepository businessRepository;

    @InjectMocks private HostService hostService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    @DisplayName("사업자가 있으면 사업자 ID를 돌려준다")
    void findBusinessIdOf_found() {
        HostBusiness business = HostBusiness.approved(USER_ID, "프린 스테이", "1234567890",
                LocalDateTime.of(2026, 11, 1, 0, 0));
        ReflectionTestUtils.setField(business, "id", 100L);
        when(businessRepository.findFirstByHostUserIdOrderByIdAsc(USER_ID)).thenReturn(Optional.of(business));

        assertEquals(Optional.of(100L), hostService.findBusinessIdOf(USER_ID));
    }

    @Test
    @DisplayName("사업자가 없으면 예외 대신 빈 값을 돌려준다")
    void findBusinessIdOf_notFound() {
        when(businessRepository.findFirstByHostUserIdOrderByIdAsc(USER_ID)).thenReturn(Optional.empty());

        assertTrue(hostService.findBusinessIdOf(USER_ID).isEmpty());
    }
}
