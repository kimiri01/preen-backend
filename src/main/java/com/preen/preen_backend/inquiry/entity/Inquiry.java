package com.preen.preen_backend.inquiry.entity;

import com.preen.preen_backend.common.crypto.EncryptedStringConverter;
import com.preen.preen_backend.common.entity.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 회원이 작성한 문의 정보를 관리합니다. */
@Getter
@Entity
@Table(name = "inquiries")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Inquiry extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 100)
    private String name;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(nullable = false, length = 512)
    private String email;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private InquiryStatus status;

    public enum InquiryStatus {
        PENDING,
        ANSWERED
    }

    private Inquiry(
            Long userId,
            String name,
            String email,
            String title,
            String content
    ) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.title = title;
        this.content = content;
        this.status = InquiryStatus.PENDING;
    }

    /** 새로운 문의를 답변 대기 상태로 생성합니다. */
    public static Inquiry create(
            Long userId,
            String name,
            String email,
            String title,
            String content
    ) {
        return new Inquiry(userId, name, email, title, content);
    }
}
