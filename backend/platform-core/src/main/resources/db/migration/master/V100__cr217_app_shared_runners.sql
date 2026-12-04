-- CR-217 BIZ-324: 소비앱 공용 실행기 지정. 그 소비앱 테넌트의 CLI 연결이 자기 테넌트에 없는 agent_name 을 쓰면
-- host 테넌트에 등록된 이 실행기로 간다. 실행기 키는 연결 config 의 비밀값과 같이 평문이고 어떤 응답에도 싣지 않는다.
CREATE TABLE IF NOT EXISTS app_shared_runners (
    domain_app      VARCHAR(50)  NOT NULL,
    agent_name      VARCHAR(200) NOT NULL,
    host_tenant_id  VARCHAR(100) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    runner_api_key  TEXT         NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    PRIMARY KEY (domain_app, agent_name)
);

INSERT INTO global_config (config_key, config_value, description, is_encrypted, updated_by, updated_at)
VALUES
    ('cli.shared-runner.mcp-token-ttl-hours', '24', '공용 실행기의 CLI 가 Aimbase 도구를 부를 때 쓰는 도구 토큰 기한(시간) (CR-217, BIZ-324)', false, 'system', NOW())
ON CONFLICT (config_key) DO NOTHING;
