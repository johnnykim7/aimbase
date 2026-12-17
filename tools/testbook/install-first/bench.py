"""설치 묶음 첫 준비(영역 46) 시험 창구.

맥에 빈 Aimbase 를 따로 기동하고 설치 스크립트(scripts/chaws-bootstrap.sh)의 단계를 HTTP 로 부르게 한다.
서버 판정 실행기(run_server.py)가 손님 주소로 이 창구를 부른다. 기동과 실행 방법은 같은 폴더 README.md 에 있다.

    POST /bench/prepare {steps}           쓰던 시험 구성을 멈추고 빈 DB 로 새 구성을 기동한 뒤 단계를 차례로 부른다.
                                          runner 는 실행기 기동이고, 비우면 모두 부른다(api-key 는 first 값)
    POST /bench/runner {op}               실행기 기동(start), 정지(stop)
    POST /bench/step {step, key}          설치 단계 하나. key 는 넣을 시험 값 이름이다(none first second oauth spaced)
    POST /bench/token {expired}           API 키를 넣은 계정 폴더에 1년 토큰 파일을 함께 둔다
    GET  /bench/state?of=<칸,칸>          만들어진 관리자, 테넌트, 키, 연결, 묶음, 파일 권한
    GET  /bench/cli?since=<ms>            그 시각 뒤 실행기가 기동한 CLI 와 그 환경의 인증 값 이름
    GET  /bench/leaks                     시험 값이 기록, 응답, DB 에 남았는지
    /as/app/...  /as/none/...             앱 키를 붙여, 또는 아무 인증 없이 시험 Aimbase 를 부른다

이 맥 밖으로는 돌지 않는다. 도커 접속이 로컬 소켓이 아니거나 시험 구성의 api 가 127.0.0.1 포트를 쥐고 있지 않으면 멈춘다.
부를 주소를 인자로 받지 않는다. Claude API 키와 1년 토큰은 기동할 때마다 만드는 가짜 값이고 응답에는 이름만 나온다.
"""
import argparse
import glob
import hashlib
import json
import os
import platform
import re
import secrets
import shutil
import subprocess
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timedelta, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(HERE)))
SCRIPT = os.path.join(ROOT, 'scripts', 'chaws-bootstrap.sh')
PROJECT = 'aimbase-install-first'
MARKER = '.aimbase-install-first'
# 도커가 망에 나눠 주는 주소 자리는 30개 남짓이라 다른 구성이 많으면 새 망이 만들어지지 않는다.
# 주소를 정한 망 하나를 만들어 두고 시험 구성이 이어 쓴다
SUBNET = '10.77.2.0/24'
API_PORT = 18902
BENCH_PORT = 18903
RUNNER = 'aimbase-agent-bp-office'
RUNNER_NAME = 'cli-runner-bp-office'
ACCOUNTS = '/home/appuser/.claude-accounts'
ACCOUNT = 'api'
STEPS = ('admin', 'tenant', 'api-key', 'connections')
ADMIN = 'platform-admin@aimbase.local'
TENANT = 'bp_office'

KEYS = {'first': 'sk-ant-api03-testbook-' + secrets.token_hex(24),
        'second': 'sk-ant-api03-testbook-' + secrets.token_hex(24),
        'oauth': 'sk-ant-oat01-testbook-' + secrets.token_hex(24),
        'spaced': 'sk-ant-api03-testbook ' + secrets.token_hex(24)}

# 실행기 안에서 java 가 기동한 CLI 의 인증 환경을 본다. 값은 해시로만 내보낸다
WATCH = r'''
import hashlib, json, os, time
NAMES = ("ANTHROPIC_API_KEY", "CLAUDE_CODE_OAUTH_TOKEN", "ANTHROPIC_AUTH_TOKEN",
         "CLAUDE_CODE_USE_BEDROCK", "CLAUDE_CODE_USE_VERTEX", "CLAUDE_CODE_USE_FOUNDRY")
seen = set()
while True:
    for pid in filter(str.isdigit, os.listdir("/proc")):
        try:
            stat = open(f"/proc/{pid}/stat").read().rsplit(")", 1)[1].split()
            key = (pid, stat[19])
            if key in seen or open(f"/proc/{stat[1]}/comm").read().strip() != "java":
                continue
            cmd = open(f"/proc/{pid}/cmdline").read().split("\0")
            if not any(os.path.basename(c).startswith("claude") for c in cmd[:2]):
                continue
            env = dict(x.split("=", 1) for x in open(f"/proc/{pid}/environ").read().split("\0") if "=" in x)
        except (OSError, IndexError, ValueError):
            continue
        if "CLAUDE_CONFIG_DIR" not in env:
            continue
        seen.add(key)
        print(json.dumps({"config_dir": env["CLAUDE_CONFIG_DIR"], "auth_env": [n for n in NAMES if n in env],
                          "hash": hashlib.sha256(env.get("ANTHROPIC_API_KEY", "").encode()).hexdigest()}), flush=True)
    time.sleep(0.02)
'''

ACCOUNT_FILES = r'''
import hashlib, json, os, sys
root, out = sys.argv[1], {}
for name in sorted(os.listdir(root)):
    d = os.path.join(root, name)
    if not os.path.isdir(d):
        continue
    got = {}
    for f in ("api-key.json", "api-key.json.new", "oauth-token.json"):
        p = os.path.join(d, f)
        if os.path.exists(p):
            got[f] = {"mode": oct(os.stat(p).st_mode & 0o777)[2:]}
            if f == "api-key.json":
                got[f]["hash"] = hashlib.sha256(json.load(open(p)).get("api_key", "").encode()).hexdigest()
    out[name] = got
print(json.dumps(out))
'''


def sha(text):
    return hashlib.sha256(text.encode()).hexdigest()


HASHES = {sha(v): k for k, v in KEYS.items()}


def key_name(digest):
    return 'none' if digest == sha('') else HASHES.get(digest, 'other')


class Bench:
    def __init__(self, base, images):
        self.base, self.images = base, images
        self.stand = ''
        self.lock = threading.RLock()
        self.said, self.cli = [], []
        self.watching = False

    @property
    def work(self):
        if not self.stand:
            raise RuntimeError('시험 구성이 없다. /bench/prepare 부터 부른다')
        return os.path.join(self.base, self.stand)

    @staticmethod
    def env():
        return {k: v for k, v in os.environ.items()
                if not k.startswith(('DOCKER_', 'COMPOSE_', 'CLAUDE_', 'ANTHROPIC_'))
                and k not in ('ACCOUNTS', 'WIDGET_ACCOUNT', 'API_KEY_ACCOUNT')}

    def guard(self, api=True):
        if platform.system() != 'Darwin':
            raise RuntimeError('맥에서만 돈다')
        host = subprocess.run(['docker', 'context', 'inspect', '--format', '{{.Endpoints.docker.Host}}'],
                              capture_output=True, text=True, env=self.env()).stdout.strip()
        if not host.startswith('unix://'):
            raise RuntimeError('도커 접속이 이 맥의 소켓이 아니다')
        if api:
            bound = self.compose('port', 'api', '8080').stdout.strip()
            if bound != f'127.0.0.1:{API_PORT}':
                raise RuntimeError(f'시험 구성의 api 가 127.0.0.1:{API_PORT} 에 없다. /bench/prepare 부터 부른다')

    def compose(self, *args, stdin=None, timeout=600):
        return subprocess.run(['docker', 'compose', *args], cwd=self.work, env=self.env(), input=stdin,
                              capture_output=True, text=True, timeout=timeout)

    def must(self, *args, **kw):
        p = self.compose(*args, **kw)
        if p.returncode:
            raise RuntimeError(f'docker compose {args[0]} 실패: {(p.stderr or p.stdout).strip()[-600:]}')
        return p.stdout

    def write(self, name, text):
        path = os.path.join(self.work, name)
        with os.fdopen(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), 'w') as f:
            f.write(text)

    def stands(self):
        return sorted(os.path.basename(os.path.dirname(p)) for p in glob.glob(os.path.join(self.base, '*', MARKER)))

    def stop_old(self):
        """앞 구성은 지우지 않고 멈추기만 한다. 포트를 비우려는 것이다. 지우는 것은 사람이 --down 으로 한다"""
        for name in self.stands():
            self.stand = name
            self.compose('stop')

    def new_folder(self):
        self.stop_old()
        self.stand = datetime.now().strftime('%Y%m%d-%H%M%S')
        os.makedirs(self.work, mode=0o700)
        self.write(MARKER, '')
        shutil.copy(os.path.join(HERE, 'compose.yml'), os.path.join(self.work, 'docker-compose.yml'))
        # 설치 스크립트가 이 폴더에서 docker compose 를 부른다. 구성 이름도 여기서 정한다
        self.write('.env', ''.join(f'{k}={v}\n' for k, v in {
            'COMPOSE_PROJECT_NAME': f'{PROJECT}-{self.stand}', **self.images, 'API_PORT': API_PORT}.items()))
        pw, jwt = secrets.token_hex(32), secrets.token_hex(32)
        self.write('db.env', f'POSTGRES_USER=platform\nPOSTGRES_PASSWORD={pw}\nPOSTGRES_DB=aimbase_master\n')
        self.write('api.env', f'MASTER_DB_USERNAME=platform\nMASTER_DB_PASSWORD={pw}\nTENANT_DB_USERNAME=platform\n'
                              f'TENANT_DB_PASSWORD={pw}\nJWT_SECRET={jwt}\n')
        self.write('rag.env', f'DB_USER=platform\nDB_PASSWORD={pw}\n')
        with open(SCRIPT, encoding='utf-8') as f:
            script = f.read()
        fixed = script.replace('API="http://127.0.0.1:8280/api/v1"', f'API="http://127.0.0.1:{API_PORT}/api/v1"')
        if fixed == script or len(re.findall(r'^API=', fixed, re.M)) != 1:
            raise RuntimeError('설치 스크립트의 api 주소 줄이 바뀌었다. 시험 구성 주소로 바꾸지 못해 멈춘다')
        self.write('chaws-bootstrap.sh', fixed)

    def network(self):
        def docker(*args):
            return subprocess.run(['docker', 'network', *args], env=self.env(), capture_output=True, text=True)
        if docker('inspect', PROJECT).returncode:
            p = docker('create', '--subnet', SUBNET, PROJECT)
            if p.returncode:
                raise RuntimeError(f'시험 망을 만들지 못했다: {p.stderr.strip()}')

    def prepare(self, body):
        self.guard(api=False)
        self.new_folder()
        self.network()
        self.said, self.cli = [], []
        self.must('--profile', 'init', 'run', '--rm', 'init')
        self.must('up', '-d', '--wait', '--wait-timeout', '540', 'db', 'redis', 'api', 'rag-pipeline')
        codes = {}
        for name in body.get('steps') or ('admin', 'tenant', 'runner', 'api-key', 'connections'):
            if name == 'runner':
                self.runner({'op': 'start'})
            else:
                codes[name] = self.step({'step': name, 'key': 'first' if name == 'api-key' else 'none'})['code']
        return {'codes': codes}

    def runner(self, body):
        self.guard()
        if body.get('op') == 'stop':
            self.must('stop', RUNNER)
            return {'running': False}
        since = datetime.now(timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')
        self.must('up', '-d', '--wait', '--wait-timeout', '300', RUNNER)
        if not self.watching:
            self.watching = True
            threading.Thread(target=self.watch, daemon=True).start()
        end = time.time() + 120
        while time.time() < end:
            if RUNNER_NAME in self.compose('logs', '--no-log-prefix', '--since', since, 'api').stdout:
                return {'running': True}
            time.sleep(1)
        raise RuntimeError('실행기가 api 에 등록되지 않았다')

    def watch(self):
        while True:
            p = subprocess.Popen(['docker', 'compose', 'exec', '-T', RUNNER, 'python3', '-u', '-c', WATCH],
                                 cwd=self.work, env=self.env(), text=True,
                                 stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
            for line in p.stdout:
                got = json.loads(line)
                self.cli.append({'at': int(time.time() * 1000), 'config_dir': got['config_dir'],
                                 'auth_env': got['auth_env'], 'key': key_name(got['hash'])})
            p.wait()
            time.sleep(1)

    def step(self, body):
        step, key = body.get('step'), body.get('key') or 'none'
        if step not in STEPS:
            raise ValueError(f'단계는 {", ".join(STEPS)}')
        self.guard()
        env = self.env()
        if key != 'none':
            env['CLAUDE_API_KEY'] = KEYS[key]
        p = subprocess.run(['bash', 'chaws-bootstrap.sh', step, 'bp-office'], cwd=self.work, env=env,
                           stdin=subprocess.DEVNULL, capture_output=True, text=True, timeout=500)
        raw = p.stdout + p.stderr
        self.said.append(raw)
        return {'step': step, 'code': p.returncode, 'text': raw.strip()}

    def token(self, body):
        self.guard()
        now = datetime.now(timezone.utc)
        until = now + timedelta(days=-1 if body.get('expired') else 30)
        text = json.dumps({'token': KEYS['oauth'], 'issued_at': (now - timedelta(days=2)).isoformat(timespec='seconds'),
                           'expires_at': until.isoformat(timespec='seconds')})
        self.must('exec', '-T', RUNNER, 'sh', '-c', f'umask 077; cat > {ACCOUNTS}/{ACCOUNT}/oauth-token.json', stdin=text)
        return {'account': ACCOUNT, 'expired': bool(body.get('expired'))}

    def sql(self, db, query):
        out = self.must('exec', '-T', 'db', 'psql', '-U', 'platform', '-d', db, '-X', '-tAq', '-v', 'ON_ERROR_STOP=1',
                        '-c', f"select coalesce(json_agg(t), '[]') from ({query}) t")
        return json.loads(out)

    def files(self):
        out = {}
        for name in ('secrets/admin-password', f'secrets/{TENANT}-admin-password', 'secrets/bp-office-api-key',
                     'agent-bp-office.env'):
            path = os.path.join(self.work, name)
            if os.path.exists(path):
                with open(path, encoding='utf-8') as f:
                    text = f.read()
                out[name] = {'mode': oct(os.stat(path).st_mode & 0o777)[2:], 'empty': not text.strip(), 'hash': sha(text)}
                if name.endswith('.env'):
                    out[name]['names'] = sorted(x.split('=', 1)[0] for x in text.splitlines() if re.match(r'\w+=.+', x))
        return out

    def state(self, query):
        self.guard()
        of = ','.join(query.get('of') or []).split(',')
        tenants = self.sql('aimbase_master', 'select id, status from tenants order by id')
        made, db, files = any(t['id'] == TENANT for t in tenants), f'aimbase_{TENANT}', self.files()
        keys = self.sql('aimbase_master', 'select id, name, key_hash, is_active from api_keys order by id')
        connections = self.sql(db, "select id, adapter, config->>'agent_name' as runner, config->>'config_dir' as account "
                                   'from connections order by id') if made else []
        config = self.sql(db, 'select id, md5(config::text) as h from connections order by id') if made else []
        groups = self.sql(db, 'select id, strategy, members from connection_groups order by id') if made else []
        accounts = {}
        p = self.compose('exec', '-T', RUNNER, 'python3', '-c', ACCOUNT_FILES, ACCOUNTS)
        if p.returncode == 0:
            accounts = json.loads(p.stdout)
            for got in accounts.values():
                if 'api-key.json' in got:
                    got['api-key.json']['key'] = key_name(got['api-key.json'].pop('hash'))
        admins = self.sql('aimbase_master', 'select email, role, is_active from tenant_admins order by email')
        cli = self.sql('aimbase_master',
                       "select config_value as v from global_config where config_key = 'llm.anthropic-cli.enabled-tenants'")
        # 두 번 불러도 같은지 견주는 값. 키 파일 내용, 키 행, 연결 설정, 묶음이 든다
        digest = sha(json.dumps([tenants, admins, cli, keys, config, groups, accounts,
                                 {k: v['hash'] for k, v in files.items()}], sort_keys=True))
        for f in files.values():
            f.pop('hash')
        got = {'admins': admins, 'tenants': tenants, 'cli_tenants': (cli[0]['v'] if cli else '').replace(' ', '').split(','),
               'api_keys': len(keys), 'connections': connections,
               'groups': [{'id': g['id'], 'strategy': g['strategy'],
                           'members': [m['connection_id'] for m in g['members']]} for g in groups],
               'accounts': accounts, 'files': files, 'admin_login': self.admin_login(), 'digest': digest}
        return {k: v for k, v in got.items() if of == [''] or k in of}

    def admin_login(self):
        try:
            with open(os.path.join(self.work, 'secrets/admin-password'), encoding='utf-8') as f:
                body = {'email': ADMIN, 'password': f.read().strip()}
        except OSError:
            return None
        return self.http('POST', '/api/v1/auth/login', json.dumps(body).encode(), {'Content-Type': 'application/json'})[0]

    def cli_seen(self, query):
        since = int((query.get('since') or ['0'])[0])
        return {'cli': [c for c in self.cli if c['at'] >= since]}

    def leaks(self, _):
        self.guard()
        texts = {'설치 단계 출력과 응답': '\n'.join(self.said),
                 'api 기록': self.compose('logs', '--no-log-prefix', 'api').stdout,
                 '실행기 기록': self.compose('logs', '--no-log-prefix', RUNNER).stdout}
        for db in ('aimbase_master', f'aimbase_{TENANT}'):
            texts[f'DB {db}'] = self.must('exec', '-T', 'db', 'pg_dump', '-U', 'platform', '--data-only', db)
        return {'searched': {k: len(v) for k, v in texts.items()},
                'found': sorted(k for k, v in texts.items() if any(x in v for x in KEYS.values()))}

    @staticmethod
    def http(method, path, body=None, headers=None):
        req = urllib.request.Request(f'http://127.0.0.1:{API_PORT}{path}', data=body, method=method, headers=headers or {})
        try:
            with urllib.request.urlopen(req, timeout=590) as res:
                return res.status, res.read(), res.headers.get('Content-Type') or ''
        except urllib.error.HTTPError as e:
            return e.code, e.read(), e.headers.get('Content-Type') or ''

    def proxy(self, who, method, path, body, content_type):
        headers = {'Accept': 'application/json', 'X-Tenant-Id': TENANT}
        if content_type:
            headers['Content-Type'] = content_type
        if who == 'app':
            with open(os.path.join(self.work, 'secrets/bp-office-api-key'), encoding='utf-8') as f:
                headers['X-API-Key'] = f.read().strip()
        status, raw, kind = self.http(method, path, body, headers)
        self.said.append(raw.decode('utf-8', 'replace'))
        return status, raw, kind

    def hide_secrets(self, raw):
        """응답에 비밀값이 실리면 이름으로 바꾼다. 판정 근거가 FlowGuard 에 남기 때문이다"""
        text = raw.decode('utf-8', 'replace')
        hidden = {v: f'<{k}>' for k, v in KEYS.items()}
        for name in ('secrets/admin-password', f'secrets/{TENANT}-admin-password', 'secrets/bp-office-api-key',
                     'agent-bp-office.env', 'db.env', 'api.env') if self.stand else ():
            try:
                with open(os.path.join(self.work, name), encoding='utf-8') as f:
                    lines = f.read().splitlines()
            except OSError:
                continue
            for line in lines:
                value = line.split('=', 1)[1] if name.endswith('.env') and '=' in line else line
                if len(value) >= 16:
                    hidden[value] = '<비밀값>'
        for value, label in hidden.items():
            text = text.replace(value, label)
        return text.encode()


def handler(bench):
    gets = {'/bench/state': bench.state, '/bench/cli': bench.cli_seen, '/bench/leaks': bench.leaks}
    posts = {'/bench/prepare': bench.prepare, '/bench/runner': bench.runner, '/bench/step': bench.step,
             '/bench/token': bench.token}

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *_):
            pass

        def reply(self, status, raw, kind='application/json'):
            raw = bench.hide_secrets(raw)
            self.send_response(status)
            self.send_header('Content-Type', kind or 'application/json')
            self.send_header('Content-Length', str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)

        def serve(self):
            url = urllib.parse.urlparse(self.path)
            body = self.rfile.read(int(self.headers.get('Content-Length') or 0)) or None
            who = re.match(r'/as/(app|none)(/api/v1/.*)$', self.path)
            try:
                if who:
                    return self.reply(*bench.proxy(who.group(1), self.command, who.group(2), body,
                                                   self.headers.get('Content-Type') if body else None))
                todo = (gets if self.command == 'GET' else posts if self.command == 'POST' else {}).get(url.path)
                if not todo:
                    return self.reply(404, b'{"error": "no such path"}')
                at = int(time.time() * 1000)
                with bench.lock:
                    got = todo(urllib.parse.parse_qs(url.query) if self.command == 'GET' else json.loads(body or b'{}'))
                self.reply(200, json.dumps({'data': {**got, 'at': at}}, ensure_ascii=False).encode())
            except Exception as e:  # 시험 창구의 실패는 판정과 갈리게 5xx 로 낸다
                self.reply(500, json.dumps({'error': f'{type(e).__name__}: {e}'}, ensure_ascii=False).encode())

        do_GET = do_POST = do_PUT = do_DELETE = serve

    return Handler


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--work', default=os.path.expanduser('~/.cache/aimbase-install-first'), help='시험 구성 작업 폴더')
    ap.add_argument('--api-image', default='aimbase-install-first/api:dev')
    ap.add_argument('--agent-image', default='aimbase-install-first/agent:dev')
    ap.add_argument('--rag-image', default='aimbase-install-first/rag:dev')
    ap.add_argument('--down', action='store_true', help='이 도구가 만든 시험 구성, 볼륨, 작업 폴더를 모두 지우고 끝낸다')
    a = ap.parse_args()
    bench = Bench(os.path.abspath(a.work), {'IMAGE_API': a.api_image, 'IMAGE_AGENT': a.agent_image, 'IMAGE_RAG': a.rag_image})
    if a.down:
        bench.guard(api=False)
        for name in bench.stands():
            bench.stand = name
            bench.must('--profile', 'init', 'down', '-v', '--remove-orphans')
            shutil.rmtree(bench.work)
            print(f'{name} 을 지웠습니다')
        subprocess.run(['docker', 'network', 'rm', PROJECT], env=bench.env(), capture_output=True)
        return
    print(f'시험 창구 http://127.0.0.1:{BENCH_PORT}  시험 Aimbase http://127.0.0.1:{API_PORT}', flush=True)
    ThreadingHTTPServer(('127.0.0.1', BENCH_PORT), handler(bench)).serve_forever()


if __name__ == '__main__':
    main()
