package com.preen.preen_backend.auth.entity;

import com.preen.preen_backend.common.entity.BaseTimeEntity;
import com.preen.preen_backend.common.security.UserRole;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

// 회원의 식별자, 권한과 계정 상태를 관리합니다.
@Getter
@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    // 활성 상태이고 삭제되지 않은 계정만 인증에 사용합니다.
    public boolean isActive() {
        return "ACTIVE".equals(status) && deletedAt == null;
    }

    // 일반 회원 권한과 활성 상태로 신규 회원을 생성합니다.
    public static User guest() {
        User user = new User();
        user.role = UserRole.GUEST;
        user.status = "ACTIVE";
        return user;
    }

    // USER-002: 회원 탈퇴 상태와 탈퇴 시각을 기록합니다.
    public void withdraw(Instant withdrawnAt) {
        this.status = "WITHDRAWN";
        this.deletedAt = withdrawnAt;
    }

    // 사업자 등록을 마친 일반 회원을 호스트로 바꿉니다. 관리자(ADMIN)는 그대로 둡니다.
    public void promoteToHost() {
        if (role == UserRole.GUEST) {
            role = UserRole.HOST;
        }
    }
}
