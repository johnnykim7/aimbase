-- CR-259: 음성 합성 소리를 만드는 대로 보내기 런타임 설정.
-- ON CONFLICT DO NOTHING: 운영에서 바꾼 값은 덮지 않는다.

INSERT INTO global_config (config_key, config_value, description, is_encrypted, updated_by, updated_at)
VALUES
    ('widget.tts.stream-enabled', 'false', '위젯이 읽는 소리를 만드는 대로 받을지. false 면 한 조각을 다 만든 뒤 받는다 (CR-259, BIZ-389)', false, 'system', NOW()),
    ('tts.stream-stall-seconds', '10', '소리를 보내는 도중 다음 소리를 기다리는 초. 넘으면 끊는다 (CR-259, BIZ-389)', false, 'system', NOW())
ON CONFLICT (config_key) DO NOTHING;
