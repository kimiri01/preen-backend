package com.preen.preen_backend.mypage.service;

import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.entity.UserCredentials;
import com.preen.preen_backend.auth.entity.UserPersonalInfo;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.RedisLoginSessionRepository;
import com.preen.preen_backend.auth.repository.UserCredentialsRepository;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.auth.service.AuthHashService;
import com.preen.preen_backend.auth.service.EmailCryptoService;
import com.preen.preen_backend.common.crypto.AesEncryptor;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.util.RateLimiter;
import com.preen.preen_backend.mypage.dto.MyProfileResponse;
import com.preen.preen_backend.mypage.dto.MyProfileUpdateRequest;
import com.preen.preen_backend.mypage.dto.PasswordChangeRequest;
import com.preen.preen_backend.mypage.exception.MyPageErrorCode;
import java.time.Clock;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 계정 관리(Should 02): 내 정보 조회·수정, 비밀번호 변경 */
@Service
@RequiredArgsConstructor
public class MyAccountService {

    /** 비밀번호 재설정(PasswordResetService)과 같은 규칙: 영문·숫자·특수문자 포함 8~50자, 공백 없음 */
    private static final Pattern PASSWORD_PATTERN = Pattern.compile(
            "(?U)(?=.*[A-Za-z])(?=.*[0-9])(?=.*[^A-Za-z0-9\\s])(?!.*\\s).{8,50}");
    /** 현재 비밀번호 맞히기 시도를 1분에 5번으로 제한한다. */
    private static final int PASSWORD_CHANGE_PER_MINUTE = 5;

    private final UserRepository users;
    private final UserPersonalInfoRepository personalInfo;
    private final UserCredentialsRepository credentials;
    private final EmailCryptoService emailCrypto;
    private final AesEncryptor aesEncryptor;
    private final AuthHashService hashes;
    private final PasswordEncoder passwordEncoder;
    private final RedisLoginSessionRepository sessions;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    @Transactional(readOnly = true)
    public MyProfileResponse getProfile(long userId) {
        activeUser(userId);
        return toResponse(personalInfo(userId));
    }

    /** 이름·휴대전화만 바꾼다. 이미 만든 예약의 예약자 정보는 바뀌지 않는다(예약 테이블에 따로 저장됨). */
    @Transactional
    public MyProfileResponse updateProfile(long userId, MyProfileUpdateRequest request) {
        activeUser(userId);
        UserPersonalInfo info = personalInfo(userId);

        String digits = request.phone() == null ? "" : request.phone().replaceAll("[^0-9]", "");
        String phone = digits.isEmpty() ? null : formatPhone(digits);
        info.updateProfile(
                request.name().strip(),
                phone == null ? null : aesEncryptor.encrypt(phone),
                phone == null ? null : hashes.hash(digits));
        return toResponse(info);
    }

    /**
     * 현재 비밀번호를 확인한 뒤 새 비밀번호로 바꾼다.
     * 비밀번호 재설정과 같이, 바꾼 뒤에는 모든 기기의 로그인을 끊어 새 비밀번호로 다시 로그인하게 한다.
     */
    @Transactional
    public void changePassword(long userId, PasswordChangeRequest request) {
        rateLimiter.check("password-change:" + userId, PASSWORD_CHANGE_PER_MINUTE);
        activeUser(userId);
        UserCredentials accountCredentials = credentials.findForUpdate(userId)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.SESSION_INVALID));

        if (!passwordEncoder.matches(request.currentPassword(), accountCredentials.getPasswordHash())) {
            throw new BusinessException(MyPageErrorCode.CURRENT_PASSWORD_MISMATCH);
        }
        if (!request.newPassword().equals(request.newPasswordConfirm())) {
            throw new BusinessException(MyPageErrorCode.PASSWORD_CONFIRM_MISMATCH);
        }
        if (!PASSWORD_PATTERN.matcher(request.newPassword()).matches()) {
            throw new BusinessException(MyPageErrorCode.PASSWORD_POLICY_VIOLATION);
        }
        if (passwordEncoder.matches(request.newPassword(), accountCredentials.getPasswordHash())) {
            throw new BusinessException(MyPageErrorCode.PASSWORD_SAME_AS_CURRENT);
        }

        accountCredentials.changePassword(passwordEncoder.encode(request.newPassword()), clock.instant());
        try {
            sessions.deleteByUserId(userId);
        } catch (DataAccessException exception) {
            throw new BusinessException(AuthErrorCode.SESSION_LOOKUP_UNAVAILABLE);
        }
    }

    private User activeUser(long userId) {
        return users.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.SESSION_INVALID));
    }

    private UserPersonalInfo personalInfo(long userId) {
        return personalInfo.findById(userId)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.SESSION_INVALID));
    }

    private MyProfileResponse toResponse(UserPersonalInfo info) {
        return new MyProfileResponse(
                info.getName(),
                info.getEmail() == null ? null : emailCrypto.decrypt(info.getEmail()),
                info.getPhone() == null ? null : aesEncryptor.decrypt(info.getPhone()));
    }

    /** 01012345678 → 010-1234-5678, 0161234567 → 016-123-4567 */
    private static String formatPhone(String digits) {
        int middle = digits.length() == 11 ? 4 : 3;
        return digits.substring(0, 3) + "-" + digits.substring(3, 3 + middle) + "-" + digits.substring(3 + middle);
    }
}
