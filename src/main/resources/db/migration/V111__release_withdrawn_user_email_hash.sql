-- 이미 탈퇴한 회원도 같은 이메일로 다시 가입할 수 있도록 가입 확인용 이메일 해시를 비운다.
-- (데이터만 바꿈. 테이블 구조 변경 없음. email_hash는 NULL 허용 컬럼이고 UNIQUE에 NULL은 여러 개 들어갈 수 있다)
UPDATE user_personal_info p
    JOIN users u ON u.id = p.user_id
SET p.email_hash = NULL
WHERE u.status = 'WITHDRAWN';
