package com.preen.preen_backend.host.service;



import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.host.entity.BusinessRegistrationNo;
import com.preen.preen_backend.host.entity.HostBusiness;
import org.springframework.transaction.annotation.Transactional;
import com.preen.preen_backend.host.exception.HostErrorCode;
import com.preen.preen_backend.host.repository.HostBusinessRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import com.preen.preen_backend.host.dto.HostDtos.*;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;


@Service
@RequiredArgsConstructor
public class HostService {
    /** 날짜·시각은 서버 시간대와 상관없이 한국 시간으로 계산한다. */
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final HostBusinessRepository businessRepository;

    /**
     * 사업자 신청. 번호 형식 검증을 통과하면 PENDING으로 저장한다. 역할은 관리자가 승인할 때 HOST로 바뀐다.
     * 반려된 회원이 다시 신청하면 기존 신청을 고쳐 PENDING으로 되돌린다.
     * 승인되면 메일로 재로그인을 안내하므로 여기서는 토큰을 새로 발급하지 않는다.
     */
    @Transactional
    public BusinessResponse register(Long userId, RegisterRequest request){
        String registrationNo = BusinessRegistrationNo.nomalize(request.businessRegistrationNo())
                .orElseThrow(()-> new BusinessException(HostErrorCode.INVALID_REGISTRATION_NO));
        String businessName = request.businessName().trim();

        Optional<HostBusiness> existing = businessRepository.findFirstByHostUserIdOrderByIdAsc(userId);

        boolean canReapply = existing.map(HostBusiness::isRejected).orElse(false);
        if(existing.isPresent() && !canReapply){
            throw new BusinessException(HostErrorCode.BUSINESS_ALREADY_REGISTERED);
        }

        boolean usedByOtherUser = businessRepository.findByBusinessRegistrationNo(registrationNo)
                .filter(other -> !other.getHostUserId().equals(userId))
                .isPresent();
        if(usedByOtherUser){
            throw new BusinessException(HostErrorCode.DUPLICATE_REGISTRATION_NO);
        }

        HostBusiness business;
        if(canReapply){
            business = existing.get();
            business.reapply(businessName, registrationNo);
        } else {
            business = HostBusiness.pending(userId, businessName, registrationNo, LocalDateTime.now(KST));
        }

        try{
            business = businessRepository.saveAndFlush(business);
        }catch (DataIntegrityViolationException e){
            throw new BusinessException(HostErrorCode.DUPLICATE_REGISTRATION_NO);
        }
        return BusinessResponse.from(business);

    }


    /** 내 사업자 신청 상태(심사 중·승인·반려)와 반려 사유를 돌려준다. */
    @Transactional(readOnly = true)
    public BusinessResponse getMyBusiness(Long userId) {
        return businessRepository.findFirstByHostUserIdOrderByIdAsc(userId)
                .map(BusinessResponse::from)
                .orElseThrow(() -> new BusinessException(HostErrorCode.BUSINESS_NOT_FOUND));
    }





    @Transactional(readOnly = true)
    public BusinessInfo getBusinessOf(Long userId){
        return businessRepository.findFirstByHostUserIdOrderByIdAsc(userId)
                .map(b -> new BusinessInfo(b.getId(), b.getHostUserId()))
                .orElseThrow(()-> new BusinessException(HostErrorCode.BUSINESS_NOT_FOUND));


    }


    // host: "이 회원의 사업자 ID" 는 host가 알려 준다
    // (getBusinessOf는 사업자가 없으면 예외를 던지므로, 없을 수 있는 경우용 메서드가 하나 필요)
    public Optional<Long> findBusinessIdOf(Long userId) {
        return businessRepository.findFirstByHostUserIdOrderByIdAsc(userId).map(HostBusiness::getId);
    }



}
