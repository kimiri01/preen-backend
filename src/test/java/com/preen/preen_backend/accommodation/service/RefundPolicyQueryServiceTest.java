package com.preen.preen_backend.accommodation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

import com.preen.preen_backend.accommodation.dto.RefundDtos.RefundPolicyResponse;
import com.preen.preen_backend.accommodation.dto.RefundDtos.RefundRule;
import com.preen.preen_backend.accommodation.entity.RefundPolicy;
import com.preen.preen_backend.accommodation.entity.RefundPolicyRule;
import com.preen.preen_backend.accommodation.repository.RefundPolicyRepository;
import com.preen.preen_backend.accommodation.repository.RefundPolicyRuleRepository;

/** 숙소의 현재 환불정책 조회(RefundPolicyQueryService) 단위 테스트 */
class RefundPolicyQueryServiceTest {

	private static final Long ACCOMMODATION_ID = 10L;
	private static final Long POLICY_ID = 5L;

	@Mock private RefundPolicyRepository refundPolicyRepository;
	@Mock private RefundPolicyRuleRepository refundPolicyRuleRepository;

	@InjectMocks private RefundPolicyQueryService service;

	@BeforeEach
	void setUp() {
		MockitoAnnotations.openMocks(this);
	}

	@Test
	@DisplayName("현재 환불정책에 규칙을 일수 내림차순(Repository 순서 그대로)으로 붙여 돌려준다")
	void getActiveRefundPolicyWithRules() {
		RefundPolicy policy = RefundPolicy.createActive(ACCOMMODATION_ID, "v2", "환불 규정");
		ReflectionTestUtils.setField(policy, "id", POLICY_ID);
		when(refundPolicyRepository.findFirstByAccommodationIdAndActiveTrueOrderByIdDesc(ACCOMMODATION_ID))
				.thenReturn(Optional.of(policy));
		when(refundPolicyRuleRepository.findByRefundPolicyIdOrderByDaysBeforeDesc(POLICY_ID)).thenReturn(List.of(
				RefundPolicyRule.of(POLICY_ID, 7, new BigDecimal("1.00")),
				RefundPolicyRule.of(POLICY_ID, 0, new BigDecimal("0.00"))));

		RefundPolicyResponse response = service.getActiveRefundPolicy(ACCOMMODATION_ID).orElseThrow();

		assertEquals(POLICY_ID, response.id());
		assertEquals("v2", response.version());
		assertEquals(List.of(new RefundRule(7, new BigDecimal("1.00")), new RefundRule(0, new BigDecimal("0.00"))),
				response.rules());
	}

	@Test
	@DisplayName("적용 중인 환불정책이 없으면 빈 값이고 규칙은 조회하지 않는다")
	void getActiveRefundPolicyEmpty() {
		when(refundPolicyRepository.findFirstByAccommodationIdAndActiveTrueOrderByIdDesc(ACCOMMODATION_ID))
				.thenReturn(Optional.empty());

		assertTrue(service.getActiveRefundPolicy(ACCOMMODATION_ID).isEmpty());
		verify(refundPolicyRuleRepository, never()).findByRefundPolicyIdOrderByDaysBeforeDesc(any());
	}
}
