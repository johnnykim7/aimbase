-- CR-208 BIZ-307: 응답 캐시가 모델에 가는 입력 전부를 열쇠로 쓰고 출처를 답과 함께 둔다.
-- scope_key 는 질문 글을 뺀 입력의 해시다. 비슷한 질문 찾기는 이 값이 같은 행끼리만 견준다.
-- 기존 행은 scope_key 가 비어 비슷한 질문 찾기에 걸리지 않고, cache_key 도 새 열쇠와 맞지 않는다.
-- 유지 시간이 지나면 매시 30분 정리 작업이 지우므로 여기서 지우지 않는다.

ALTER TABLE response_cache ADD COLUMN IF NOT EXISTS scope_key VARCHAR(64);
ALTER TABLE response_cache ADD COLUMN IF NOT EXISTS citations JSONB;
ALTER TABLE response_cache ADD COLUMN IF NOT EXISTS rag_used BOOLEAN NOT NULL DEFAULT false;

CREATE INDEX IF NOT EXISTS idx_response_cache_scope ON response_cache (scope_key);
