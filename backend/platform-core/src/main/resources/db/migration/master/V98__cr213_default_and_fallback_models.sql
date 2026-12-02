-- CR-213 BIZ-312: 2026-11-30 에 종료된 기본 모델을 바꾸고, 코드 상수였던 예비 모델을 플랫폼 설정으로 뺀다.
-- 사람이 다른 모델로 바꾼 곳은 덮지 않는다.

UPDATE global_config
SET config_value = 'anthropic/claude-sonnet-5-5', updated_by = 'system', updated_at = NOW()
WHERE config_key = 'llm.default-model'
  AND config_value = 'anthropic/claude-sonnet-4-5';

INSERT INTO global_config (config_key, config_value, description, is_encrypted, updated_by, updated_at)
VALUES
    ('llm.fallback-models', 'anthropic/claude-haiku-4-5-20251001', '기본 모델 호출이 실패했을 때 차례로 부를 예비 모델(쉼표로 나눔). 비우면 기본 모델만 다시 부름 (CR-213, BIZ-312)', false, 'system', NOW())
ON CONFLICT (config_key) DO NOTHING;
