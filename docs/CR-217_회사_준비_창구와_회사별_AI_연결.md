# CR-217: 회사 준비 창구와 회사별 AI 연결

> 설계 버전: 1.2 | 최종 수정: 2026-12-04 | 관련 CR: CR-215, CR-212, CR-210, CR-196, CR-161, CR-158, CR-156, CR-125, CR-103, CR-096, CR-086, CR-040, CR-025, CR-023

- 발번: 2026-12-04
- 요청: bp-office CR-067(회사 구분) 컨타 bp-office-90389. 요청서 `bp-office/docs/협업/aimbase_요청_CR-067_회사_준비_창구와_회사별_AI_연결.md`(bp-office develop 703b746e)
- 원본 요구사항: [origins/원본_요구사항_CR217_회사_준비_창구_20261204.md](origins/원본_요구사항_CR217_회사_준비_창구_20261204.md)
- 규모: 대. 새 API 세 묶음(소비앱 회사 준비 창구, 공용 실행기 지정, Codex 기기 코드 로그인), master 표 하나, 서버 api 의 인증과 CLI 연결 경로, 실행기 두 모듈(aimbase-agent, cli-runner)을 함께 바꾼다
- 승인: 2026-12-04 07:04 컨타 위임 승인(사용자 권장안 승인 위임 10/25). 1 규모 대 ①, 2 ① 소비앱 공용 실행기에 회사별 계정 폴더와 도구 테넌트 분리. 「회사 사이 자료가 섞이지 않는지 시험에 넣어 주세요」
- 상태: 설계완료(구현 전)
- 변경 이력 등록: Aimbase 창(2026-12-04)
- 기능 ID: PRD-675(소비앱 회사 준비 창구), PRD-676(소비앱 공용 실행기와 회사 계정 폴더), PRD-677(Codex 기기 코드 로그인 창구)
- 규칙: BIZ-321(회사 준비 키의 범위), BIZ-322(테넌트 ID 형식), BIZ-323(정지한 테넌트 키의 거절), BIZ-324(공용 실행기의 회사 경계)
- 번호: CR-215 가 PRD-672 ~ 674, BIZ-316 ~ 318, master V99, 시험 영역 37 을 쓰므로 이 건은 그 뒤 번호와 master V100, 시험 영역 39 을 쓴다
- 사용자 결정(bp-office, 2026-12-04 06:52 /전승): 회사마다 그 회사의 AI 계정을 연결한다. 회사 관리자가 bp-office 화면에서 자기 회사 AI 모델 연결(클로드, GPT)을 등록하고 bp-office 는 그 회사 API 키로 그 회사 테넌트에 등록한다. 비밀값은 Aimbase 에만 둔다. 서비스 운영자의 AI 계정을 다른 회사가 같이 쓰지 않는다

---

## 1. 배경

bp-office 는 여러 회사가 서버 하나와 Aimbase 하나를 같이 쓰도록 회사 구분을 만든다. 회사마다 Aimbase 테넌트를 하나 두고 그 회사 API 키로만 AI 작업을 보낸다. 회사를 등록하면 bp-office 서비스 운영 서버가 준비 단계마다 Aimbase 테넌트 만들기와 API 키 발급을 부르고, 실패한 단계부터 다시 부른다. 회사를 정지, 다시 사용, 해지 뒤 삭제할 때도 그 테넌트를 같이 바꾼다. 회사마다 그 회사의 Claude, GPT 계정을 연결한다.

## 2. 지금 (2026-12-04 dev 14040acd 소스와 compose, 실행하지 않음)

| 순번 | 무엇 | 근거 |
|---|---|---|
| 1 | 테넌트 만들기, 조회, 수정, 정지, 다시 사용, 삭제는 플랫폼 창구 `/api/v1/platform/tenants` 에 있고 SUPER_ADMIN 로그인만 부른다 | `api/PlatformController.java` 94 ~ 255행, `config/SecurityConfig.java` 102행 |
| 2 | API 키로 들어온 요청은 키의 테넌트로 정해지고 역할은 admin 이다. 그래서 API 키로는 플랫폼 창구를 부를 수 없다. 테넌트가 비어 있는 키(소비앱 전용 키)는 머리글의 테넌트를 따른다 | `auth/ApiKeyAuthenticationFilter.java` 105 ~ 122행 |
| 3 | API 키 표에는 이미 `domain_app`(필수), `scope`(jsonb) 칸이 있고, 플랫폼 키 발급 요청이 두 값을 받는다. `scope` 를 보는 곳은 없다 | `domain/master/ApiKeyEntity.java` 30 ~ 35행, `api/ApiKeyController.java` 170 ~ 176행 |
| 4 | 같은 tenantId 로 다시 만들면 409 다. 그 테넌트가 어느 소비앱 것인지는 응답에 없다 | `PlatformController.java` 113 ~ 114행 |
| 5 | 테넌트 만들기는 adminEmail, initialAdminPassword 가 필수이고 테넌트 DB 에 관리자 사용자와 사용자-테넌트 대응을 만든다 | `PlatformController.java` 365 ~ 373행, `tenant/onboarding/TenantOnboardingService.java` 221 ~ 239행 |
| 6 | tenantId 형식 검사가 없다. DB 이름은 `aimbase_` + tenantId 이고 만들기, 삭제 때 이 이름을 SQL 문자열에 그대로 붙인다 | `TenantOnboardingService.java` 85, 150 ~ 153, 201 ~ 202행 |
| 7 | 테넌트를 정지하면 그 테넌트 DB 연결을 캐시에서 뺀다. API 키 인증은 master 에서 하므로 정지한 테넌트 키도 인증은 통과하고, 그 뒤 테넌트 DB 를 찾다 `Unknown tenant` 로 실패한다. 이 실패를 어떤 코드로 돌려줄지 정해진 것이 없다 | `PlatformController.java` 215 ~ 227행, `tenant/TenantRoutingDataSource.java` 52행, `api/GlobalExceptionHandler.java` 61 ~ 66행 |
| 8 | 실행기 등록(agent_registry)은 테넌트 DB 에 있다. CLI 연결은 `config.agent_name` 으로 같은 테넌트에 등록된 실행기만 찾는다. 다른 테넌트 실행기는 빌려 쓸 수 없다 | `db/migration/tenant/V49__cr041_agent_registry.sql`, `service/AgentRegistryService.java` 185 ~ 198행, CR-158 1절 |
| 9 | CLI 연결은 실행기 키(`runner_api_key`)와 계정 폴더(`config_dir`)를 연결 config 에서 읽는다. 59 의 실행기 키는 모든 실행기가 같은 값이다 | `llm/ConnectionAdapterFactory.java` 455 ~ 496행, `docker-compose.prod.yml` `AIMBASE_RUNNER_API_KEY` |
| 10 | 실행기가 띄운 CLI 가 Aimbase 도구를 부를 때 쓰는 키는 실행기 설정의 키 하나다(`Authorization: ApiKey <키>`). 그 키의 테넌트로 도구가 돈다 | `cli-runner/.../claudecli/ClaudeCliAdapterConfig.java` 121 ~ 165행, `aimbase-agent/.../runner/RunnerAutoConfiguration.java` 39 ~ 42행 |
| 11 | 실행기의 일꾼 묶음은 실행 번호(`run_id`)로 나뉜다. api 는 대화 번호를 그대로 실행 번호로 보낸다 | `ClaudeCliWorkerPool.java` 52, 398행, `ClaudeCliRunnerClient.java` 433행 |
| 12 | Claude CLI 1년 토큰은 테넌트 관리자(테넌트 키 포함)가 `PUT /api/v1/connections/{id}/account-token` 으로 넣는다. 실행기가 그 연결의 계정 폴더에 적는다. 실행기 설정이 `token-managed-by=platform` 이면 테넌트는 넣지 못한다(409) | CR-196 4.1, 4.3, `RunnerAccountTokenService.java` 81 ~ 110행 |
| 13 | 59 bp-office 실행기는 `AIMBASE_RUNNER_TOKEN_MANAGED_BY=platform` 이고 계정 폴더 `./claude-accounts`, `./codex-accounts` 를 다른 실행기와 같이 붙인다 | `docker-compose.prod.yml` 454 ~ 473행 |
| 14 | Codex CLI 는 계정 폴더(`CODEX_HOME`)의 ChatGPT 구독 로그인으로 돈다. 로그인은 사람이 실행기 컨테이너 안에서 `codex login --device-auth` 를 쳐서 한다. 화면이나 API 로 하는 길은 없다 | CR-210 140행, CR-212 75행, `ConnectionAdapterFactory.java` 412행 |
| 15 | 연결 `POST /api/v1/connections`, 연결 묶음 `POST /api/v1/connection-groups`, 워크플로우 `POST /api/v1/workflows` 는 로그인이나 API 키로 부른다 | `SecurityConfig.java` 110행, `api/ConnectionGroupController.java` 21행, `api/WorkflowController.java` 35행 |
| 16 | 테넌트 사용량 표 master `tenant_usage_summary` 는 채우는 곳이 없어 비어 있다(`QuotaService.recordLLMUsage` 를 부르는 곳 없음, 2026-12-04 구현 중 확인). 모델 호출마다의 토큰은 테넌트 DB `usage_logs` 에, 워크플로우 실행 실패는 테넌트 DB `workflow_runs` 에 있다. 대화 실행도 `workflow_runs` 에 `workflow_id` 없이 대문자 상태로 남는다 | `db/migration/master/V1__init_master_schema.sql` 59 ~ 68행, `domain/WorkflowRunEntity.java` |
| 17 | 테넌트 삭제는 그 테넌트 키가 하나라도 있으면(꺼진 키 포함) master 외래키(`api_keys`, `tenant_usage_summary` 는 지움 연쇄 없음)에 걸려 500 이다. 테넌트 DB 와 구독은 이미 지워진 채 테넌트 줄만 남는다. 플랫폼 테넌트 삭제도 같다(2026-12-04 로컬 확인) | `TenantOnboardingService.java` deprovision, master 외래키 `api_keys_tenant_id_fkey`, `tenant_usage_summary_tenant_id_fkey` |

## 3. 요청 (요청서 3절 요약)

1. bp-office 서비스 운영 서버가 부르는 회사 준비 권한. bp-office 테넌트만 만들고 조회, 정지, 다시 사용, 삭제하고, 그 테넌트의 API 키를 발급, 폐기하고, AI 사용량과 실패 건수를 읽는다. SUPER_ADMIN 을 주면 다른 소비앱 테넌트까지 건드린다
2. 다시 부르기. 같은 tenantId 로 다시 만들 때 이미 있음을 알 수 있게 한다
3. 테넌트 관리자 사용자. bp-office 회사 사람은 Aimbase 화면에 들어가지 않는다
4. 새 테넌트의 AI 모델 연결. 회사 API 키로 연결과 연결 묶음을 등록하는 창구, Claude CLI, Codex CLI 를 그 회사 계정으로 붙이는 방법
5. tenantId 형식과 길이

---

# 설계 (Aimbase 창, 2026-12-04)

## 4. 정한 것

| 순번 | 무엇 | 정한 것 | 근거 |
|---|---|---|---|
| 1 | 규모 | 대 | 07:04 승인 |
| 2 | 회사 AI 계정을 어디서 돌리나 | 소비앱 공용 실행기. bp-office 실행기 하나를 bp-office 회사 테넌트들이 같이 쓰고, 회사마다 계정 폴더를 실행기가 나눠 두며, CLI 가 Aimbase 도구를 부르면 그 회사 테넌트로 돈다 | 07:04 승인. 회사 관리자가 bp-office 화면에서 혼자 등록한다(bp-office 결정 5) |
| 3 | 회사 준비 권한 | 새 표 없이 기존 API 키에 `scope.tenant_prepare=true` 를 둔 소비앱 키 | 2절 3. 키 표에 소비앱과 범위 칸이 이미 있다 |
| 4 | 관리자 사용자 | 회사 준비 창구로 만든 테넌트는 만들지 않는다 | 요청 3. 회사 사람은 Aimbase 화면에 들어가지 않는다 |
| 5 | 회사 계정 폴더의 1년 토큰과 Codex 로그인 | 실행기 설정 `token-managed-by` 와 상관없이 그 회사 테넌트가 넣는다 | 2절 13. 그 폴더는 그 회사 것이고 플랫폼이 빌려준 계정이 아니다 |
| 6 | 공용 실행기의 실행기 키 | 회사 연결 config 가 아니라 공용 실행기 지정(master)에 둔다 | 2절 9. 회사가 실행기 키를 알 이유가 없고, 알면 다른 연결로 그 실행기를 부를 수 있다 |
| 7 | 비밀값 저장 | 공용 실행기 지정의 실행기 키는 연결 config 의 비밀값과 같게 평문 칸에 두고 어떤 응답에도 싣지 않는다 | 2절 9. 이 레포에 비밀값 암호화 도구가 없고 연결 config 도 같다. 암호화는 레포 전체 일로 따로 다룬다 |

## 5. 설계

### 5.1 소비앱 회사 준비 키와 창구 (PRD-675, BIZ-321)

키:

- 플랫폼 관리자가 기존 `POST /api/v1/platform/api-keys` 로 `tenantId` 없이 `domainApp=bp_office`(59 bp_office 테넌트의 소비앱 값과 같게), `scope={"tenant_prepare": true}` 키를 만든다.
- 인증 필터가 이 키를 알아보면 역할 `app_prepare`, 소비앱 `domain_app` 을 가진 주체로 만들고 테넌트를 정하지 않는다.
- 이 키는 `/api/v1/app-tenants/**` 만 부른다. 다른 경로면 403 `tenant_prepare_key_scope`. 지금의 「테넌트 없는 키는 머리글 테넌트를 따른다」 는 이 키에 적용하지 않는다.
- `tenantId` 가 있는 키에 `tenant_prepare` 를 넣으면 발급을 400 `tenant_prepare_key_has_tenant` 로 거절한다.

창구 `/api/v1/app-tenants` (Master DB 만 본다, BIZ-024, 역할 `APP_PREPARE` 만):

| 순번 | 요청 | 하는 일 | 응답 |
|---|---|---|---|
| 1 | `POST /api/v1/app-tenants` 본문 `{tenant_id, name, plan}` | 테넌트를 만든다. `domain_app` 은 키의 소비앱으로 고정한다. 관리자 사용자는 만들지 않는다(5.3). `plan` 이 없으면 기본 플랜 | 201 `{tenant_id, name, domain_app, status, plan, created_at, created: true}`. 같은 소비앱의 같은 tenant_id 가 이미 있으면 200 `{..., created: false}`. 다른 소비앱 것이면 409 `tenant_id_taken`. 형식이 틀리면 400 `tenant_id_invalid` |
| 2 | `GET /api/v1/app-tenants` | 이 소비앱 테넌트 목록 | 200 `[{tenant_id, name, domain_app, status, plan, created_at}]` |
| 3 | `GET /api/v1/app-tenants/{id}` | 하나 | 200 같은 칸. 없거나 다른 소비앱 것이면 404 `tenant_not_found` |
| 4 | `POST /api/v1/app-tenants/{id}/suspend`, `/activate` | 정지, 다시 사용. 이미 그 상태면 아무것도 바꾸지 않고 200 | 200 `{tenant_id, status}` |
| 5 | `DELETE /api/v1/app-tenants/{id}` | 테넌트 DB 까지 지운다(플랫폼 삭제와 같은 처리). 그 테넌트 키는 꺼진 키까지 지운다. master 에서 테넌트를 가리키는 키, 구독, 사용량 요약 줄을 먼저 지워야 테넌트 줄이 지워진다(2절 17). 테넌트를 지우기 전에 그 소비앱 공용 실행기마다 회사 계정 폴더 지우기(5.5)를 부른다. 실행기가 꺼져 있으면 테넌트는 지우고 `[CR-217] 회사 계정 폴더 지우기 실패` 기록을 남긴다. 중간에 멈춰 테넌트 줄이 남으면 다시 부를 때 끝까지 지운다 | 204. 없거나 다른 소비앱 것이면 404 `tenant_not_found` |
| 6 | `POST /api/v1/app-tenants/{id}/api-keys` 본문 `{name, expires_at}` | 그 테넌트에 묶인 키를 발급한다(`domain_app` 은 키의 소비앱, `scope` 없음). 키 원문은 이 응답에서 한 번만 준다 | 201 `{id, name, key, key_prefix, tenant_id, expires_at, created_at}` |
| 7 | `GET /api/v1/app-tenants/{id}/api-keys` | 그 테넌트의 쓰는 키 목록(원문 없음) | 200 `[{id, name, key_prefix, expires_at, last_used_at, created_at}]` |
| 8 | `DELETE /api/v1/app-tenants/{id}/api-keys/{key_id}` | 폐기. 다른 테넌트 키 번호면 404 | 204 |
| 9 | `GET /api/v1/app-tenants/{id}/usage?from=YYYY-MM&to=YYYY-MM` | 그 테넌트 DB 에서 그 달 입력, 출력 토큰(`usage_logs` 합)과 소비앱이 시작한 워크플로우 실행 수, 실패 수(`workflow_runs` 의 `workflow_id` 있고 `parent_run_id` 없는 줄, 실패는 `status='failed'`). 대화 실행과 하위 실행은 세지 않는다. 기간을 비우면 이번 달 하나. 12달까지 | 200 `{tenant_id, months: [{year_month, input_tokens, output_tokens, workflow_runs, workflow_failed}]}`. 정지한 테넌트는 테넌트 DB 연결을 내려 두어 네 칸이 null 이다 |

- 키가 없거나 모르는 키(폐기한 키, 삭제한 회사의 키 포함)면 403 이고 본문은 `{"timestamp", "status":403, "error":"Forbidden", "path"}` 이다. 인증 없는 요청을 403 으로 돌려주는 플랫폼 공통 동작이다. 회사 준비 키가 아닌 주체도 403.
- 창구가 돌려주는 오류는 본문 `{"success":false,"error":"<코드>"}` 이다. 인증 단계 거절(403 `tenant_prepare_key_scope`, 403 `tenant_suspended`)은 본문 `{"status":"ERROR","message":"<코드>"}` 이다.
- 만들기 중 테넌트 DB 준비가 실패하면 지금처럼 되돌리고 500 `tenant_provision_failed` 다. 다시 부르면 처음부터 만든다.
- 누가(키 앞자리, 소비앱), 무엇을, 어느 테넌트에 했는지 구조화 기록 `[AUDIT][APP_TENANT]` 을 남긴다(BIZ-020, 플랫폼 경로라 CR-096 과 같은 방식).

### 5.2 테넌트 ID 형식 (BIZ-322)

- 회사 준비 창구: `^[a-z][a-z0-9_]{2,49}$`. DB 이름 `aimbase_<tenant_id>` 가 PostgreSQL 이름 한계(63바이트) 안에 들고, SQL 에 붙는 값이 따옴표를 깨지 못한다.
- 플랫폼 창구: 이미 있는 대문자, 하이픈 ID(59 `axopm_companyA`, `shopai-store-a`)를 위해 `^[A-Za-z][A-Za-z0-9_-]{2,49}$`. 59 와 로컬 master 의 테넌트 ID 가 모두 이 형식 안이다(2026-12-04 조회). 하이픈은 DB 이름을 큰따옴표로 감싸 쓰므로 따옴표를 깨지 못한다.
- bp-office 는 회사 ID(UUID)의 하이픈을 빼고 소문자로 앞에 `c_` 를 붙인다(34자). `companies.aimbase_company_ref`(100자)에 들어간다.

### 5.3 관리자 사용자

회사 준비 창구로 만든 테넌트는 관리자 사용자와 사용자-테넌트 대응을 만들지 않고 `admin_email` 을 비운다. 기본 역할과 정책 시드는 그대로 넣는다. 그 테넌트 일은 테넌트 키로만 한다. 플랫폼 관리자가 들여다볼 일은 임퍼소네이션(CR-096)으로 한다.

### 5.4 정지한 테넌트 키의 거절 (BIZ-323)

테넌트에 묶인 API 키로 들어온 요청은 인증 단계에서 키의 테넌트 상태를 본다. `active` 가 아니면 403 본문 `{"status":"ERROR","message":"tenant_suspended"}` 로 끊고 테넌트 DB 에 가지 않는다. 지운 테넌트의 키는 테넌트와 함께 지워져 모르는 키와 같이 403 이다(5.1). 키는 있는데 테넌트 행이 없으면 401 로 끊는다(외래키로 생기지 않지만 막아 둔다). 공용 실행기 도구 표(5.5)도 같다. 이미 돌고 있던 실행은 이 건에서 건드리지 않는다.

### 5.5 소비앱 공용 실행기와 회사 계정 폴더 (PRD-676, BIZ-324)

공용 실행기 지정:

- master `app_shared_runners` (V100, 6절). 플랫폼 관리자가 정한다.

| 순번 | 요청 | 하는 일 |
|---|---|---|
| 1 | `GET /api/v1/platform/app-shared-runners` | 목록. 실행기 키는 싣지 않는다 `[{domain_app, agent_name, host_tenant_id, created_at, updated_at}]` |
| 2 | `PUT /api/v1/platform/app-shared-runners/{domain_app}/{agent_name}` 본문 `{host_tenant_id, runner_api_key}` | 만들거나 바꾼다. host 테넌트가 없으면 404. 응답은 1 의 한 줄 |
| 3 | `DELETE /api/v1/platform/app-shared-runners/{domain_app}/{agent_name}` | 지운다. 204 |

실행기 찾기:

- CLI 연결(`anthropic-cli`, `codex-cli`)이 `config.agent_name` 으로 실행기를 찾을 때 자기 테넌트 등록을 먼저 본다. 있으면 지금과 같다.
- CLI 허용 테넌트 설정 `llm.anthropic-cli.enabled-tenants` 는 그대로 본다. 목록이면 회사 테넌트를 넣어야 연결 확인과 연결을 고르지 않은 대화의 기본 연결 찾기가 된다. 59 는 `*`(2026-12-04 확인)라 넣을 것이 없다.
- 없으면 자기 테넌트의 `domain_app` 과 그 `agent_name` 으로 공용 실행기 지정을 보고, host 테넌트의 등록에서 활성 실행기를 찾는다. 이것이 공용 경로다. 지정도 없으면 지금처럼 `cli_agent_offline:agent-name=`.
- host 테넌트 자신(bp_office)은 자기 등록이 있으므로 지금과 같다.

공용 경로에서 api 가 실행기에 보내는 것:

| 칸 | 값 |
|---|---|
| 실행기 키 | 공용 실행기 지정의 키. 연결 config 의 `runner_api_key` 는 쓰지 않는다 |
| `company_account` | 요청한 회사 테넌트 ID. 연결 config 의 `config_dir` 는 쓰지 않는다 |
| `run_id` | `<테넌트 ID>:<대화 번호>`. 두 회사가 같은 대화 번호를 써도 일꾼이 섞이지 않는다 |
| `mcp_tenant_token` | 요청한 회사 테넌트에 묶인 서명 토큰(아래) |

실행기 쪽:

- 회사 계정 폴더 기준: `aimbase.runner.company-claude-base`(기본 `/home/appuser/.company-accounts/claude`), `aimbase.runner.company-codex-base`(기본 `/home/appuser/.company-accounts/codex`). 폴더는 `<기준>/<company_account>` 이고 없으면 700 으로 만든다. `company_account` 는 BIZ-322 회사 준비 형식이어야 하고 아니면 400 `company_account_invalid`. `config_dir` 와 함께 오면 400 `company_account_with_config_dir`.
- 회사 계정 폴더의 1년 토큰 넣기와 Codex 로그인은 `token-managed-by` 와 상관없이 받는다(4절 5).
- `DELETE /v1/company-accounts/{company_account}` 는 그 회사의 Claude, Codex 계정 폴더를 지운다. 없으면 그대로 204. 그 회사 일꾼이 떠 있으면 먼저 닫는다.
- `company_account` 가 오면 `mcp_tenant_token` 도 와야 한다. 없으면 400 `mcp_tenant_token_required` 이고 일꾼을 띄우지 않는다.
- `mcp_tenant_token` 이 있으면 CLI 에 넣는 MCP 설정에서 Aimbase 서버 항목(`aimbase-server` 항목과 주소의 scheme, host, port 가 같은 항목. 스킬, 데이터 통로 항목 포함)의 `Authorization` 을 `Bearer <토큰>` 으로 바꾸고 `X-API-Key`, `X-Aimbase-Agent-Id` 를 뺀다. 실행기 자기 키와 등록 번호는 그 CLI 에 넘기지 않는다. MCP 설정을 읽지 못하면 일꾼을 띄우지 않는다. Claude 일꾼과 Codex 일꾼이 같다.
- 같은 실행 번호의 다음 턴은 지금 일꾼의 토큰 기한이 1시간보다 많이 남았으면 그 일꾼을 그대로 쓴다(api 는 부를 때마다 토큰을 새로 만든다). 1시간 안이거나 토큰이 한쪽에만 있으면 일꾼을 닫고 새로 띄우고, 새 일꾼의 첫 턴에 지난 대화 전체를 넣는다(CR-173).

도구 토큰(서버):

- `JwtProvider` 가 만드는 JWT. `type=runner_mcp`, `tenant_id`, `agent_name`, `role=admin`, 기한은 런타임 설정 `cli.shared-runner.mcp-token-ttl-hours`(기본 24, V100 시드).
- 이 토큰은 `/mcp`, `/mcp/**`, `/mcp-skills/**`, `/mcp-data/**` 에서만 받는다. 다른 경로면 401. 받으면 그 테넌트로 정한다. 테넌트가 정지면 403(5.4).
- 공용 경로에서만 싣는다. 자기 테넌트 실행기 경로는 지금처럼 싣지 않는다.

Claude 계정 연결 순서(bp-office):

1. 회사 키로 `POST /api/v1/connections`(`name`, `type=llm`, `adapter=anthropic-cli`, `config={agent_name: cli-runner-bp-office, model}`)
2. 회사 관리자가 자기 Claude 계정으로 `claude setup-token` 을 쳐 받은 1년 토큰을 bp-office 화면에 붙여 넣고, bp-office 가 회사 키로 `PUT /api/v1/connections/{id}/account-token` 본문 `{token}`(CR-196). 공용 경로면 api 가 실행기에 `company_account` 로 넘긴다
3. `POST /api/v1/connection-groups` 로 연결 묶음

GPT(Codex) 계정 연결 순서는 1 의 `adapter=codex-cli` 뒤 5.6.

### 5.6 Codex 기기 코드 로그인 창구 (PRD-677)

실행기:

| 순번 | 요청 | 하는 일 |
|---|---|---|
| 1 | `POST /v1/codex-login` 본문 `{config_dir, company_account, by}` | 그 계정 폴더를 `CODEX_HOME` 으로 `codex login --device-auth` 를 띄운다. 출력에서 주소와 코드를 30초 안에 읽어 `{login_id, verification_url, user_code, expires_at}` 를 돌려준다. 같은 폴더에 기다리는 로그인이 있으면 그것을 끝내고 새로 띄운다. `company_account` 가 아닌 폴더는 `token-managed-by=platform` 이면 `by=platform` 만 받는다(409 `account_token_platform_managed`) |
| 2 | `GET /v1/codex-login/{login_id}` | `{login_id, state, expires_at}`. `state` 는 `WAITING`, `DONE`(프로세스가 0 으로 끝남), `FAILED`(그 밖으로 끝남), `EXPIRED`(기한 지남, 프로세스를 끝냄). 끝난 기록은 1시간 둔다. 없으면 404 |

`expires_at` 은 띄운 때부터 런타임 설정이 아닌 실행기 설정 `aimbase.runner.codex-login-timeout-seconds`(기본 900, Codex 기기 코드 유효 시간)다.

api:

| 순번 | 요청 | 하는 일 |
|---|---|---|
| 1 | `POST /api/v1/connections/{id}/codex-login` | `codex-cli` 연결이고 `config.agent_name` 이 있어야 한다(아니면 400 `codex_login_not_server_runner`). 실행기 찾기(5.5)로 실행기와 폴더를 정해 실행기 1 을 부른다. `by` 는 임퍼소네이션이면 `platform`, 아니면 `tenant` |
| 2 | `GET /api/v1/connections/{id}/codex-login/{login_id}` | 실행기 2 를 그대로. 없으면 404 `codex_login_not_found` |

테넌트 관리자 권한(ADMIN, SUPER_ADMIN, 테넌트 키). 실행기가 꺼져 있으면 503 `cli_runner_unreachable:AGENT_OFFLINE:`. 실행기가 codex 를 띄우지 못하면 502 `codex_login_start_failed`, 실행기의 400, 409 는 그 코드 그대로. 코드와 주소는 응답에만 싣고 기록에는 `login_id`, 폴더, 결과만 남긴다. 감사 기록(BIZ-020)은 누가, 어느 연결, 결과.

bp-office 화면이 주소와 코드를 보여 주고 회사 관리자가 자기 ChatGPT 계정으로 승인한 뒤 bp-office 가 2 를 물어 `DONE` 을 확인한다.

## 6. 데이터

| 순번 | 어디 | 무엇 |
|---|---|---|
| 1 | master `api_keys` | 표는 그대로. `scope.tenant_prepare=true` 를 처음으로 읽는다 |
| 2 | master `app_shared_runners` (V100) | `domain_app VARCHAR(50)`, `agent_name VARCHAR(100)`, `host_tenant_id VARCHAR(100)` (tenants 참조), `runner_api_key TEXT`, `created_at`, `updated_at` TIMESTAMPTZ. 기본 키 `(domain_app, agent_name)` |
| 3 | master `global_config` (V100) | `cli.shared-runner.mcp-token-ttl-hours` = 24 |
| 4 | master `tenants` | 표는 그대로. 회사 준비 창구로 만든 행은 `admin_email` 이 비고 `domain_app` 이 키의 소비앱 |

## 7. 영향 범위

- 서버 api: 인증 필터(회사 준비 키, 정지 테넌트, 도구 토큰), 보안 설정, 새 컨트롤러 둘(회사 준비, 공용 실행기 지정), 온보딩(관리자 사용자 생략, ID 형식), CLI 어댑터의 실행기 찾기와 실행기 요청 칸, 1년 토큰 서비스(CR-196)의 폴더 결정, Codex 로그인 서비스
- 실행기: aimbase-agent(회사 계정 폴더, 1년 토큰 넣기의 회사 폴더, Codex 로그인 API), cli-runner(Claude, Codex 일꾼의 MCP 인증 머리글 바꾸기, 토큰 기한에 따른 일꾼 다시 띄우기)
- 59 배포: api, bp-office 실행기(회사 계정 볼륨 `./company-accounts` 추가), master V100, 공용 실행기 지정 한 줄, bp-office 회사 준비 키 하나
- 문서: API 가이드(회사 준비 창구, 정지 거절, Codex 로그인, 공용 실행기 연결 등록), 운용 가이드(회사 준비 키 발급, 공용 실행기 지정)
- CR-215: 겹치는 파일 없음(ConnectionController, ConnectionSecretMasker, DataChannelTools, LlmCallStepExecutor 는 고치지 않는다). 공용 경로의 회사 DB 조회 도구도 도구 토큰으로 회사 테넌트에서 돈다

## 8. 범위 밖

- 워크플로우 등록: 회사 키로 지금 창구를 부른다(2절 15)
- AI 작업 결과에 회사 ID 싣기: 요청서가 요청하지 않음
- 회사 시스템 연결 등록과 연결 시험: CR-215
- 해지 뒤 90일 보관: bp-office 가 90일 뒤 삭제를 부른다. Aimbase 는 부른 때 지운다
- 회사 준비 키, 공용 실행기 지정을 플랫폼 화면에서 다루는 칸: 서비스마다 한 번 만드는 값이라 API 로 한다
- 정지한 테넌트의 로그인 토큰과 위젯 토큰 거절: bp-office 는 테넌트 키만 쓴다
- 비밀값 암호화: 4절 7
- 기존 소비앱 관리 창구 `/api/v1/apps/{appId}/tenants/**`(AppAdminController)는 로그인만 보고 역할을 보지 않는다(SecurityConfig `/api/v1/apps/**` authenticated). 59 는 apps 표가 비어 쓰이지 않는다. 이 CR 에서 고치지 않고 별건 CR 후보로 올린다

## 예외·경계 상황

| 순번 | 질문 | 이 CR 에서 그때 어떻게 되나 | 시험항목 |
|---|---|---|---|
| 1 | 취소, 보류, 다시 연 것, 만료된 것, 이미 끝난 것이 들어오면 | 정지한 회사 키로 대화, 워크플로우, 연결 등록을 부르면 403 `tenant_suspended` 이고 테넌트 DB 에는 아무것도 남지 않는다. 다시 사용하면 같은 키로 다시 된다. 삭제한 회사 키는 키가 지워져 모르는 키와 같이 403. 이미 정지한 회사를 다시 정지하면 200 이고 상태 그대로. 만료된 Codex 로그인은 `EXPIRED` 이고 프로세스가 남지 않는다. 지운 회사의 계정 폴더(1년 토큰, Codex 로그인 파일)는 실행기에서도 지워진다 | IT-39-005, IT-39-006, IT-39-013, IT-39-015 |
| 2 | 값이 비었거나 0 이거나 아직 없으면 | `plan` 이 없으면 기본 플랜. 사용량 기간이 없으면 이번 달 한 줄이고 쓴 것이 없으면 0. 회사 계정 폴더가 아직 없으면 실행기가 만든다. 토큰을 넣기 전 회사 연결로 대화하면 `cli_account_token_missing:<회사 폴더>` 로 실패한다(CR-196 그대로). tenant_id 가 형식 밖이면 400 이고 아무것도 만들지 않는다 | IT-39-002, IT-39-008, IT-39-009 |
| 3 | 두 사람이나 두 기기가 같은 것을 동시에 하면 | 같은 tenant_id 만들기가 동시에 두 번 오면 하나만 만들고 다른 하나는 이미 있음(200 created=false) 또는 진행 중 실패(500 뒤 다시 부르면 200 created=false)다. 같은 회사 폴더에 Codex 로그인이 겹치면 앞의 것을 끝내고 뒤의 것만 기다린다. 같은 폴더 1년 토큰 넣기는 CR-196 의 폴더 잠금으로 차례로 된다 | IT-39-003, IT-39-013 |
| 4 | 연결이 끊기거나 같은 요청이 두 번 오면 | bp-office 가 만들기를 다시 부르면 200 created=false 로 다음 단계로 간다. 키 발급을 다시 부르면 새 키가 하나 더 생긴다(원문은 한 번만 주므로). bp-office 는 앞 키 목록을 보고 쓰지 않는 키를 폐기한다. 실행기가 꺼져 있으면 토큰 넣기와 Codex 로그인은 503 이고 아무것도 바뀌지 않는다. 삭제가 중간에 멈춰 테넌트 줄이 남으면 다시 부를 때 끝까지 지운다 | IT-39-003, IT-39-007 |
| 5 | 같은 데이터를 쓰는 다른 화면, 다른 CR 은 어떻게 되나 | 플랫폼 테넌트 화면은 회사 준비 창구로 만든 테넌트도 그대로 보이고 관리자 칸이 빈다. bp_office 테넌트 자신의 연결과 실행기 경로는 바뀌지 않는다. 플랫폼 관리 1년 토큰 화면(CR-196)은 회사 폴더 줄도 보인다. CR-215 회사 DB 조회 도구는 공용 경로에서 도구 토큰의 회사 테넌트로 돈다 | IT-39-011, IT-39-014 |
| 6 | 실제 기기 화면 크기(태블릿, 좁은 PC 폭)에서 어떻게 보이나 | 해당 없음: 화면을 고치지 않는다 | - |
| 7 | 상대 서버와 맞춘 약속은 몇 판이고, 바뀌면 어디가 따라 바뀌나 | bp-office CR-067 요청서(703b746e)에 대한 회신 1판(11절). 창구 경로, 응답 칸, 오류 코드가 바뀌면 API 가이드와 bp-office `adapter/aimbase` 가 같이 바뀐다 | IT-39-001 |
| 8 | 이 CR 이 따라야 하는 기존 규칙(업무 규칙 번호, 상태 전이, 계약, 승인 문구)은 무엇이고 그대로 되나 | BIZ-024: 회사 준비 창구와 공용 실행기 지정은 master 만 본다(사용량의 실행 수만 그 테넌트 DB). BIZ-003: 회사마다 DB 가 따로다. T1-5 Tenant: `active` 와 `suspended` 사이만 오가고 `deleted` 는 끝이다. BIZ-020: 만들기, 정지, 다시 사용, 삭제, 키 발급, 폐기, 토큰 넣기, Codex 로그인에 감사 기록이 남는다. BIZ-283, BIZ-284(CR-196): 토큰 값은 어디에도 남지 않는다. BIZ-308: Codex 일꾼 봉인은 그대로다. 승인 문구 「회사 사이 자료가 섞이지 않는지 시험에 넣어 주세요」: 9 ~ 12 | IT-39-004, IT-39-005, IT-39-015 |
| 9 | 회사 A 키로 회사 B 테넌트의 연결, 워크플로우, 실행, 대화를 볼 수 있나 | 볼 수 없다. 키의 테넌트가 A 로 정해지고 `X-Tenant-Id: B` 머리글을 붙여도 A 다. 회사 준비 창구도 A 키로는 403 | IT-39-010 |
| 10 | 공용 실행기에서 회사 A 의 CLI 가 부르는 Aimbase 도구가 B 나 bp_office 의 자료를 보나 | 보지 않는다. 도구 토큰이 A 테넌트로 정해 A 의 자료만 나온다. 실행기 자기 키는 A 의 CLI 에 넘어가지 않는다 | IT-39-011 |
| 11 | 회사 A 와 B 가 같은 대화 번호를 보내면 같은 일꾼, 같은 계정 폴더, 같은 작업 폴더를 쓰나 | 쓰지 않는다. 실행 번호가 테넌트 ID 로 나뉘고 계정 폴더가 회사마다 다르다. 대화 작업 폴더도 `chat/<테넌트 ID>/<대화 번호>` 로 나뉜다(모든 테넌트의 새 대화, 이미 있는 대화는 저장된 폴더 그대로). A 의 대화 기록 파일은 A 폴더에만 생긴다 | IT-39-012 |
| 12 | 회사 A 가 B 의 계정 폴더에 토큰을 넣거나 B 계정으로 돌릴 수 있나 | 없다. 공용 경로의 폴더는 요청한 테넌트 ID 로만 정해지고 연결 config 의 `config_dir` 는 쓰이지 않는다. 실행기는 기준 밖 폴더와 형식 밖 이름을 거절한다 | IT-39-012 |
| 13 | bp-office 소비앱 키로 다른 소비앱(예 lexflow) 테넌트를 만들거나 지울 수 있나 | 없다. 목록에 나오지 않고 하나 조회, 정지, 삭제, 키 발급이 404, 같은 ID 만들기는 409 `tenant_id_taken` | IT-39-004 |

## 9. 시험

### 9.1 단위시험 (T3-5)

| TC | 대상 | 확인 |
|---|---|---|
| TC-APPT-001 | 회사 준비 창구 | 만들기 201, 같은 소비앱 다시 만들기 200 created=false, 다른 소비앱 409, 형식 밖 400 |
| TC-APPT-002 | 회사 준비 창구 | 다른 소비앱 테넌트 조회, 정지, 삭제, 키 발급이 404. 목록은 자기 소비앱만 |
| TC-APPT-003 | 온보딩 | 관리자 사용자 없이 만들면 users, user_tenant_map 에 행이 없고 역할과 정책 시드는 있다 |
| TC-APPT-004 | 테넌트 ID 형식 | 회사 준비 형식과 플랫폼 형식의 통과, 거절 경계(길이 3, 50, 51, 대문자, 하이픈, 따옴표) |
| TC-APPT-005 | 사용량 | 기간 없음, 12달 넘음 400, 정지한 테넌트의 실행 칸 null |
| TC-APPT-006 | 테넌트 삭제 | 키(꺼진 키 포함), 구독, 사용량 요약을 먼저 지워 테넌트 줄까지 지운다. 다른 테넌트 것은 그대로. 구독과 테넌트 DB 가 이미 없는 반쪽 테넌트도 다시 부르면 지워진다. 회사 계정 폴더 지우기를 테넌트 삭제보다 먼저 부른다 |
| TC-AUTH-217-001 | API 키 인증 | 회사 준비 키가 다른 경로면 403, 정지한 테넌트 키 403 `tenant_suspended`, 테넌트 행이 없는 테넌트 키 401(막아 둠) |
| TC-AUTH-217-002 | 도구 토큰 | `/mcp` 에서 테넌트가 토큰 테넌트로 정해짐, `/api/v1/**` 에서 401, 정지 테넌트 403 |
| TC-RUNROUTE-001 | 실행기 찾기 | 자기 등록 먼저, 없으면 공용 지정, 지정도 없으면 offline. 공용이면 실행기 키, 회사 폴더, 실행 번호 접두사, 도구 토큰이 실린다 |
| TC-RUNROUTE-002 | 1년 토큰 서비스 | 공용 경로 연결의 넣기가 `company_account` 와 `by=tenant` 로 간다 |
| TC-RUNROUTE-003 | 대화 작업 폴더 | 두 테넌트가 같은 대화 번호를 써도 작업 폴더가 `chat/<테넌트>/<대화>` 로 나뉜다. 테넌트 ID 상위 참조는 잡지 않는다 |
| TC-RUN-217-001 | 실행기 회사 폴더 | 기준 아래 폴더 만들기 700, 형식 밖 이름 400, `config_dir` 와 함께 400, platform 관리 실행기에서도 회사 폴더 토큰 넣기, 회사 폴더 지우기(없으면 204) |
| TC-RUN-217-002 | 실행기 MCP 머리글 | 도구 토큰이 있으면 Aimbase 서버 항목의 Authorization 이 Bearer 토큰이고 실행기 키가 없다. 다른 MCP 항목은 그대로. Claude, Codex 둘 다 |
| TC-RUN-217-003 | 실행기 일꾼 | 같은 실행 번호의 새 토큰이 오고 옛 토큰 기한이 1시간 안이거나 토큰이 한쪽에만 있으면 일꾼을 새로 띄우고, 1시간보다 많이 남았으면 그 일꾼을 그대로 쓴다 |
| TC-CODEXLOGIN-001 | Codex 로그인 | 가짜 codex 출력에서 주소와 코드 읽기, 0 으로 끝나면 DONE, 아니면 FAILED, 기한 지나면 EXPIRED 와 프로세스 끝, 같은 폴더 다시 부르면 앞 것 끝. 끝낼 때 그 아래 프로세스까지 끝낸다(npm 으로 깐 codex 는 node 아래에서 실제 codex 가 돈다) |
| TC-CODEXLOGIN-002 | Codex 로그인 api | codex 연결이 아니거나 agent_name 이 없으면 400, 자기 실행기면 연결 폴더, 공용이면 회사 폴더와 host 키, 실행기 500 `codex_login_start_failed` 는 502 같은 코드, 409 그대로, 꺼짐 503, 없는 로그인 404 |

### 9.2 통합 시험항목

영역 39 「회사 준비 창구와 회사별 AI 연결」 `tools/testbook/items/items_39.py` IT-39-001 ~ IT-39-015.

## 10. 반영 기록

| 시각 | 무엇 |
|---|---|
| 2026-12-04 06:59 | 발번, 착수 |
| 2026-12-04 07:04 | 규모 대, 소비앱 공용 실행기 승인(컨타 위임) |
| 2026-12-04 | 설계 1.0(T1, T3, 시험항목) |
| 2026-12-04 | 구현(api 회사 준비 창구, 정지 거절, 도구 토큰, 공용 실행기 경로, Codex 로그인. 실행기 회사 계정 폴더, MCP 인증 바꾸기, 일꾼 다시 띄우기). 단위시험 platform-core, cli-runner, aimbase-agent 전체 통과 |
| 2026-12-04 | 설계 1.1: 사용량 토큰을 비어 있는 master 요약 표 대신 테넌트 DB 사용 기록에서 셈, 실행 수에서 대화와 하위 실행 뺌, 오류 코드를 응답 본문 `error` 에 실음, 대화 작업 폴더를 `chat/<테넌트>/<대화>` 로 나눔, 토큰 없는 회사 요청 거절, MCP 머리글에서 등록 번호 빼기, 일꾼은 이어하기가 아니라 새로 띄우고 지난 대화 전체를 넣음(CR-173), Codex 로그인 오류 코드, AppAdminController 권한 구멍을 범위 밖 별건으로 |
| 2026-12-04 | 설계 1.2: 테넌트 삭제가 키가 남은 테넌트에서 외래키로 멈추던 것을 고침(키, 사용량 요약 줄을 먼저 지움, 플랫폼 삭제도 같이 고쳐짐). 회사 계정 폴더 지우기를 테넌트 삭제보다 먼저 부름. 지운 회사 키, 폐기한 키, 인증 없음은 401 이 아니라 플랫폼 공통 403 으로 적음(로컬 호출로 확인). Codex 로그인을 끝낼 때 node 만 끝나고 실제 codex 가 남던 것을 고침(아래 프로세스까지 끝냄, 실제 codex 로 두 번 띄워 확인) |
| 2026-12-04 09:42 | 59 반영(dev ed7aca53, CR-215, CR-216 포함): api(master V100 적용), bp-office 실행기(회사 계정 폴더 700 appuser), 실행기 전체 9개 정상. 공용 실행기 지정 bp_office, cli-runner-bp-office. bp_office 회사 준비 키 발급(원문은 서버 파일에만). 시험 회사 c_cr217_smoke 로 만들기 201, 회사 키, 회사 연결, 대화가 회사 폴더(700)에서 토큰 없음 503, 삭제 204, 지운 회사 키 403, 회사 폴더 없어짐을 보고 지움 |

## 11. 요청서 회신 (bp-office CR-067 4절)

1. 회사 준비 권한: 소비앱 회사 준비 키(5.1). 플랫폼 관리자가 bp-office 용으로 한 번 발급해 bp-office 서비스 운영 서버 설정에 넣는다. 창구 `/api/v1/app-tenants`, 요청과 응답, 오류 코드는 5.1 표
2. 3절 3: 관리자 사용자를 만들지 않으므로 adminEmail, initialAdminPassword 는 보내지 않는다(5.3). 3절 4: 연결과 연결 묶음은 회사 키로 지금 창구를 부르고, Claude 는 1년 토큰 넣기, GPT 는 Codex 기기 코드 로그인 창구로 그 회사 계정을 붙인다(5.5, 5.6). 3절 5: `^[a-z][a-z0-9_]{2,49}$`, 권장 `c_` + 하이픈 뺀 UUID 소문자 34자(5.2)
3. 정지한 테넌트 키로 오는 요청은 403 `{"status":"ERROR","message":"tenant_suspended"}`(5.4)
4. 테넌트에 묶인 API 키로 `POST /api/v1/workflows` 를 부를 수 있다(2절 15, 구현 때 로컬 호출로 확인). 회사 키로 `/api/v1/**` 를 부를 때도 `X-Tenant-Id: <그 회사 tenant_id>` 머리글을 붙인다. 없으면 400 이다. 다른 회사 ID 를 넣어도 키의 회사로 정해진다
5. CR-217 은 dev ed7aca53 에 있고 59 에 2026-12-04 09:42 반영했다. bp_office 회사 준비 키 원문은 59 서버 `~/aimbase/secrets/bp-office-prepare-key`(권한 600)에만 있다. 공용 실행기 지정은 `bp_office` 소비앱, `cli-runner-bp-office` 실행기, host `bp_office` 다
