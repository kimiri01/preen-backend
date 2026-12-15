-- 회원 문의 작성 테이블 추가
-- 기능명세: 69번 문의 작성 (게스트)
-- POST /api/inquiries

CREATE TABLE inquiries (
                           id         BIGINT       NOT NULL AUTO_INCREMENT,
                           user_id    BIGINT       NOT NULL,
                           name       VARCHAR(100) NOT NULL,
                           email      VARCHAR(512) NOT NULL COMMENT '암호화 저장',
                           title      VARCHAR(200) NOT NULL,
                           content    TEXT         NOT NULL,
                           status     VARCHAR(20)  NOT NULL DEFAULT 'PENDING'
                               COMMENT 'PENDING, ANSWERED',
                           created_at DATETIME(6)  NOT NULL,
                           updated_at DATETIME(6)  NOT NULL,
                           PRIMARY KEY (id),
                           KEY idx_inquiries_user (user_id),
                           CONSTRAINT fk_inquiries_user
                               FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
