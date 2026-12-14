package com.preen.preen_backend.auth.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import lombok.*;

// 회원의 이름, 암호화 이메일과 생년월일을 저장합니다.
@Getter
@Entity
@Table(name = "user_personal_info")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserPersonalInfo {
    @Id @Column(name = "user_id")
    private Long userId;

    @Column(length = 100)
    private String name;

    @Column(length = 1024)
    private String email;

    @Column(name = "email_hash", columnDefinition = "char(64)")
    private String emailHash;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    // [kny] 마이페이지 계정 관리: V1에 이미 있는 휴대전화 칸(암호화 저장)을 연결합니다.
    @Column(length = 512)
    private String phone;

    @Column(name = "phone_hash", columnDefinition = "char(64)")
    private String phoneHash;

    // 암호화 이메일과 조회용 해시를 회원 개인정보에 함께 기록합니다.
    public static UserPersonalInfo create(Long userId, String name, String encryptedEmail,
            String emailHash, LocalDate birthDate) {
        UserPersonalInfo info = new UserPersonalInfo();
        info.userId = userId;
        info.name = name;
        info.email = encryptedEmail;
        info.emailHash = emailHash;
        info.birthDate = birthDate;
        return info;
    }

    // [kny] 마이페이지 "내 정보 저장": 이름과 휴대전화(암호문·조회용 해시)를 바꿉니다. 이메일은 바꾸지 않습니다.
    public void updateProfile(String name, String encryptedPhone, String phoneHash) {
        this.name = name;
        this.phone = encryptedPhone;
        this.phoneHash = phoneHash;
    }

    // 탈퇴한 회원의 이메일로 다시 가입할 수 있도록 가입 확인용 해시를 비웁니다.
    public void releaseEmail() {
        this.emailHash = null;
    }
}
