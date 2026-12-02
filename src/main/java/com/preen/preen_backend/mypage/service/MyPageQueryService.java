package com.preen.preen_backend.mypage.service;

import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.entity.UserPersonalInfo;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.auth.service.EmailCryptoService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.mypage.dto.MyPageSummaryResponse;
import com.preen.preen_backend.mypage.repository.MyPageQueryRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 마이페이지 요약 정보를 모아서 돌려준다. */
@Service
@RequiredArgsConstructor
public class MyPageQueryService {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final UserRepository users;
    private final UserPersonalInfoRepository personalInfo;
    private final EmailCryptoService emailCrypto;
    private final MyPageQueryRepository myPageQueries;
    private final Clock clock;

    @Transactional(readOnly = true)
    public MyPageSummaryResponse getSummary(long userId) {
        User user = users.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.SESSION_INVALID));
        UserPersonalInfo info = personalInfo.findById(userId)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.SESSION_INVALID));

        // 서버 시계는 UTC라서 "오늘"은 한국 날짜 기준으로 계산한다.
        LocalDate today = LocalDate.now(clock.withZone(KOREA));

        return new MyPageSummaryResponse(
                info.getName(),
                info.getEmail() == null ? null : emailCrypto.decrypt(info.getEmail()),
                user.getRole(),
                myPageQueries.countUpcomingReservations(userId, today),
                myPageQueries.countFavorites(userId),
                myPageQueries.findNextReservationId(userId, today));
    }
}
