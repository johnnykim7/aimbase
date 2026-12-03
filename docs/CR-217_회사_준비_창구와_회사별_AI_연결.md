# CR-217: 회사 준비 창구와 회사별 AI 연결

> 설계 버전: 0.1(설계 초안, 승인 전) | 최종 수정: 2026-12-04 | 관련 CR: CR-215, CR-212, CR-210, CR-196, CR-161, CR-158, CR-156, CR-103, CR-096, CR-086, CR-025, CR-023

- 발번: 2026-12-04
- 요청: bp-office CR-067(회사 구분) 컨타 bp-office-90389. 요청서 `bp-office/docs/협업/aimbase_요청_CR-067_회사_준비_창구와_회사별_AI_연결.md`(bp-office develop 703b746e)
- 원본 요구사항: [origins/원본_요구사항_CR217_회사_준비_창구_20261204.md](origins/원본_요구사항_CR217_회사_준비_창구_20261204.md)
- 규모: 대(제안). 새 API 두 묶음(소비앱 회사 준비 창구, Codex 기기 코드 로그인), master 표 하나, 서버 api 의 인증과 CLI 연결 경로, 실행기 두 모듈(aimbase-agent, cli-runner)을 함께 바꾼다
- 상태: 설계중(규모와 회사 AI 계정 연결 방식 승인 대기)
- 변경 이력 등록: Aimbase 창(2026-12-04)
- 기능 ID(예정): PRD-675(소비앱 회사 준비 창구), PRD-676(소비앱 공용 실행기와 회사별 계정 폴더), PRD-677(Codex 기기 코드 로그인 창구)
- 규칙(예정): BIZ-319(회사 준비 키의 범위), BIZ-320(테넌트 ID 형식), BIZ-321(정지한 테넌트 키의 거절), BIZ-322(공용 실행기의 테넌트 경계)
- 번호: CR-215 가 PRD-672 ~ 674, BIZ-316 ~ 318, master V99 를 쓰므로 이 건은 그 뒤 번호와 master V100 을 쓴다
- 사용자 결정(bp-office, 2026-12-04 06:52 /전승): 회사마다 그 회사의 AI 계정을 연결한다. 회사 관리자가 bp-office 화면에서 자기 회사 AI 모델 연결(클로드, GPT)을 등록하고 bp-office 는 그 회사 API 키로 그 회사 테넌트에 등록한다. 비밀값은 Aimbase 에만 둔다. 서비스 운영자의 AI 계정을 다른 회사가 같이 쓰지 않는다

---

## 1. 배경

bp-office 는 여러 회사가 서버 하나와 Aimbase 하나를 같이 쓰도록 회사 구분을 만든다. 회사마다 Aimbase 테넌트를 하나 두고 그 회사 API 키로만 AI 작업을 보낸다. 회사를 등록하면 bp-office 서비스 운영 서버가 준비 단계마다 Aimbase 테넌트 만들기와 API 키 발급을 부르고, 실패한 단계부터 다시 부른다. 회사를 정지, 다시 사용, 해지 뒤 삭제할 때도 그 테넌트를 같이 바꾼다. 회사마다 그 회사의 Claude, GPT 계정을 연결한다.

## 2. 지금 (2026-12-04 dev 14040acd 소스, 실행하지 않음)

| 순번 | 무엇 | 근거 |
|---|---|---|
| 1 | 테넌트 만들기, 조회, 수정, 정지, 다시 사용, 삭제는 플랫폼 창구 `/api/v1/platform/tenants` 에 있고 SUPER_ADMIN 로그인만 부른다 | `api/PlatformController.java` 94 ~ 255행, `config/SecurityConfig.java` 102행 |
| 2 | API 키로 들어온 요청은 키의 테넌트로 정해지고 역할은 admin 이다. 그래서 API 키로는 플랫폼 창구를 부를 수 없다. 테넌트가 비어 있는 키(소비앱 전용 키)는 머리글의 테넌트를 따른다 | `auth/ApiKeyAuthenticationFilter.java` 105 ~ 122행 |
| 3 | API 키 표에는 이미 `domain_app`(필수), `scope`(jsonb) 칸이 있고, 플랫폼 키 발급 요청이 두 값을 받는다. `scope` 를 보는 곳은 없다 | `domain/master/ApiKeyEntity.java` 30 ~ 35행, `api/ApiKeyController.java` 170 ~ 176행 |
| 4 | 같은 tenantId 로 다시 만들면 409 다. 그 테넌트가 어느 소비앱 것인지는 응답에 없다 | `PlatformController.java` 113 ~ 114행 |
| 5 | 테넌트 만들기는 adminEmail, initialAdminPassword 가 필수이고 테넌트 DB 에 관리자 사용자를 만든다 | `PlatformController.java` 365 ~ 373행, `tenant/onboarding/TenantOnboardingService.java` 122 ~ 127행 |
| 6 | tenantId 형식 검사가 없다. DB 이름은 `aimbase_` + tenantId 이고 삭제 때 이 이름을 SQL 문자열에 그대로 붙인다 | `TenantOnboardingService.java` 85, 150 ~ 153, 201행 |
| 7 | 테넌트를 정지하면 그 테넌트 DB 연결을 캐시에서 뺀다. API 키 인증은 master 에서 하므로 정지한 테넌트 키도 인증은 통과하고, 그 뒤 테넌트 DB 를 찾다 `Unknown tenant` 로 실패한다. 이 실패를 어떤 코드로 돌려줄지 정해진 것이 없다 | `PlatformController.java` 215 ~ 227행, `tenant/TenantRoutingDataSource.java` 52행, `api/GlobalExceptionHandler.java` 61 ~ 66행 |
| 8 | 실행기 등록(agent_registry)은 테넌트 DB 에 있다. CLI 연결은 `config.agent_name` 으로 같은 테넌트에 등록된 실행기만 찾는다. 다른 테넌트 실행기는 빌려 쓸 수 없다 | `db/migration/tenant/V49__cr041_agent_registry.sql`, `service/AgentRegistryService.java` 185 ~ 198행, CR-158 1절 |
| 9 | 실행기가 띄운 CLI 가 Aimbase 도구를 부를 때 쓰는 키는 실행기 설정의 키 하나다. 그 키의 테넌트로 도구가 돈다 | `aimbase-agent/.../runner/RunnerAutoConfiguration.java` 39 ~ 42행 |
| 10 | Claude CLI 1년 토큰은 테넌트 관리자(테넌트 키 포함)가 `PUT /api/v1/connections/{id}/account-token` 으로 넣는다. 실행기가 그 연결의 계정 폴더에 적는다. 실행기 설정이 `token-managed-by=platform` 이면 테넌트는 넣지 못한다(409) | CR-196 4.1, 4.3, `RunnerAccountTokenService.java` 81 ~ 110행 |
| 11 | Codex CLI 는 계정 폴더(`CODEX_HOME`)의 ChatGPT 구독 로그인으로 돈다. 로그인은 사람이 실행기 컨테이너 안에서 `codex login --device-auth` 를 쳐서 한다. 화면이나 API 로 하는 길은 없다 | CR-210 140행, CR-212 75행, `llm/ConnectionAdapterFactory.java` 412행 |
| 12 | 연결 `POST /api/v1/connections`, 연결 묶음 `POST /api/v1/connection-groups`, 워크플로우 `POST /api/v1/workflows` 는 로그인이나 API 키로 부른다 | `SecurityConfig.java` 110행, `api/ConnectionGroupController.java` 21행, `api/WorkflowController.java` 35행 |
| 13 | 테넌트 사용량은 master `tenant_usage_summary`(월별 입력, 출력 토큰)에 있다. 워크플로우 실행 실패는 테넌트 DB `workflow_runs` 에 있다 | `db/migration/master/V1__init_master_schema.sql` 59 ~ 68행, `domain/WorkflowRunEntity.java` |

## 3. 요청 (요청서 3절 요약)

1. bp-office 서비스 운영 서버가 부르는 회사 준비 권한. bp-office 테넌트만 만들고 조회, 정지, 다시 사용, 삭제하고, 그 테넌트의 API 키를 발급, 폐기하고, AI 사용량과 실패 건수를 읽는다. SUPER_ADMIN 을 주면 다른 소비앱 테넌트까지 건드린다
2. 다시 부르기. 같은 tenantId 로 다시 만들 때 이미 있음을 알 수 있게 한다
3. 테넌트 관리자 사용자. bp-office 회사 사람은 Aimbase 화면에 들어가지 않는다
4. 새 테넌트의 AI 모델 연결. 회사 API 키로 연결과 연결 묶음을 등록하는 창구, Claude CLI, Codex CLI 를 그 회사 계정으로 붙이는 방법
5. tenantId 형식과 길이

---

# 설계 (Aimbase 창, 2026-12-04)

## 4. 정할 것 (승인 대기)

| 순번 | 무엇 | 안 |
|---|---|---|
| 1 | 규모 | 대. 새 API 두 묶음, master 표 하나, 실행기 두 모듈을 같이 바꾼다 |
| 2 | 회사 AI 계정을 어디서 돌리나 | ① 소비앱 공용 실행기(권장). bp-office 실행기 하나를 bp-office 회사 테넌트들이 같이 쓴다. 회사마다 계정 폴더를 Aimbase 가 나눠 정하고, CLI 가 Aimbase 도구를 부르면 그 회사 테넌트로 돌아오게 한다. 회사 관리자가 화면에서 혼자 끝낸다 ② 회사마다 실행기를 그 회사 테넌트에 따로 등록한다. 회사가 늘 때마다 실행기 설정에 회사 키를 넣고 다시 띄워야 해서 서버 작업이 따르고, 회사 관리자 혼자 끝내지 못한다 |

②는 지금 구조 그대로라 Aimbase 변경이 적지만, 결정 5(회사 관리자가 bp-office 화면에서 자기 회사 AI 연결을 등록한다)를 채우지 못한다. 그래서 ①을 권한다.

## 5. 설계

### 5.1 소비앱 회사 준비 키와 창구 (PRD-675, BIZ-319)

키:

- 플랫폼 관리자가 기존 `POST /api/v1/platform/api-keys` 로 `tenantId` 없이 `domainApp=bp-office`, `scope={"tenant_prepare": true}` 키를 만든다. 새 표는 없다.
- 이 키는 아래 창구만 부른다. 다른 `/api/v1/**` 에 테넌트 없이 들어가는 지금 동작(머리글 테넌트를 따름)은 이 키에는 막는다. 키 하나로 남의 테넌트에 들어가지 못하게 하려는 것이다.

창구 `/api/v1/app-tenants` (Master DB 만 본다, BIZ-024):

| 순번 | 요청 | 하는 일 | 응답 |
|---|---|---|---|
| 1 | `POST /api/v1/app-tenants` 본문 `{tenant_id, name, plan}` | 테넌트를 만든다. `domain_app` 은 키의 소비앱으로 고정한다. 관리자 사용자는 만들지 않는다(5.3) | 201 `{tenant_id, name, status, plan, created: true}`. 같은 소비앱의 같은 tenant_id 가 이미 있으면 200 `{..., created: false}`. 다른 소비앱 것이면 409 `tenant_id_taken` |
| 2 | `GET /api/v1/app-tenants` | 이 소비앱 테넌트 목록 | `[{tenant_id, name, status, plan, created_at}]` |
| 3 | `GET /api/v1/app-tenants/{id}` | 하나 | 같은 칸. 없거나 다른 소비앱 것이면 404 `tenant_not_found` |
| 4 | `POST /api/v1/app-tenants/{id}/suspend`, `/activate` | 정지, 다시 사용. 이미 그 상태면 그대로 200 | `{tenant_id, status}` |
| 5 | `DELETE /api/v1/app-tenants/{id}` | 테넌트 DB 까지 지운다(지금 플랫폼 삭제와 같은 처리) | 204. 없으면 404 `tenant_not_found` |
| 6 | `POST /api/v1/app-tenants/{id}/api-keys` 본문 `{name, expires_at}` | 그 테넌트에 묶인 키를 발급한다. 키 원문은 이 응답에서 한 번만 준다 | 201 `{id, key, key_prefix, expires_at}` |
| 7 | `GET /api/v1/app-tenants/{id}/api-keys` | 그 테넌트 키 목록(원문 없음) | `[{id, name, key_prefix, expires_at, last_used_at, created_at}]` |
| 8 | `DELETE /api/v1/app-tenants/{id}/api-keys/{key_id}` | 폐기 | 204 |
| 9 | `GET /api/v1/app-tenants/{id}/usage?from=YYYY-MM&to=YYYY-MM` | 월별 입력, 출력 토큰(`tenant_usage_summary`)과 기간 안 워크플로우 실행 수, 실패 수(`workflow_runs`) | `{months: [{year_month, input_tokens, output_tokens, workflow_runs, workflow_failed}]}` |

- 인증이 없거나 회사 준비 키가 아니면 403 `tenant_prepare_forbidden`.
- 만들기 중 테넌트 DB 준비가 실패하면 지금처럼 되돌리고 500 `tenant_provision_failed` 다. 다시 부르면 처음부터 만든다.
- 누가(키 앞자리), 무엇을, 어느 테넌트에 했는지 감사 기록을 남긴다(BIZ-020). 플랫폼 경로라 테넌트 DB 감사표 대신 구조화 기록이다(CR-096 과 같은 방식).

### 5.2 테넌트 ID 형식 (BIZ-320)

- `^[a-z][a-z0-9_]{2,49}$`. DB 이름 `aimbase_<tenant_id>` 가 PostgreSQL 이름 한계(63바이트) 안에 들고, 삭제 때 SQL 에 붙는 값이 따옴표를 깨지 못한다.
- 회사 준비 창구에 적용한다. 플랫폼 창구는 이미 있는 대문자 ID(예 `axopm_companyA`)를 위해 `^[A-Za-z][A-Za-z0-9_]{2,49}$` 로 막는다. 지금 있는 테넌트 ID 가 이 형식을 모두 지키는지는 구현 전에 개발기 master 로 확인한다.
- bp-office 는 회사 ID(UUID)의 하이픈을 빼고 소문자로 `c_` 를 붙인다(34자). `companies.aimbase_company_ref`(100자)에 들어간다.

### 5.3 관리자 사용자

회사 준비 창구로 만든 테넌트는 관리자 사용자를 만들지 않는다. 기본 역할과 정책 시드는 그대로 넣는다. 그 테넌트 일은 테넌트 키로만 한다. 플랫폼 관리자가 들여다볼 일은 임퍼소네이션(CR-096)으로 한다.

### 5.4 정지한 테넌트 키의 거절 (BIZ-321)

API 키 인증 단계에서 키의 테넌트가 `active` 가 아니면 403 `tenant_suspended` 로 끊는다. 워크플로우 실행, 대화, 연결 등록 모두 같다. 회사 준비 창구의 키에는 해당하지 않는다. 이미 돌고 있던 실행은 이 건에서 건드리지 않는다.

### 5.5 소비앱 공용 실행기와 회사별 계정 폴더 (PRD-676, BIZ-322, 4절 2 ①일 때)

공용 실행기 지정:

- master `app_shared_runners(domain_app, agent_name, host_tenant_id, created_at)` (V100). 플랫폼 관리자가 `POST /api/v1/platform/app-shared-runners` 로 「bp-office 소비앱 테넌트는 bp_office 테넌트의 `cli-runner-bp-office` 실행기를 같이 쓴다」 를 적는다.
- CLI 연결이 `config.agent_name` 으로 실행기를 찾을 때 자기 테넌트에 없으면, 자기 테넌트의 `domain_app` 과 그 `agent_name` 으로 이 표를 보고 host 테넌트의 등록에서 찾는다.

회사별 계정 폴더:

- 공용 실행기를 쓰는 연결의 계정 폴더는 Aimbase 가 정한다. Claude 는 `<실행기 Claude 계정 기준 폴더>/t_<tenant_id>`, Codex 는 `<실행기 Codex 계정 기준 폴더>/t_<tenant_id>`. 연결에 넣은 `config_dir` 은 받지 않는다(400 `config_dir_not_allowed_on_shared_runner`). 한 회사가 다른 회사 폴더에 토큰을 넣거나 그 계정으로 돌리지 못하게 하려는 것이다.
- 실행기는 받은 계정 폴더가 기준 폴더 밖이면 거절하고, 없으면 만든다(700).

CLI 가 부르는 Aimbase 도구의 테넌트:

- 지금은 실행기 설정의 키 하나로 도구가 돌아 공용 실행기면 회사 A 의 CLI 가 bp_office 테넌트의 도구를 부르게 된다(2절 9).
- api 가 실행기 요청마다 그 회사 테넌트에 묶인 짧은 서명 표를 싣고, 실행기는 CLI 의 Aimbase 도구 항목 인증 머리글을 그 표로 바꿔 띄운다. 서버 도구 창구는 그 표의 테넌트로 돈다. 표 기한과 워커 재사용의 관계는 T3 에서 정한다(워커는 계정 폴더별이라 회사가 섞이지 않는다).

Claude 계정 연결 순서(지금 있는 것 + 위 변경):

1. bp-office 가 회사 키로 `POST /api/v1/connections`(`adapter=anthropic-cli`, `config.agent_name=cli-runner-bp-office`, 모델)
2. 회사 관리자가 `claude setup-token` 으로 받은 1년 토큰을 bp-office 화면에 붙여 넣고, bp-office 가 회사 키로 `PUT /api/v1/connections/{id}/account-token`(CR-196). bp-office 실행기의 토큰 관리가 테넌트 쪽(`token-managed-by` 가 platform 이 아님)이어야 한다. 개발기 설정은 구현 전에 확인한다
3. `POST /api/v1/connection-groups` 로 연결 묶음

### 5.6 Codex 기기 코드 로그인 창구 (PRD-677)

| 순번 | 요청 | 하는 일 |
|---|---|---|
| 1 | 실행기 `POST /v1/codex-login` 본문 `{codex_home}` | 그 계정 폴더로 `codex login --device-auth` 를 띄워 나온 주소와 코드를 돌려준다 `{login_id, verification_url, user_code, expires_at}` |
| 2 | 실행기 `GET /v1/codex-login/{login_id}` | `{state: WAITING, DONE, FAILED, EXPIRED}` |
| 3 | api `POST /api/v1/connections/{id}/codex-login` | `codex-cli` 연결의 실행기와 계정 폴더로 1 을 부른다. 테넌트 관리자(테넌트 키 포함) |
| 4 | api `GET /api/v1/connections/{id}/codex-login/{login_id}` | 2 를 그대로 |

bp-office 화면이 주소와 코드를 보여 주고 회사 관리자가 자기 ChatGPT 계정으로 승인한다. 코드와 계정 값은 기록에 남기지 않는다.

## 6. 데이터

| 순번 | 어디 | 무엇 |
|---|---|---|
| 1 | master `api_keys` | 표는 그대로. `scope.tenant_prepare=true` 를 처음으로 읽는다 |
| 2 | master `app_shared_runners` (V100, 4절 2 ①일 때) | `(domain_app, agent_name)` 하나당 `host_tenant_id` 한 줄 |

## 7. 영향 범위

- 서버 api: 인증 필터(회사 준비 키, 정지 테넌트), 보안 설정, 새 컨트롤러 둘, 온보딩(관리자 사용자 생략, ID 형식), CLI 실행기 찾기, CLI 연결 계정 폴더, 서버 도구 창구 인증
- 실행기: aimbase-agent(계정 폴더 기준 검사, Codex 로그인 API, 도구 인증 머리글 바꾸기), cli-runner(Claude, Codex 일꾼의 MCP 머리글)
- 문서: API 가이드(회사 준비 창구, 정지 거절, Codex 로그인), 운용 가이드(회사 준비 키 발급, 공용 실행기 지정)
- CR-215 와 겹치는 파일은 지금 계획에 없다(ConnectionController 는 계정 폴더 검사가 연결 저장 단계에 들어가면 걸린다. 그때 컨타로 맞춘다)

## 8. 범위 밖

- 워크플로우 등록: 회사 키로 지금 창구를 부른다(2절 12)
- AI 작업 결과에 회사 ID 싣기: 요청서가 요청하지 않음
- 회사 시스템 연결 등록과 연결 시험: CR-215
- 해지 뒤 90일 보관: bp-office 가 90일 뒤 삭제를 부른다. Aimbase 는 부른 때 지운다
- 회사 준비 키를 플랫폼 화면에서 발급하는 칸: 지금은 플랫폼 키 발급 API 로 한 번 만든다

## 9. 시험

구현 뒤 T3-5 단위시험과 통합 시험항목으로 채운다.

## 10. 반영 기록

| 시각 | 무엇 |
|---|---|
| 2026-12-04 | 발번, 설계 초안 |

## 11. 요청서 회신 (bp-office CR-067 4절, 승인 뒤 확정)

1. 회사 준비 권한: 소비앱 회사 준비 키(5.1). 창구 `/api/v1/app-tenants`, 요청과 응답, 오류 코드는 5.1 표
2. 3절 3: 관리자 사용자를 만들지 않는다(5.3). 3절 4: 5.5, 5.6. 3절 5: 5.2
3. 정지한 테넌트 키로 오는 요청은 403 `tenant_suspended`(5.4)
4. 테넌트에 묶인 API 키로 `POST /api/v1/workflows` 를 부를 수 있다(2절 12, 구현 때 로컬 호출로 확인)
5. CR-217, dev 반영 시점은 승인 뒤 적는다
