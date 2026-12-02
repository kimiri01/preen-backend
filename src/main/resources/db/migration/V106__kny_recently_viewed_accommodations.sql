-- [kny] 로그인 회원별 "최근 본 숙소" 기록 (🟢 추가: 새 테이블)
-- 회원 1명 × 숙소 1개당 한 줄. 같은 숙소를 다시 보면 viewed_at만 새 시각으로 바뀐다.
-- 회원마다 최근 10개만 남기고 오래된 기록은 서버가 지운다.
CREATE TABLE recently_viewed_accommodations (
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    user_id          BIGINT      NOT NULL,
    accommodation_id BIGINT      NOT NULL,
    viewed_at        DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_recently_viewed_user_accommodation UNIQUE (user_id, accommodation_id),
    KEY idx_recently_viewed_user_viewed_at (user_id, viewed_at),
    KEY idx_recently_viewed_accommodation (accommodation_id),
    CONSTRAINT fk_recently_viewed_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_recently_viewed_accommodation FOREIGN KEY (accommodation_id) REFERENCES accommodations (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
