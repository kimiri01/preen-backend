-- 앱 승인 로그인(Passwordless) 등록 상태 (🟢 추가: DEFAULT 있는 컬럼)
-- NONE: 사용 안 함, PENDING: 비밀번호 확인 후 QR 발급(스캔 여부 모름), COMPLETED: 비밀번호 난수화까지 완료
-- X1280에 등록됐는데 PENDING이면 완료 처리(/complete)가 빠진 것으로 보고, 설정 화면이나 비밀번호 로그인에서 마저 처리한다.
ALTER TABLE user_credentials
    ADD COLUMN passwordless_status VARCHAR(20) NOT NULL DEFAULT 'NONE' COMMENT 'NONE, PENDING, COMPLETED';
