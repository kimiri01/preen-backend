package com.preen.preen_backend.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.auth.dto.MemberProfileResponse;
import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.entity.UserPersonalInfo;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.crypto.AesEncryptor;
import com.preen.preen_backend.common.exception.BusinessException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** 회원 프로필 조회(MemberProfileQueryService) 단위 테스트. DB 없이 Repository를 가짜로 바꿔 검사합니다. */
class MemberProfileQueryServiceTest {
    private static final long USER_ID = 7L;
    // UTC로는 12월 2일이지만 한국 시간으로는 2026-12-03 00:30
    private static final Instant NOW = Instant.parse("2026-12-02T15:30:00Z");

    private final UserRepository users = mock(UserRepository.class);
    private final UserPersonalInfoRepository personalInfo = mock(UserPersonalInfoRepository.class);
    private final AesEncryptor aesEncryptor = mock(AesEncryptor.class);
    private MemberProfileQueryService service;

    @BeforeEach
    void setUp() {
        service = new MemberProfileQueryService(users, personalInfo, aesEncryptor, Clock.fixed(NOW, ZoneOffset.UTC));
        when(users.findById(USER_ID)).thenReturn(Optional.of(User.guest()));
    }

    @Test
    @DisplayName("한국 날짜로 만 19세 생일 당일이면 성인이다")
    void adultOnNineteenthBirthdayInKorea() {
        givenPersonalInfo(LocalDate.of(2007, 12, 3), null);

        assertTrue(service.getProfile(USER_ID).adult());
    }

    @Test
    @DisplayName("만 19세 생일 하루 전이면 성인이 아니다")
    void notAdultTheDayBeforeNineteenthBirthday() {
        givenPersonalInfo(LocalDate.of(2007, 12, 4), null);

        assertFalse(service.getProfile(USER_ID).adult());
    }

    @Test
    @DisplayName("생년월일이 없으면(소셜 가입 미완료) 성인으로 보지 않는다")
    void notAdultWithoutBirthDate() {
        givenPersonalInfo(null, null);

        assertFalse(service.getProfile(USER_ID).adult());
    }

    @Test
    @DisplayName("저장된 휴대전화는 복호화해서 돌려주고, 없으면 null이다")
    void decryptsPhone() {
        givenPersonalInfo(LocalDate.of(1995, 1, 1), "encrypted-phone");
        when(aesEncryptor.decrypt("encrypted-phone")).thenReturn("010-2222-3333");

        MemberProfileResponse profile = service.getProfile(USER_ID);

        assertEquals("김예약", profile.name());
        assertEquals("010-2222-3333", profile.phone());
    }

    @Test
    @DisplayName("휴대전화를 등록하지 않았으면 phone은 null이다")
    void phoneIsNullWhenNotRegistered() {
        givenPersonalInfo(LocalDate.of(1995, 1, 1), null);

        assertNull(service.getProfile(USER_ID).phone());
    }

    @Test
    @DisplayName("탈퇴·정지 회원이면 SESSION_INVALID")
    void inactiveUserIsRejected() {
        User withdrawn = User.guest();
        ReflectionTestUtils.setField(withdrawn, "status", "WITHDRAWN");
        when(users.findById(USER_ID)).thenReturn(Optional.of(withdrawn));

        BusinessException exception = assertThrows(BusinessException.class, () -> service.getProfile(USER_ID));
        assertEquals(AuthErrorCode.SESSION_INVALID, exception.getErrorCode());
    }

    private void givenPersonalInfo(LocalDate birthDate, String encryptedPhone) {
        UserPersonalInfo info = UserPersonalInfo.create(USER_ID, "김예약", "encrypted-email", "hash", birthDate);
        if (encryptedPhone != null) {
            info.updateProfile("김예약", encryptedPhone, "phone-hash");
        }
        when(personalInfo.findById(USER_ID)).thenReturn(Optional.of(info));
    }
}
