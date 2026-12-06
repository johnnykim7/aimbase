-- CR-230: 위젯 화면 조작의 결과 기다림과 화면 상태 크기. 서버가 범위 밖 값은 범위 끝으로 맞춘다.
-- ON CONFLICT DO NOTHING: 운영에서 바꾼 값은 덮지 않는다.

INSERT INTO global_config (config_key, config_value, description, is_encrypted, updated_by, updated_at)
VALUES
    ('chat.screen-action-timeout-seconds', '15', '위젯이 화면 조작 하나의 결과를 보내기까지 기다리는 최대 초. 5 ~ 25 (CR-230, BIZ-333)', false, 'system', NOW()),
    ('chat.screen-read-max-items', '300', '화면 상태 하나에 싣는 요소 최대 개수. 50 ~ 1000 (CR-230, BIZ-335)', false, 'system', NOW())
ON CONFLICT DO NOTHING;
