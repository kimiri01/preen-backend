package com.preen.preen_backend.host.service;



import com.preen.preen_backend.auth.service.UserRoleService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AccessTokenIssuer;
import com.preen.preen_backend.common.security.UserRole;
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
    private final UserRoleService userRoleService;
    private final AccessTokenIssuer accessTokenIssuer;

    /**
     * 사업자 등록. 번호 형식 검증을 통과하면 바로 APPROVED로 저장하고 회원 역할을 HOST로 바꾼다.
     * 기존 액세스 토큰에는 예전 역할이 들어 있으므로 새 토큰을 응답에 담는다.
     *
     */
    @Transactional
    public RegisterResponse register(Long userId, String sessionId, RegisterRequest request){
        String registrationNo = BusinessRegistrationNo.nomalize(request.businessRegistrationNo())
                .orElseThrow(()-> new BusinessException(HostErrorCode.INVALID_REGISTRATION_NO));
        if(businessRepository.existsByHostUserId(userId)){
            throw new BusinessException(HostErrorCode.BUSINESS_ALREADY_REGISTERED);
        }
        if(businessRepository.existsByBusinessRegistrationNo(registrationNo)){
            throw new BusinessException(HostErrorCode.DUPLICATE_REGISTRATION_NO);
        }

        HostBusiness business;
        try{
            business = businessRepository.saveAndFlush(HostBusiness.approved(
                    userId, request.businessName().trim(), registrationNo, LocalDateTime.now(KST)));
        }catch (DataIntegrityViolationException e){
            throw new BusinessException(HostErrorCode.DUPLICATE_REGISTRATION_NO);
        }

        // 기존 코드: tempToken / tempTokenTTL 부분 삭제하고 아래로 교체
        UserRole role = userRoleService.promoteToHost(userId);
        String accessToken = accessTokenIssuer.issue(userId, role, sessionId);

        return new RegisterResponse(
                BusinessResponse.from(business),
                accessToken,
                AccessTokenIssuer.TOKEN_LIFETIME.toSeconds());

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
