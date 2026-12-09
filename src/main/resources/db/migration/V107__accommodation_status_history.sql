-- 숙소 판매 상태 변경 이력 (🟢 추가: 새 테이블)
-- 호스트(검수 요청·숨김·다시 공개)와 관리자(승인·반려·정지·정지 해제)가 상태를 바꿀 때마다 한 줄씩 남긴다.
-- 반려·정지 사유는 reason에 저장하고, 호스트 화면에는 가장 최근 사유를 보여 준다.
CREATE TABLE accommodation_status_history (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    accommodation_id BIGINT       NOT NULL,
    changed_by       BIGINT       NULL COMMENT 'NULL이면 시스템',
    previous_status  VARCHAR(20)  NULL,
    new_status       VARCHAR(20)  NOT NULL,
    reason           VARCHAR(500) NULL COMMENT '반려·정지 사유',
    created_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_accommodation_status_history_accommodation (accommodation_id, id),
    CONSTRAINT fk_accommodation_status_history_accommodation FOREIGN KEY (accommodation_id) REFERENCES accommodations (id),
    CONSTRAINT fk_accommodation_status_history_user FOREIGN KEY (changed_by) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
