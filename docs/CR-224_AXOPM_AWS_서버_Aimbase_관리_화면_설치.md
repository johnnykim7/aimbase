# CR-224: AXOPM AWS 서버 Aimbase 관리 화면 설치

- 발번: 2026-12-05
- 요청: axopm-v5 CR-181 창(AWS 상용 이전)
- 규모: 소. 배포 틀(deploy/release.sh)에 관리 화면 대상 하나를 더하고 AXOPM api compose 에 전달 머리글 설정 한 줄을 넣는다. 새 API, 화면, 테이블 없음
- 상태: 완료 보고(완료 승인 대기)
- 변경 이력 등록: CR_변경_이력.md (2026-12-05)
- 결정: 2026-12-05 10:22:24 사용자 「1」(CR-181 창). AWS Aimbase 접속 주소를 aimbase.axopm.com 으로 만들고 사무실 IP(110.11.139.2)에서만 연다
- 화면 컨셉: 묻지 않음. 기존 관리 화면을 그대로 설치하고 화면 설계를 바꾸지 않는다(CR-181 창 지시 2026-12-05 10:24)
- 원본 요구사항: [origins/원본_요구사항_CR224_AXOPM_관리화면_20261205.md](origins/원본_요구사항_CR224_AXOPM_관리화면_20261205.md)

## 1. 요청

CR-221 은 AWS(13.125.153.225) /opt/axopm/aimbase 에 api, rag-pipeline, aimbase-agent 만 설치했다. 관리 화면을 밖에 열지 않는다는 판단이었다. 사용자가 사무실 IP 에서만 여는 조건으로 관리 화면을 두기로 정해, 이 CR 은 관리 화면을 배포 틀에 더하고 main 병합 판으로 /opt/axopm/aimbase/frontend 에 올린다.

| 나눈 일 | 맡는 곳 |
|---|---|
| 배포 틀에 관리 화면 대상(axopm-fe), 관리 화면 설치, api 설정 | 이 CR(Aimbase 창) |
| DNS A 레코드, Let's Encrypt 인증서, nginx 서버 블록(사무실 IP 만) | CR-181 창 |
| axopm-v5 저장소 .mcp.json 의 aimbase-admin 주소 변경 | CR-181 창 |

## 2. 실측 (2026-12-05 10:27 KST)

| 항목 | 값 | 본 곳 |
|---|---|---|
| 화면이 부르는 주소 | 모두 같은 주소의 /api/v1 상대 경로. axios baseURL "/api/v1", 대화는 fetch("/api/v1/chat/completions") 응답 스트림. 웹소켓, 위젯 파일, 다른 호스트 호출 없음. 빌드 환경변수 없음 | origin/main frontend/src (api/client.ts:7, hooks/useChatStream.ts:263) |
| 화면 경로 | React Router 경로(/login, /platform/tenants 등). 새로고침하면 index.html 로 돌려야 한다 | frontend/nginx.conf 의 SPA fallback |
| 허용 출처 검사 | api 의 CorsConfig 가 /api/v1/chat, conversations, workflows, knowledge-sources, sessions/issue-widget-token, /widget 에 걸리고 허용 출처는 widget.allowed-origins 설정값이다 | CorsConfig.java:28-37 |
| AWS api 응답 | Host aimbase.axopm.com, Origin https://aimbase.axopm.com 로 POST /api/v1/workflows 하면 "Invalid CORS request" 403. X-Forwarded-Proto: https 를 붙여도 같다. Origin 을 http 로 주면 출처 검사를 지나 인증 403 | AWS 127.0.0.1:8280 curl |
| AWS api 설정 | SERVER_PORT=8080 만 있고 전달 머리글 설정(SERVER_FORWARD_HEADERS_STRATEGY) 없음 | AWS api 컨테이너 환경변수 |
| 폴더 권한 | /opt/axopm, /opt/axopm/aimbase 모두 755 ubuntu:ubuntu. frontend 폴더는 아직 없다 | AWS stat |
| 업로드 상한 | api multipart 100MB | application.yml:20-21 |

허용 출처 검사에 걸리는 까닭: nginx 가 https 를 받고 api 에는 http 로 넘긴다. api 가 X-Forwarded-Proto 를 읽지 않으면 요청을 http://aimbase.axopm.com:80 으로 보고, 브라우저가 붙인 Origin https://aimbase.axopm.com:443 과 달라 교차 출처 요청으로 판정한다. 관리 화면에서 워크플로우 저장, 지식 소스 올리기, 대화 시험처럼 위 경로에 POST, PUT, PATCH, DELETE 를 보내는 일이 모두 막힌다.

## 3. 설계

### 3-1. 관리 화면 배포 대상

- 서버 파일에 FE_DIR 를 두면 그 서버에 `<서버>-fe` 대상이 생긴다. axopm.sh 에 FE_DIR="/opt/axopm/aimbase/frontend" 를 둔다. 다른 서버(chaws, wjbid)는 FE_DIR 가 없어 그대로다
- 빌드는 다른 대상과 같이 고른 main 커밋의 worktree(~/.cache/aimbase-axopm-build)에서 한다. 맥 작업 폴더에 섞인 변경이 들어가지 않는다. `npm ci` 뒤 `npm run build`
- 빌드가 고치는 추적 파일(frontend/tsconfig.tsbuildinfo)은 빌드 뒤 되돌려 다음 배포의 worktree 확인에 걸리지 않게 한다
- 서버에는 frontend.new 로 풀고 index.html 이 있는지 본 뒤 기존 frontend 를 deploy-backup/frontend.<시각> 으로 옮기고 바꿔 넣는다. 되돌리기 명령을 찍고 deployed.log 에 fe 커밋을 남긴다. 옛 frontend 사본은 PRE_IMAGE_KEEP 개만 둔다
- GROUP 에 fe 를 더해 `./deploy.sh axopm` 이 관리 화면까지 올린다

### 3-2. api 전달 머리글

- docker-compose.axopm.yml 의 api 에 `SERVER_FORWARD_HEADERS_STRATEGY: native` 를 넣는다. api 가 nginx 의 X-Forwarded-Proto, X-Forwarded-For 를 읽어 요청을 https://aimbase.axopm.com 으로 보고, 관리 화면 요청은 같은 출처라 허용 출처 검사를 하지 않는다
- 관리 화면 주소를 widget.allowed-origins 에 넣는 방법은 쓰지 않는다. 관리 화면은 위젯을 붙이는 앱이 아니고, 운영 master DB 를 고쳐야 한다
- 머리글을 믿는 것은 내부 주소(127/8, 172.16/12 등)에서 온 요청뿐이다(Tomcat RemoteIpValve 기본값). AXOPM 앱은 172.17.0.1:8280 으로 머리글 없이 부르므로 바뀌는 것이 없다
- 적용하려면 api 를 다시 만들어야 한다. AXOPM 앱이 쓰는 api 라 재기동 전에 CR-181 창에 알린다

## 4. 계약 (CR-181 창 nginx 에 필요한 것)

1. 화면이 부르는 것은 정적 파일과 /api/ 둘뿐이다. /widget/, /actuator/ 는 화면이 쓰지 않는다. 실시간 연결(웹소켓)도 쓰지 않는다
2. 모든 proxy location 에 `proxy_set_header Host $host;` `X-Forwarded-Proto $scheme;` `X-Forwarded-For $proxy_add_x_forwarded_for;` `X-Real-IP $remote_addr;` 를 둔다. X-Forwarded-Proto 가 빠지면 3-2 의 api 설정이 있어도 저장과 업로드가 403 이다
3. `location /` 는 `root /opt/axopm/aimbase/frontend;` `try_files $uri $uri/ /index.html;`. index.html 은 `Cache-Control: no-cache` 로 두어 새 판이 바로 보이게 한다(파일명에 해시가 붙는 /assets/ 는 길게 두어도 된다)
4. `location /api/` 는 대화와 워크플로우 구독이 응답 스트림이라 `proxy_http_version 1.1; proxy_set_header Connection ""; proxy_buffering off; proxy_cache off;` 를 둔다. 읽기 제한은 CLI 턴 600초와 api CLI 대기 660초보다 길게 `proxy_read_timeout 700s;`, 본문 상한은 api 업로드 상한과 같게 `client_max_body_size 100m;`
5. 관리 MCP 주소는 /admin-mcp 자체다(streamable HTTP, 서블릿 /admin-mcp/*). `location /admin-mcp/` 로 두면 nginx 가 /admin-mcp 요청을 301 로 돌려 POST 가 실패한다. `location /admin-mcp` (끝 슬래시 없이)로 두고 4 와 같은 스트림 설정, `proxy_read_timeout 3600s;`
6. frontend 폴더는 axopm-fe 배포가 만든다. 배포 전에는 화면이 403 이나 404 다

## 5. 진행 기록

| 시각 (KST) | 내용 |
|---|---|
| 2026-12-05 10:24 | 착수. CR-181 창 지시로 화면 컨셉 질문 없이 진행 |
| 2026-12-05 10:27 | AWS 실측. https 출처 POST 가 "Invalid CORS request" 403, X-Forwarded-Proto 를 읽지 않음 |
| 2026-12-05 10:29 | CR-181 창에 § 4 전달. 10:31 CR-181 창이 nginx 에 반영(사무실 IP 만, health 200, admin-mcp initialize 200). 기록본 axopm-v5 docs/기록/운영설정_nginx_aimbase_axopm_aws.conf |
| 2026-12-05 10:33 | 로컬 확인. 고른 커밋 worktree 에서 Node 20 으로 빌드(Node 18 은 tailwind 가 지원하지 않는다고 경고해 nvm 의 .nvmrc 판을 쓰게 함). vite preview 로 index 200, 새로고침 경로 /platform/tenants 가 index.html, 해시 붙은 js 200, /api/v1/auth/login 이 로컬 api 까지 가서 401 |
| 2026-12-05 10:36 | 구현 커밋 2e559dc2(release.sh fe 대상, axopm.sh FE_DIR 와 GROUP, compose 전달 머리글, 운용 가이드 § 2-25 v3.54.0). PR #13. AWS api 는 57a43c64 판이고 그 뒤 main 의 api 소스 변경이 없어 axopm-be 는 compose 설정만 바뀐다 |
| 2026-12-05 11:36 | 배포 승인(사용자 11:36 「1=1」, CR-181 창 전달). PR #13 을 main 에 병합(1fa4c753). GitHub 점검의 빌드 실패는 main 에서 #9 부터 계속 나던 것이다(리눅스 실행기에서 맥 전용 tailwind 패키지 설치 오류) |
| 2026-12-05 11:37 | `AXOPM_COMMIT=1fa4c753 ./deploy.sh axopm-be`. api 다시 생성, healthy. 되돌리기 이미지 aimbase-api:pre-20261205-113747. 실행기는 재기동 중 상태 알림 한 번 실패한 뒤 11:40 다시 ACTIVE |
| 2026-12-05 11:38 | 관리 화면용 수퍼 계정 admin@axopm.com(super_admin) 생성(사용자 11:35 지시). 플랫폼 관리자를 만드는 API 는 없어 처음 세울 때 쓰는 도구(scripts/axopm-tenant-copy.sh)와 같은 방법(pgcrypto bcrypt, tenant_admins 한 행)으로 만들었다. 비밀번호는 무작위이고 AWS secrets/axopm-super-admin(600)에만 있다. 같은 이메일의 테넌트 사용자, 테넌트 연결은 없음을 먼저 확인했다 |
| 2026-12-05 11:40 | `AXOPM_COMMIT=1fa4c753 ./deploy.sh axopm-fe`. Node 20 으로 빌드해 /opt/axopm/aimbase/frontend 에 첫 설치. deployed.log 에 api, fe 둘 다 1fa4c753 |
| 2026-12-05 11:40 | 확인. AWS api 에 X-Forwarded-Proto https 를 붙인 https 출처 POST 가 "Invalid CORS request" 대신 인증 403. 사무실 IP 에서 https://aimbase.axopm.com 의 / 와 /platform/tenants 가 200(관리 화면 index), 출처를 붙인 POST /api/v1/workflows 가 인증 403, 로그인 경로가 api 까지 가서 401. 수퍼 계정으로 api 로그인 성공(super_admin, 플랫폼 관리자). 서버 자체 주소에서는 nginx 가 403 으로 막는다(사무실 IP 만) |
