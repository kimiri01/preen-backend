package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.dto.MemberProfileResponse;
import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.entity.UserPersonalInfo;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.crypto.AesEncryptor;
import com.preen.preen_backend.common.exception.BusinessException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 다른 기능이 회원 ID로 회원의 이름·휴대전화·성인 여부를 조회할 때 쓰는 서비스입니다.
@Service
@RequiredArgsConstructor
public class MemberProfileQueryService {
    // 민법상 성년 나이(만 19세)
    static final int ADULT_AGE = 19;
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final UserRepository users;
    private final UserPersonalInfoRepository personalInfo;
    private final AesEncryptor aesEncryptor;
    private final Clock clock;

    // 활성 회원의 프로필을 돌려줍니다. 탈퇴·정지 회원이거나 개인정보가 없으면 SESSION_INVALID입니다.
    @Transactional(readOnly = true)
    public MemberProfileResponse getProfile(long userId) {
        users.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.SESSION_INVALID));
        UserPersonalInfo info = personalInfo.findById(userId)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.SESSION_INVALID));
        String phone = info.getPhone() == null ? null : aesEncryptor.decrypt(info.getPhone());
        return new MemberProfileResponse(info.getName(), phone, isAdult(info.getBirthDate()));
    }

    // 생년월일이 없으면(소셜 가입 미완료) 성인으로 보지 않습니다.
    private boolean isAdult(LocalDate birthDate) {
        if (birthDate == null) {
            return false;
        }
        LocalDate today = LocalDate.now(clock.withZone(KST));
        return !birthDate.plusYears(ADULT_AGE).isAfter(today);
    }
}
