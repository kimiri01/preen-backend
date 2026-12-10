package com.preen.preen_backend.auth.service;


import com.preen.preen_backend.auth.entity.UserPersonalInfo;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

//다른 기능(사업자 심사 결과 메일 등)이 회원 이메일 원문이 필요할 때 사용합니다.
@Service
@RequiredArgsConstructor
public class UserEmailQueryService {
    private final UserPersonalInfoRepository personalInfoRepository;
    private  final EmailCryptoService emailCrypto;

    //회원의 이메일을 복호화해서 돌려줍니다. 개인정보가 없으면 빈 값입니다.
    @Transactional(readOnly = true)
    public Optional<String> findEmail(Long userId){
        return personalInfoRepository.findById(userId)
                .map(UserPersonalInfo::getEmail)
                .map(emailCrypto::decrypt);
    }

}
