package com.preen.preen_backend.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.entity.UserPersonalInfo;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.auth.service.UserProfileQueryService.UserDisplayInfo;
import com.preen.preen_backend.auth.service.UserProfileQueryService.UserProfile;
import com.preen.preen_backend.common.crypto.AesEncryptor;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** 회원 프로필 조회(UserProfileQueryService) 단위 테스트 */
class UserProfileQueryServiceTest {

    private final UserPersonalInfoRepository personalInfos = mock(UserPersonalInfoRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final AesEncryptor aesEncryptor = mock(AesEncryptor.class);
    private final UserProfileQueryService service = new UserProfileQueryService(personalInfos, users, aesEncryptor);

    @Test
    @DisplayName("휴대폰 번호는 복호화해서 돌려준다")
    void findProfileDecryptsPhone() {
        UserPersonalInfo info = UserPersonalInfo.create(1L, "홍길동", "enc-mail", "hash", LocalDate.of(2000, 1, 1));
        info.updateProfile("홍길동", "enc-phone", "phone-hash");
        when(personalInfos.findById(1L)).thenReturn(Optional.of(info));
        when(aesEncryptor.decrypt("enc-phone")).thenReturn("010-1234-5678");

        UserProfile profile = service.findProfile(1L).orElseThrow();

        assertEquals("홍길동", profile.name());
        assertEquals("010-1234-5678", profile.phone());
        assertEquals(LocalDate.of(2000, 1, 1), profile.birthDate());
    }

    @Test
    @DisplayName("이름과 탈퇴 여부를 한 번에 조회한다")
    void findDisplayInfos() {
        when(personalInfos.findAllById(List.of(1L, 2L))).thenReturn(List.of(
                UserPersonalInfo.create(1L, "홍길동", "e", "h", null)));
        User active = user(1L, null);
        User withdrawn = user(2L, Instant.now());
        when(users.findAllById(List.of(1L, 2L))).thenReturn(List.of(active, withdrawn));

        Map<Long, UserDisplayInfo> result = service.findDisplayInfos(List.of(1L, 2L));

        assertEquals("홍길동", result.get(1L).name());
        assertFalse(result.get(1L).withdrawn());
        assertTrue(result.get(2L).withdrawn());
    }

    @Test
    @DisplayName("빈 목록이면 DB를 조회하지 않는다")
    void emptyIds() {
        assertTrue(service.findDisplayInfos(List.of()).isEmpty());
        verifyNoInteractions(personalInfos, users);
    }

    private static User user(Long id, Instant deletedAt) {
        User user = User.guest();
        ReflectionTestUtils.setField(user, "id", id);
        ReflectionTestUtils.setField(user, "deletedAt", deletedAt);
        return user;
    }
}
