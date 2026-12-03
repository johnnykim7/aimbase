# 3PL 담당 Aimbase 인계서

> 작성: 2026-12-02 | 대상: 3PL 소비앱(bp-wms, bp-wes, bp-3plgw) 담당 | 기준: 각 저장소 origin/main(bp-wms 65f08886, bp-wes 01d76682, bp-3plgw 724090e)과 운영 3PL 서버 실제 설정

## 한눈에 보기

1. 3PL 소비앱의 AI 기능은 운영 3PL 서버(`chaws`)에 있는 Aimbase 를 호출합니다.
2. AI 기능은 11개이며, 이 중 운영에서 프롬프트를 사용하는 기능은 8개입니다(1절).
3. 프롬프트는 기능마다 있는 곳이 다르고, 있는 곳에 따라 고치는 방법이 네 가지로 나뉩니다(2절).
4. 기능별 프롬프트 위치와 고치는 순서는 3절(bp-wes), 4절(bp-wms), 5절(bp-3plgw)에 있습니다.
5. 프롬프트를 고칠 때는 개발기(59)에서 먼저 확인한 뒤 운영에 반영합니다.

## 용어

| 순번 | 용어 | 뜻 |
|---|---|---|
| 1 | 소비앱 | Aimbase 를 호출하여 AI 기능을 사용하는 서비스(bp-wms, bp-wes, bp-3plgw) |
| 2 | 프롬프트 | AI 에게 역할, 할 일, 답 형식을 지시하는 글 |
| 3 | 자리표시자 | 프롬프트 안의 `{{이름}}` 부분. 호출할 때 실제 값으로 바뀝니다 |
| 4 | 워크플로우 | Aimbase 에 등록하는 처리 순서 정의(JSON). 단계마다 프롬프트를 둘 수 있습니다 |
| 5 | 연결 | Aimbase 가 AI 를 호출하는 설정 단위. 실행기, 계정, 모델이 정해져 있습니다 |
| 6 | 연결 안내문 | 연결 설정에 저장해 두는 프롬프트(`system_prompt_override`). 소비앱이 프롬프트를 보내지 않을 때 사용됩니다 |
| 7 | 연결 묶음 | 여러 연결을 한 그룹으로 지정하여 차례로 사용하는 설정. 한 계정이 사용 한도에 도달하면 다음 계정이 처리합니다 |
| 8 | 실행기 | Claude CLI 를 기동하여 질문을 처리하는 Aimbase 쪽 프로그램 |
| 9 | 테넌트 | 소비앱 하나에 해당하는 Aimbase 사용 단위. 테넌트마다 DB 가 따로 있습니다 |

## 1. AI 기능

| 순번 | 소비앱 | 기능 | 사용 위치 | 프롬프트 |
|---|---|---|---|---|
| 1 | bp-wes | CS 1단계 판별 | 슬랙 CS 채널 문의 접수 시 자동 | 있음(3-1) |
| 2 | bp-wes | CS 2단계 조회 초안 | 1단계 결과 조회가 필요한 문의, CS 상세 [AI 초안 다시 만들기] | 있음(3-2) |
| 3 | bp-wes | CS 초안 다시 쓰기 | 2단계 초안에 내부 용어가 남았을 때 자동 | 있음(3-3) |
| 4 | bp-wes | CS 상세 AI 대화 | BO2 CS 문의 상세 화면의 AI 질문 칸 | 있음(3-4) |
| 5 | bp-wes | 화면 AI 단추 | BO2 관리자 화면 공통 틀의 AI 단추(권한 `WES_AI_R`) | 있음(3-5) |
| 6 | bp-wes | 무전 받아 적기 | 현장 무전(PTT) 음성을 글로 변환 | 없음 |
| 7 | bp-wms | 차수 편성 AI | 출고 [차수 추천]과 정기 추천 | 있음(4-1) |
| 8 | bp-wms | 재배치 계획 AI 대화 | 재배치 계획 화면의 질문 | 있음(4-2) |
| 9 | bp-wms | 현장 음성 생성 | 검수대, 분류대 등 현장 화면 안내 음성 | 없음(4-3) |
| 10 | bp-wms | 현장 오류 신고 받아 적기 | 현장 오류 신고 녹음을 글로 변환 | 없음 |
| 11 | bp-3plgw | 품고 변경 수리 | 품고 API, 화면 변경 감지 시 자동 | 있음(5절) |

다음 기능은 소스에 있으나 운영에서는 꺼져 있습니다. 켜려면 연결 또는 워크플로우 등록과 소비앱 환경값 설정이 필요하며, Aimbase 개발 담당과 협의합니다.

| 순번 | 소비앱 | 기능 | 꺼진 이유 | 프롬프트 위치 |
|---|---|---|---|---|
| 1 | bp-wes | 일일 운영 브리핑 | 환경값 `BRIEFING_ACTIVE_ENABLED=false` | 소스 `BriefingPromptBuilder.java` |
| 2 | bp-wes | 사진, 영상 판독 | 운영 Aimbase 에 판독용 연결 없음 | bp-wes DB `vision_prompt` |
| 3 | bp-wms | 현장 오류 신고 AI 조사 | 환경값에 연결 지정 없음 | bp-wms DB 정책 `FIELD_ISSUE_AI` |
| 4 | bp-wms | 합포 묶음 방식 판단 | 운영 Aimbase 에 워크플로우 미등록 | bp-wms `docs/자산/aimbase/wave-method-opinion-workflow.json` |
| 5 | bp-wms | 편성 계산 규칙 조합 추천 | 운영 Aimbase 에 워크플로우 미등록 | bp-wms `docs/자산/aimbase/wave-forecast-recommend-workflow.json` |

## 2. 프롬프트를 고치는 네 가지 방법

| 순번 | 프롬프트가 있는 곳 | 고치는 방법 | 적용 시점 | 해당 기능 |
|---|---|---|---|---|
| 1 | 소비앱 소스의 프롬프트 파일 | 소스 수정, dev 병합, 59 확인, main 병합(GitHub Actions 가 운영 배포) | 운영 배포 후 | bp-wes 기능 1~5 |
| 2 | 소비앱 DB 설정(공통코드, 정책) | 소비앱 관리 API 로 값 수정 | 다음 호출부터 즉시 | bp-wes 후보 목록, 조회 횟수, 내부 용어 목록. bp-wms 현장 음성 읽기 사전 |
| 3 | Aimbase 워크플로우 정의(JSON) | JSON 수정, 저장소 병합, 운영 Aimbase 에 재등록 | 재등록 후 새 실행부터 | bp-wms 차수 편성 AI, bp-3plgw 품고 변경 수리 |
| 4 | Aimbase 연결 안내문 | 원문 파일 수정, 저장소 병합, 운영 Aimbase 연결에 반영 | 반영 후 새 대화부터 | bp-wms 재배치 계획 AI 대화 |

공통 주의 사항은 다음과 같습니다.

1. 프롬프트가 정한 답 형식(JSON 칸 이름, 머리표)은 소비앱 소스가 읽는 형식과 맞아야 합니다. 형식을 바꾸면 소비앱 소스도 함께 고칩니다.
2. 자리표시자 이름을 바꾸거나 지우면 값이 채워지지 않습니다. 자리표시자는 그대로 두고 문장만 고칩니다.
3. 3, 4 방법은 소비앱을 다시 배포하지 않습니다. 원문 파일은 저장소에 병합하여 운영에 반영된 내용과 저장소 내용이 같도록 유지합니다.

## 3. bp-wes

### 3-1~3-5. 기능별 프롬프트

프롬프트 파일은 모두 bp-wes 저장소 `backend/src/main/resources/prompts/` 에 있습니다. 프로그램이 기동할 때 한 번 읽으므로 파일을 고친 뒤에는 운영 배포가 필요합니다.

| 순번 | 기능 | 프롬프트 파일 | 내용 요지 | 자리표시자 |
|---|---|---|---|---|
| 3-1 | CS 1단계 판별 | `cs-triage.md` | 슬랙 문의 한 건을 읽고 문의 여부, 문의 유형, 처리 방향, 담당 파트, 식별값, 조회 필요 여부를 JSON 으로 답합니다. DB 는 조회하지 않습니다 | `{{CATEGORIES}}`, `{{PART_TAGS}}` |
| 3-2 | CS 2단계 조회 초안 | `cs-lookup.md`, `cs-db-guide.md`, `cs-status-labels.md`, `cs-customer-writing.md` | 운영 DB 를 읽기 전용 계정 `wes_cs_ai` 로 조회하여 확인한 사실과 고객사 답변 초안을 JSON 으로 답합니다. 초안은 담당자가 검토한 뒤 보냅니다 | `{{DB_GUIDE}}`, `{{CUSTOMER_WRITING}}`, `{{STATUS_LABELS}}`, `{{QUERY_BUDGET}}` |
| 3-3 | CS 초안 다시 쓰기 | `cs-rewrite.md`(위 `cs-customer-writing.md`, `cs-status-labels.md` 포함) | 초안에 남은 내부 용어를 고객사가 이해하는 말로 바꿉니다 | `{{TERMS}}`, `{{CUSTOMER_WRITING}}`, `{{STATUS_LABELS}}` |
| 3-4 | CS 상세 AI 대화 | `cs-chat.md`(위 `cs-db-guide.md`, `cs-customer-writing.md` 포함) | CS 담당자가 보고 있는 문의와 마지막 조회 결과를 바탕으로 질문에 답합니다 | `{{DB_GUIDE}}`, `{{CUSTOMER_WRITING}}`, `{{STATUS_LABELS}}`, `{{QUERY_BUDGET}}` |
| 3-5 | 화면 AI 단추 | `assistant-screen.md`, `assistant-db-guide.md` | 관리자가 보고 있는 화면과 건 번호를 기준으로 질문에 답합니다. 운영 DB 를 읽기 전용 계정 `wes_assist_ai` 로 조회합니다 | `{{DB_GUIDE}}` |

`cs-db-guide.md`, `assistant-db-guide.md` 에는 AI 가 조회할 수 있는 표와 칸 목록이 있습니다. 새 표를 조회하게 하려면 안내 파일과 함께 DB 읽기 계정(`wes_cs_ai`, `wes_assist_ai`)의 권한도 넓혀야 합니다. 계정 생성 SQL 은 bp-wes 저장소 `docs/자산/CR-WES-332_wes_cs_ai_계정.sql`, `docs/자산/CR-WES-372_wes_assist_ai_계정.sql` 입니다.

### 3-6. 프롬프트 파일 고치는 순서

1. bp-wes 저장소에서 프롬프트 파일을 고칩니다.
2. 다음 단위시험이 프롬프트 문구 일부를 확인하므로 함께 실행하고, 문구를 바꾼 경우 시험 기대값도 고칩니다.

| 순번 | 단위시험 | 확인하는 내용 |
|---|---|---|
| 1 | `CsSlackTriageServiceTest` | 판별 안내에 문의 유형 후보와 담당 파트가 들어가는지 |
| 2 | `CsLookupQueueServiceTest` | 조회 안내의 조회 횟수, 다시 쓰기 안내 문구 |
| 3 | `CsChatContextServiceTest` | 대화 안내에 채워지지 않은 자리표시자가 남지 않는지 |
| 4 | `AssistantAccessServiceTest` | 화면 AI 단추 안내 원문 |

3. dev 에 병합하여 개발기(59)에서 동작을 확인합니다.
4. main 에 병합합니다. GitHub Actions 가 운영에 배포하고 bp-wes 가 다시 기동되면 적용됩니다.

### 3-7. 즉시 바꿀 수 있는 값

다음 값은 bp-wes DB 에 있고 호출할 때마다 읽으므로, 관리 API 로 고치면 배포 없이 다음 호출부터 적용됩니다.

| 순번 | 값 | 사용하는 기능 | 고치는 곳 |
|---|---|---|---|
| 1 | 문의 유형 후보(`{{CATEGORIES}}`) | 3-1 | CS 유형 `POST`, `PUT /api/v1/cs/categories` |
| 2 | 담당 파트 후보(`{{PART_TAGS}}`) | 3-1 | CS 유형의 파트, CS 담당자 `POST`, `PUT /api/v1/cs/agents` |
| 3 | 조회 횟수(`{{QUERY_BUDGET}}`, 기본 8) | 3-2, 3-4 | 공통코드 `CS_AI` 의 `LOOKUP_QUERY_BUDGET` |
| 4 | 하루 조회 상한(기본 30) | 3-2 | 공통코드 `CS_AI` 의 `LOOKUP_DAILY_CAP` |
| 5 | 내부 용어 목록(`{{TERMS}}` 판정) | 3-3 | 공통코드 `CS_AI_TERM`(항목마다 보일 이름과 정규식) |
| 6 | 다시 쓰기 횟수(기본 1), 경고 문구 | 3-3 | 공통코드 `CS_AI` 의 `TERM_REWRITE_MAX`, `TERM_WARNING` |

공통코드는 `PUT /api/v1/master-data/code-items/{id}`(권한 `SETTINGS_RW`)로 고칩니다.

### 3-8. 연결 설정 주의

bp-wes 의 CS 연결과 화면 AI 단추 연결에는 연결 안내문을 두지 않습니다. 연결 안내문이 있으면 bp-wes 가 보내는 프롬프트와 화면 정보가 AI 에 전달되지 않습니다.

## 4. bp-wms

### 4-1. 차수 편성 AI

| 순번 | 항목 | 내용 |
|---|---|---|
| 1 | 프롬프트 위치 | bp-wms 저장소 `docs/자산/aimbase/wave-plan-opinion-workflow.json` 의 `compose` 단계. 지시문은 `config.system`, 요청문은 `config.prompt`, 답 형식은 `config.response_schema` |
| 2 | 운영 등록 | 운영 Aimbase 테넌트 `bp_wms` 의 워크플로우 `wms-wave-plan-opinion`. 운영 등록 내용은 저장소 JSON 과 같습니다(2026-11-26 재등록) |
| 3 | 내용 요지 | 서버가 계산한 값만 근거로 그 층 대기 주문을 차수 카드로 나누는 안을 냅니다. 회차에 따라 제안, 수정, 선택 중 하나로 답합니다 |
| 4 | 자리표시자 | `{{input.planJson}}`(편성 입력), `{{input.mode}}`(단계 선택용) |
| 5 | 사용하지 않는 단계 | 같은 JSON 의 `opinion` 단계는 현재 bp-wms 가 호출하지 않습니다 |

고치는 순서는 다음과 같습니다.

1. bp-wms 저장소에서 JSON 의 `compose` 단계 `config.system` 또는 `config.prompt` 를 고칩니다. 워크플로우 `id` 는 바꾸지 않습니다.
2. 답 형식(`response_schema`)이나 입력 칸을 바꾸는 경우 bp-wms 소스(`ComposeAiInput`, `ComposeAiOutput`, `WaveComposeAiRunner`)도 함께 고칩니다. 지시문만 고치는 경우 bp-wms 배포는 필요하지 않습니다.
3. 개발기(59) Aimbase 에 먼저 등록하여 확인합니다.
4. bp-wms 저장소 main 에 병합한 뒤 맥의 bp-wms 저장소 폴더에서 운영에 재등록합니다.

```bash
ssh chaws 'cd /home/ubuntu/aimbase && bash build/chaws-bootstrap.sh workflow wms' < docs/자산/aimbase/wave-plan-opinion-workflow.json
```

5. 응답이 `[workflow] wms-wave-plan-opinion 고침 응답 200` 이면 완료입니다. 다음 차수 추천부터 적용됩니다.
6. 확인은 출고 [차수 추천]을 실행한 뒤 추천 결과의 AI 상태가 정상인지 봅니다. AI 실패, 시간 초과, 형식 오류이면 bp-wms 는 서버 계산 안으로 대신합니다.

재등록 명령은 `opinion`, `compose` 단계의 연결을 운영 연결 `cli-runner-bp-wms-work01` 로 지정합니다. JSON 파일에는 연결을 적지 않습니다.

### 4-2. 재배치 계획 AI 대화

| 순번 | 항목 | 내용 |
|---|---|---|
| 1 | 프롬프트 위치 | 운영 Aimbase 연결 `cli-runner-bp-wms-relocation-plan-work01`, `-work02` 의 연결 안내문. 원문은 bp-wms 저장소 `docs/자산/CR-WMS-907_재배치계획_Aimbase/relocation_plan_prompt.txt` 이며 운영 연결의 안내문과 같습니다 |
| 2 | 연결 묶음 | `cli-runner-bp-wms-relocation-plan-rr`(bp-wms 환경값 `AIMBASE_RELOCATION_PLAN_CONNECTION_GROUP_ID`) |
| 3 | 내용 요지 | 재배치 계획 화면의 질문에 지금 계획 요약을 바탕으로 답합니다. 로케이션 현장 이름을 찾는 방법을 안내합니다 |
| 4 | 머리표 | `[HISTORY]`, `[AI]`, `[PLAN]`, `[USER 이름]`, `[ANSWER]`. bp-wms 소스 `RelocationPlanAiPrompt.java` 가 붙이고 읽습니다. 자리표시자는 없습니다 |

bp-wms 는 이 기능에서 프롬프트를 보내지 않으므로, 연결에 저장된 안내문이 그대로 사용됩니다. 고치는 순서는 다음과 같습니다.

1. bp-wms 저장소에서 `relocation_plan_prompt.txt` 를 고칩니다. 머리표 이름은 바꾸지 않습니다. 머리표나 계획 요약 칸을 바꾸려면 bp-wms 소스(`RelocationPlanAiPrompt.java`)도 함께 고치고 배포합니다.
2. 개발기(59) Aimbase 에 먼저 반영하여 확인합니다.
3. bp-wms 저장소 main 에 병합한 뒤 맥의 bp-wms 저장소 폴더에서 운영 연결에 반영합니다.

```bash
ssh chaws 'cd /home/ubuntu/aimbase && bash build/chaws-bootstrap.sh prompt wms cli-runner-bp-wms-relocation-plan-rr' < docs/자산/CR-WMS-907_재배치계획_Aimbase/relocation_plan_prompt.txt
```

4. 명령은 연결 묶음의 연결마다 연결 안내문만 바꾸고 다른 설정은 유지합니다. 파일 앞뒤의 빈 줄은 제외하고 저장합니다. 연결마다 `[prompt] <연결> 안내문 바꿈 응답 200` 이 나오면 완료입니다.
5. 새로 시작하는 대화부터 적용됩니다. 이미 진행 중인 대화는 그 대화가 끝날 때까지 이전 안내문으로 답할 수 있습니다.

같은 폴더의 `register.py` 는 개발기(59) 값이 고정되어 있으므로 운영에서 사용하지 않습니다.

### 4-3. 현장 음성 생성

AI 프롬프트는 없습니다. 음색, 문장 길이 상한, 화면 낱말을 읽는 말로 바꾸는 사전은 bp-wms DB 정책 `FIELD_VOICE` 에 있고 `PUT /api/v1/policies/FIELD_VOICE` 로 고칩니다. 저장하면 읽는 말이 바뀐 음성을 다시 생성합니다.

## 5. bp-3plgw 품고 변경 수리

| 순번 | 항목 | 내용 |
|---|---|---|
| 1 | 동작 | bp-3plgw 가 품고 API 형식, 값, 화면 변경을 감지하면 Aimbase 워크플로우를 실행합니다. AI 가 원인을 찾아 계약 판 제안 또는 수집기 코드 수정 PR 을 만들고, BO2 에서 승인하면 반영합니다 |
| 2 | 프롬프트 위치 | Aimbase 저장소 `scripts/poomgo-change-repair.workflow.json` 의 첫 단계 `repair` 의 `config.prompt`. bp-3plgw 소스에는 프롬프트가 없습니다 |
| 3 | 운영 등록 | 운영 Aimbase 테넌트 `bp_3plgw` 의 워크플로우 `poomgo-change-repair`. 운영 등록 내용은 저장소 JSON 과 같습니다 |
| 4 | 단계 | 수리(AI, 30분), 제안 넣기, BO2 승인(72시간), 반영 갈래, 계약 활성화 또는 PR 병합 |
| 5 | 자리표시자 | `{{input.change_id}}`, `{{input.change_kind}}`, `{{input.source}}`, `{{input.summary}}`, `{{input.repo.*}}`, `{{input.contract.*}}`, `{{input.samples.*}}` 등 15개. bp-3plgw 가 실행 요청 본문에 값을 담습니다 |

고치는 순서는 다음과 같습니다.

1. Aimbase 저장소에서 JSON 의 `repair` 단계 `config.prompt` 를 고칩니다. 워크플로우 `id` 는 바꾸지 않습니다.
2. Aimbase 저장소 dev, main 에 병합합니다.
3. Aimbase 저장소 폴더에서 JSON 을 운영 서버에 올립니다. API 서버는 다시 기동하지 않습니다.

```bash
CHAWS_COMMIT=origin/main ./deploy.sh chaws-bootstrap
```

4. 운영 Aimbase 에 재등록합니다.

```bash
ssh chaws 'cd /home/ubuntu/aimbase && bash build/chaws-bootstrap.sh workflow 3plgw < build/poomgo-change-repair.workflow.json'
```

5. 응답이 `[workflow] poomgo-change-repair 고침 응답 200` 이면 완료입니다. 다음 수리 요청부터 적용됩니다. bp-3plgw 는 바꿀 것이 없습니다.

다음 경우에는 bp-3plgw 소스도 고칩니다.

| 순번 | 바꾸는 내용 | 함께 고칠 곳 |
|---|---|---|
| 1 | 프롬프트에 새 입력 값 추가 | bp-3plgw `PoomgoRepairRequester` 의 실행 요청 본문, JSON `inputSchema` |
| 2 | 결과 형식(결과 종류, 계약 제안, PR 칸) 변경 | bp-3plgw `PoomgoRepairProposalService`, `PoomgoProposalVerifier` 등 |
| 3 | 워크플로우 `id` 변경 | bp-3plgw 운영 환경값 `AIMBASE_REPAIR_WORKFLOW_ID` 와 재기동 |

재시도 횟수, 시한, 켜고 끄기는 프롬프트가 아니라 bp-3plgw DB 설정(`PUT /api/v1/poomgo/repair/settings`)에서 바꾸며 재기동은 필요하지 않습니다. AI 가 만든 코드 수정 PR 은 dev 에 병합되므로 운영 반영을 위한 main 병합은 담당자가 진행합니다.

## 6. 소비앱별 Aimbase 구성

| 순번 | 소비앱 | 테넌트 | 실행기 | 연결 묶음 |
|---|---|---|---|---|
| 1 | bp-wms | `bp_wms` | `cli-runner-bp-wms` | `cli-runner-bp-wms-rr`, 재배치 계획 `cli-runner-bp-wms-relocation-plan-rr` |
| 2 | bp-wes CS | `bp_wes` | `cli-runner-bp-wes-cs` | `cli-runner-bp-wes-cs-rr`, CS 상세 AI 대화 연결 `cli-runner-bp-wes-cs-001` |
| 3 | bp-wes 화면 AI 단추 | `bp_wes` | `cli-runner-bp-wes-assist` | `cli-runner-bp-wes-assist-rr` |
| 4 | bp-3plgw | `bp_3plgw` | `cli-runner-bp-3plgw` | `cli-runner-bp-3plgw-rr` |

| 순번 | 호출 경로 | 주소 |
|---|---|---|
| 1 | 소비앱 서버에서 Aimbase 호출 | `http://aimbase-api:8080`(소비앱 컨테이너가 망 `aimbase-apps` 에 합류) |
| 2 | 브라우저의 채팅 위젯 | `https://ai.banpoom.co.kr` |
| 3 | 위젯 허용 출처 | `https://admin.banpoom.co.kr` |

모델, 계정, 연결 설정의 변경은 Aimbase 개발 담당에게 요청합니다.

## 7. 장애 확인

| 순번 | 증상 | 확인 | 조치 |
|---|---|---|---|
| 1 | 한 실행기를 쓰는 AI 기능이 모두 실패 | 오류 문구 `cli_account_token_missing`(토큰 없음) 또는 `cli_account_token_expired`(기한 지남) | 실행기 계정의 1년 토큰을 등록하거나 갱신해야 합니다. Aimbase 개발 담당에게 요청합니다 |
| 2 | bp-wes CS 기능의 `process slot wait timeout` | 실행기 로그의 `waiting for a process slot` | 요청이 몰린 것입니다. 자주 발생하면 계정이나 실행기 증설을 요청합니다 |
| 3 | bp-wes AI 조회 실패 | 실행기 로그 | 운영 3PL DB 읽기 계정 비밀번호와 망 연결을 Aimbase 개발 담당에게 확인 요청합니다 |
| 4 | bp-3plgw 수리 요청 일부 실패 | 실행기 로그 | 동시 처리 상한(4건)을 넘은 요청이 대기 시간 안에 처리되지 않은 것입니다. 해당 건을 다시 요청합니다 |
| 5 | 프롬프트를 고쳤는데 반영되지 않음 | 2절 적용 시점 | 소스 프롬프트는 배포 여부, 워크플로우는 재등록 응답, 연결 안내문은 새 대화 여부를 확인합니다 |

소비앱 경로 시험은 다음 명령으로 실행합니다. `<대상>` 은 `wms`, `wes-cs`, `wes-assist`, `3plgw` 중 하나입니다.

```bash
ssh chaws 'cd /home/ubuntu/aimbase && bash build/chaws-bootstrap.sh smoke <대상>'
```

## 8. 참고 문서

| 순번 | 문서 | 내용 |
|---|---|---|
| 1 | Aimbase 저장소 `docs/guides/aimbase-api-guide.md` | 소비앱 연동 API |
| 2 | Aimbase 저장소 `docs/guides/aimbase-ops-guide.md` § 2-10, § 2-13 | 운영 3PL 서버 설치, 실행기 상세 |
| 3 | Aimbase 저장소 `docs/인계/Aimbase_개발_인계서.md` | Aimbase 소스, 서버, 배포 |
| 4 | bp-wes 저장소 `docs/협업/계약_CR-WES-372_AI단추_화면별_대화.md` | 화면 AI 단추 계약 |
| 5 | bp-wms 저장소 `docs/협업/계약_CR-WMS-798_운영_Aimbase_차수_편성_추천_의견.md` | 차수 편성 워크플로우 계약 |
