-- CR-245: 끈 회사 시스템 연결은 설정과 비밀번호를 그대로 두고 조회와 시험만 막는다. 기존 연결은 켜짐으로 둔다
ALTER TABLE connections ADD COLUMN IF NOT EXISTS enabled BOOLEAN NOT NULL DEFAULT TRUE;
