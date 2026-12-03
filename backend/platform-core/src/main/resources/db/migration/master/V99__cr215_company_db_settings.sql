-- CR-215 BIZ-317, BIZ-318: 회사 시스템 DB 연결 시험과 company_db_query 의 시한과 상한을 플랫폼 설정으로 둔다.
-- ON CONFLICT DO NOTHING: 운영에서 바꾼 값은 덮지 않는다.

INSERT INTO global_config (config_key, config_value, description, is_encrypted, updated_by, updated_at)
VALUES
    ('company-db.connect-timeout-seconds', '5', '회사 시스템 DB 접속 시한(초). 연결 시험과 company_db_query 가 함께 쓴다 (CR-215, BIZ-317)', false, 'system', NOW()),
    ('company-db.query-timeout-seconds', '30', 'company_db_query 한 문장과 연결 시험 조회의 시한(초) (CR-215, BIZ-318)', false, 'system', NOW()),
    ('company-db.max-rows', '500', 'company_db_query 가 돌려주는 최대 행 수. 넘으면 잘라 truncated 로 알린다 (CR-215, BIZ-318)', false, 'system', NOW()),
    ('company-db.max-listed-write-privileges', '20', '연결 시험 응답 write_privileges 에 싣는 쓰기 권한 최대 수. 전체 수는 write_privilege_count (CR-215, BIZ-317)', false, 'system', NOW())
ON CONFLICT (config_key) DO NOTHING;
