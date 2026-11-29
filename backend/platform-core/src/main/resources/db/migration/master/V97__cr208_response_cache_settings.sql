-- CR-208 BIZ-307: 응답 캐시 유지 시간과 비슷한 질문 문턱을 플랫폼 설정으로 뺀다.
-- 값은 그동안 코드 상수였던 값과 같다. ON CONFLICT DO NOTHING: 운영에서 바꾼 값은 덮지 않는다.

INSERT INTO global_config (config_key, config_value, description, is_encrypted, updated_by, updated_at)
VALUES
    ('chat.response-cache-ttl-minutes', '60', '세션 없는 비스트림 대화의 응답 캐시 유지 시간(분). 바꾸면 새로 저장하는 답부터 적용 (CR-208, BIZ-307)', false, 'system', NOW()),
    ('chat.response-cache-semantic-threshold', '0.95', '응답 캐시의 비슷한 질문 문턱(질문 임베딩 코사인 유사도, 0~1). 같은 조건(자료, 연결, 모델, 앞선 대화)의 캐시끼리만 견줌 (CR-208, BIZ-307)', false, 'system', NOW())
ON CONFLICT (config_key) DO NOTHING;
