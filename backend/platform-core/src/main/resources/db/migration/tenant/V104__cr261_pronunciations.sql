-- CR-261: 음성 합성이 표기(3PL)를 만나면 발음(쓰리피엘)으로 읽는다. 회사마다 관리자가 발음 사전 화면에서 등록한다
CREATE TABLE IF NOT EXISTS pronunciations (
    id UUID PRIMARY KEY,
    term VARCHAR(50) NOT NULL,
    spoken VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_pronunciations_term ON pronunciations (LOWER(term));
