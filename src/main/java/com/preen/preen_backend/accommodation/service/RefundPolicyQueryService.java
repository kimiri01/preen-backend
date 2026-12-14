package com.preen.preen_backend.accommodation.service;

import java.util.List;
import java.util.Optional;

import com.preen.preen_backend.accommodation.dto.RefundDtos.RefundPolicyResponse;
import com.preen.preen_backend.accommodation.dto.RefundDtos.RefundRule;
import com.preen.preen_backend.accommodation.entity.RefundPolicy;
import com.preen.preen_backend.accommodation.repository.RefundPolicyRepository;
import com.preen.preen_backend.accommodation.repository.RefundPolicyRuleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 숙소의 현재 환불정책과 규칙 조회 (숙소 상세·호스트 화면·예약 생성이 쓴다) */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RefundPolicyQueryService {

	private final RefundPolicyRepository refundPolicyRepository;
	private final RefundPolicyRuleRepository refundPolicyRuleRepository;

	/** 현재 적용 중인 환불정책과 규칙 (일수 내림차순). */
	public Optional<RefundPolicyResponse> getActiveRefundPolicy(Long accommodationId) {
		return refundPolicyRepository.findFirstByAccommodationIdAndActiveTrueOrderByIdDesc(accommodationId)
				.map(this::toPolicyResponse);
	}

	/** 환불정책에 규칙(일수 내림차순)을 붙여 응답으로 바꾼다. */
	public RefundPolicyResponse toPolicyResponse(RefundPolicy policy) {
		List<RefundRule> rules = refundPolicyRuleRepository
				.findByRefundPolicyIdOrderByDaysBeforeDesc(policy.getId()).stream()
				.map(r -> new RefundRule(r.getDaysBefore(), r.getRefundRate()))
				.toList();
		return new RefundPolicyResponse(policy.getId(), policy.getVersion(), policy.getPolicyText(), rules);
	}
}
