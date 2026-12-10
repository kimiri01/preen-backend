-- 관리자 사업자 심사: 반려 사유와 심사 시각을 저장한다. 둘 다 NULL 허용이라 기존 데이터·코드에 영향 없음.
ALTER TABLE host_businesses
    ADD COLUMN reject_reason VARCHAR(500) NULL COMMENT '반려 사유 (REJECTED일 때만)',
    ADD COLUMN reviewed_at   DATETIME(6)  NULL COMMENT '관리자가 승인·반려한 시각';
