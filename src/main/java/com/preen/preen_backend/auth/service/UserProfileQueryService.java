package com.preen.preen_backend.auth.service;

import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.entity.UserPersonalInfo;
import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.crypto.AesEncryptor;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 다른 기능(예약·리뷰)이 회원의 이름·연락처·생년월일을 조회할 때 쓰는 서비스. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserProfileQueryService {

    private final UserPersonalInfoRepository personalInfos;
    private final UserRepository users;
    private final AesEncryptor aesEncryptor;

    /** 회원 한 명의 이름, 복호화한 휴대폰 번호, 생년월일. 개인정보가 없으면 비어 있다. */
    public Optional<UserProfile> findProfile(Long userId) {
        return personalInfos.findById(userId).map(info -> new UserProfile(
                info.getName(),
                info.getPhone() == null ? null : aesEncryptor.decrypt(info.getPhone()),
                info.getBirthDate()));
    }

    /** 여러 회원의 표시용 이름과 탈퇴 여부를 한 번에 조회한다. 없는 회원은 결과에 없다. */
    public Map<Long, UserDisplayInfo> findDisplayInfos(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> nameById = new HashMap<>();
        for (UserPersonalInfo info : personalInfos.findAllById(userIds)) {
            nameById.put(info.getUserId(), info.getName());
        }
        Map<Long, UserDisplayInfo> result = new HashMap<>();
        for (User user : users.findAllById(userIds)) {
            boolean withdrawn = user.getDeletedAt() != null;
            result.put(user.getId(), new UserDisplayInfo(nameById.get(user.getId()), withdrawn));
        }
        return result;
    }

    public record UserProfile(String name, String phone, LocalDate birthDate) {}

    public record UserDisplayInfo(String name, boolean withdrawn) {}
}
