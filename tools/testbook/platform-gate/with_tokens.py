"""플랫폼 창구와 소비앱 관리 창구 권한 시험(IT-39-016)의 로그인 토큰과 회사 API 키를 만들어 명령을 돌린다.

    python3 tools/testbook/platform-gate/with_tokens.py -- python3 "$JT/run_server.py" --run 3차 --id IT-39-016

맥에서 기동한 Aimbase(127.0.0.1)와 맥 PostgreSQL 에만 쓴다. 다른 주소는 받지 않는다.
시험 계정 둘(플랫폼 최고 관리자, 역할 번호가 super_admin 인 회사 사용자)의 비밀번호는 부를 때마다 새로 만들고,
명령이 끝나면 두 계정과 회사 API 키를 쓰지 못하게 바꾼다. 값은 환경변수로만 넘기고 출력하지 않는다.

    TESTBOOK_PLATFORM_AUTH      플랫폼 최고 관리자 로그인 토큰
    TESTBOOK_COMPANY_USER_AUTH  역할 번호가 super_admin 인 회사 사용자 로그인 토큰
    TESTBOOK_IMPERSONATE_AUTH   플랫폼 최고 관리자가 그 회사로 받은 대리 토큰
    TESTBOOK_COMPANY_API_KEY    그 회사의 API 키
"""
import argparse
import json
import os
import secrets
import subprocess
import sys
import urllib.request

TENANT, TENANT_DB, MASTER_DB = 'tenant_dev', 'aimbase_tenant_dev', 'aimbase_master'
ADMIN, USER, USER_ID = 'testbook-gate@platform.local', 'testbook-gate@dev.local', 'testbook-gate'


def sql(db, text):
    p = subprocess.run(['psql', '-X', '-tAq', '-v', 'ON_ERROR_STOP=1', '-U', 'platform', '-h', 'localhost', '-p', '5432', '-d', db],
                       input=text, capture_output=True, text=True)
    if p.returncode:
        raise SystemExit(f'{db} 에 시험 계정을 준비하지 못했습니다: {p.stderr.strip()[:300]}')
    return p.stdout.strip()


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--port', type=int, default=18904, help='맥에서 기동한 Aimbase 포트')
    ap.add_argument('command', nargs=argparse.REMAINDER)
    a = ap.parse_args()
    command = a.command[1:] if a.command[:1] == ['--'] else a.command
    if not command:
        ap.error('-- 뒤에 돌릴 명령을 적는다')
    base = f'http://127.0.0.1:{a.port}'

    def call(method, path, body=None, headers=None):
        req = urllib.request.Request(base + path, method=method, data=None if body is None else json.dumps(body).encode(),
                                     headers={'Content-Type': 'application/json', **(headers or {})})
        with urllib.request.urlopen(req, timeout=30) as res:
            raw = res.read()
        return json.loads(raw)['data'] if raw else None

    def login(email, password, headers=None):
        return 'Bearer ' + call('POST', '/api/v1/auth/login', {'email': email, 'password': password}, headers)['access_token']

    password = secrets.token_hex(16)
    hashed = sql(MASTER_DB, f"select crypt('{password}', gen_salt('bf', 10))")
    key = admin = None
    try:
        sql(MASTER_DB, f"insert into tenant_admins (email, password_hash, display_name, role) values ('{ADMIN}', '{hashed}', "
                       f"'testbook', 'super_admin') on conflict (email) do update set password_hash = excluded.password_hash, is_active = true")
        sql(TENANT_DB, f"insert into users (id, email, name, role_id, is_active, password_hash, created_at) values ('{USER_ID}', "
                       f"'{USER}', 'testbook', 'super_admin', true, '{hashed}', now()) "
                       f"on conflict (id) do update set password_hash = excluded.password_hash, role_id = excluded.role_id, is_active = true")
        admin = {'Authorization': login(ADMIN, password)}
        user = login(USER, password, {'X-Tenant-Id': TENANT})
        imp = call('POST', f'/api/v1/platform/tenants/{TENANT}/impersonate', {}, admin)
        key = call('POST', '/api/v1/platform/api-keys', {'name': 'testbook-gate', 'domainApp': 'testbook', 'tenantId': TENANT}, admin)
        env = dict(os.environ, TESTBOOK_API_WES=base, TESTBOOK_PLATFORM_AUTH=admin['Authorization'],
                   TESTBOOK_COMPANY_USER_AUTH=user, TESTBOOK_IMPERSONATE_AUTH='Bearer ' + imp['access_token'],
                   TESTBOOK_COMPANY_API_KEY=key['apiKey'])
        code = subprocess.run(command, env=env).returncode
    finally:
        if key:
            call('DELETE', f"/api/v1/platform/api-keys/{key['id']}", headers=admin)
        sql(MASTER_DB, f"update tenant_admins set is_active = false where email = '{ADMIN}'")
        sql(TENANT_DB, f"update users set is_active = false where id = '{USER_ID}'")
    sys.exit(code)


if __name__ == '__main__':
    main()
