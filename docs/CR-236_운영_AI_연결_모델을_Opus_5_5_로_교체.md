# CR-236: 운영 AI 연결 모델을 Opus 5.5 로 교체

- 유형: 변경 (운영 설정)
- 규모: 소. 설치 파일의 모델 이름 7곳, 운영 연결 10개와 59 실행기 연결 30개의 모델 값
- 결정: 사용자 「2=1」 2026-12-10 06:09:44 (연결 8개와 설치 파일 기본값), 2026-12-10 06:21:56 (운영 bp-office, 59 실행기 연결)
- 원본: docs/origins/원본_요구사항_CR236_운영_AI_연결_모델_Opus_5_5_교체_20261210.md
- 앞 건: CR-232 (사용 중단된 claude-sonnet-4-5 를 claude-sonnet-5-5 로 교체. 그때 보기에 Opus 가 없었다)

## 1. 지금 (2026-12-10 06:10 부터, chaws)

| 순번 | 본 것 | 결과 |
|---|---|---|
| 1 | CR-232 가 바꾼 운영 연결 8개 | bp_wms 4개(work01, work02, relocation-plan-work01, relocation-plan-work02), bp_wes 2개(wes-cs-work01, work02), bp_3plgw 2개(work01, work02). 모두 claude-sonnet-5-5 |
| 2 | 같은 서버의 다른 Claude 연결 | wes-cs-001, wes-assist 3개는 이미 claude-opus-5-5. bp-office 2개는 claude-sonnet-5-5(CR-231, 이 건 범위 밖) |
| 3 | 떠 있는 실행기 4곳(wms, wes-cs, wes-assist, 3plgw)의 기본 모델 | claude-sonnet-4-5. 11-16 에 만든 그대로이고 CR-232 도 다시 만들지 않았다. CLI 는 모두 2.1.325 |
| 4 | 실행기 기본 모델이 쓰이는 때 | 서버를 거치지 않고 실행기를 바로 부르며 모델을 비웠을 때만(aimbase-agent RunnerController toLlmRequest). 서버는 연결 모델을 늘 실어 보낸다(ClaudeCliRunnerClient) |
| 5 | CR-232 반영 뒤(12-09 16:30 부터) 실행기 기록 | wms, wes-cs 실행기 기록에 claude-sonnet-4-5 가 한 번도 없다. 실행기 기본 모델로 돈 호출이 없었다 |

## 2. 변경

| 순번 | 대상 | 바꾼 것 |
|---|---|---|
| 1 | 운영 연결 8개 (1절 1행) | config.model 을 claude-opus-5-5 로. 다른 설정과 실행기 키는 그대로 |
| 2 | docker-compose.chaws.yml | 실행기 4곳(aimbase-agent, wes-cs, wes-assist, 3plgw)의 AIMBASE_RUNNER_DEFAULT_MODEL 을 claude-opus-5-5 로 |
| 3 | scripts/chaws-bootstrap.sh | MODEL 기본값을 claude-opus-5-5 로. 새로 만드는 연결에만 들어가고 있는 연결은 바꾸지 않는다 |
| 4 | 운영 bp-office 연결 2개 (cli-runner-bp-office-work01, -001) | config.model 을 claude-opus-5-5 로 (06:21:56 승인) |
| 5 | docker-compose.chaws.yml 의 aimbase-agent-bp-office, chaws-bootstrap.sh 의 bp-office 대상 MODEL | claude-opus-5-5 로 (06:21:56 승인) |
| 6 | 59 실행기 연결 30개 | config.model 을 claude-opus-5-5 로 (06:21:56 승인). claude-sonnet-5-5 29개와 flowguard_dev 의 claude-sonnet-4-6 1개. 고를 수 있는 모델 목록(config.models)이 있는 8개는 모두 목록에 claude-opus-5-5 가 이미 있다. API 키 연결 3개는 사용량 요금이 달라 그대로 둔다 |

1, 4, 6 은 관리자 API(연결 PUT)로 바꾼다. 연결 묶음 구성원은 건드리지 않는다(work02 는 CR-232 에서 뺀 그대로).

실행기는 다시 만들지 않는다. 1절 4, 5행대로 연결로 들어오는 호출은 실행기 기본 모델을 쓰지 않는다. 2, 3 은 다음 실행기 배포(chaws-agent 대상) 때 들어간다. 실행기를 지금 다시 만들면 11-16 이후 main 의 실행기 소스가 함께 올라가 이 건 범위를 넘는다.

## 3. 확인 (2026-12-10 06:17 부터 06:20, chaws)

| 순번 | 확인 | 결과 |
|---|---|---|
| 1 | 연결 8개 모델과 실행기 키 | 모두 claude-opus-5-5, 실행기 키 있음 |
| 2 | work01 연결 4개 대화 (wms, wms relocation-plan, wes-cs, 3plgw) | 모두 200, 응답 모델 claude-opus-5-5, 2초에서 4초 |
| 3 | work02 연결 4개 대화 | 모두 500. api 기록 4건과 실행기 기록 모두 「Your organization has disabled Claude subscription access for Claude Code」. CR-232 1절 5행과 같은 계정 거부이고 모델과는 상관없다 |
| 4 | 연결 묶음 4개 대화 (cli-runner-bp-wms-rr, bp-wms-relocation-plan-rr, bp-wes-cs-rr, bp-3plgw-rr) | 구성원은 모두 work01 하나, 모두 200, 응답 모델 claude-opus-5-5 |
| 5 | 서버 build/chaws-bootstrap.sh | ./deploy.sh chaws-bootstrap 로 커밋 a7c1da9c 것을 둠. MODEL 기본값 claude-opus-5-5. 재기동 없음 |
| 6 | 로컬 설치 파일 | chaws-bootstrap.sh 문법 검사 통과, compose 실행기 4곳 claude-opus-5-5(bp-office 는 이때 범위 밖이라 claude-sonnet-5-5) |
| 7 | 운영 bp-office 연결 2개 대화 (06:23) | 모두 200, 응답 모델 claude-opus-5-5 |
| 8 | 운영 bp-office 묶음 cli-runner-bp-office-rr 대화 | 구성원 work01 하나, 200, 응답 모델 claude-opus-5-5 |
| 9 | 서버 build/chaws-bootstrap.sh (06:24) | 커밋 6376a04c 것을 둠. MODEL 기본값과 wes-assist, bp-office 대상 모두 claude-opus-5-5. 로컬 문법 검사 통과, compose 실행기 5곳 모두 claude-opus-5-5 |

## 3-1. 59 실행기 연결 30개 확인 (2026-12-10 06:22 부터 06:24)

바꾸기 전 조사는 docs/기록/CR-236_범위_질의_20261210.md 2절. 30개 모두 PUT 200, 모델 claude-opus-5-5.

| 순번 | 대화 결과 | 개수 | 연결 | 원인 |
|---|---|---|---|---|
| 1 | 200, 응답 모델 claude-opus-5-5 | 20 | work01, work03, local-agent-cs 계정 연결 | |
| 2 | 503 cli_account_disabled | 6 | work02 계정 연결(bp-wes, bp-wes-cs, bp-wms-relocation-plan, bp-wms-field-issue, bp-office, bp-3plgw) | 운영과 같은 work02 계정 막힘. 모델과 상관없다 |
| 3 | 503 cli_account_token_missing | 1 | cli-runner-bp-wes-cs-work03 | 59 의 wes-cs 실행기에 work03 1년 토큰 파일이 없다. 모델과 상관없다 |
| 4 | 400, 실행기 꺼짐 | 2 | cli-runner-pumgo-poc, cr175-jt-models | api 기록 cli_agent_offline(실행기 pumgo-poc, cr175-jt-none 이 등록돼 있지 않다). 시험용 연결 |
| 5 | 400 | 1 | flowguard_dev claude-cli-flowguard | 연결에 실행기 이름과 계정 폴더가 없어 실행기에 닿지 않고, api 기록에 OpenAI 키 401 이 남았다. 바꾸기 전 모델은 claude-sonnet-4-6 |

## 4. 남은 것

- 실행기 4곳(운영 wms, wes-cs, wes-assist, 3plgw)과 bp-office 실행기의 기본 모델은 다음 실행기 배포 때 claude-opus-5-5 가 된다
- work02 계정 막힘은 CR-232 4절 그대로(운영, 59 모두)
- 59 의 wes-cs 실행기 work03 토큰, 시험용 연결 3개(pumgo-poc, cr175-jt-models, claude-cli-flowguard)는 이번 건에서 손대지 않았다

## 5. 경과

| 때 | 무엇 |
|---|---|
| 2026-12-10 06:09 | 사용자 결정 「2=1」 |
| 2026-12-10 06:10 | 운영 연결과 실행기 조사, 59 연결 모델 조사 |
| 2026-12-10 06:13 | 설치 파일 기본값 수정, 범위 밖 두 가지 승인요청 |
| 2026-12-10 06:15 | main 병합(PR #18, a7c1da9c) |
| 2026-12-10 06:16 | CR-234 chaws 반영 끝남 확인, 운영 연결 8개 모델 교체 |
| 2026-12-10 06:17 | 연결 8개와 묶음 4개 대화 시험, chaws-bootstrap 반영 |
| 2026-12-10 06:21 | 사용자 승인, 운영 bp-office 와 59 실행기 연결 |
| 2026-12-10 06:22 | 59 연결 30개, 운영 bp-office 연결 2개 교체 |
| 2026-12-10 06:24 | main 병합(PR #20, 6376a04c), chaws-bootstrap 반영, 대화 시험 |
| 2026-12-10 06:34 | 사용자 승인, 후속 시험항목 추가 |
| 2026-12-10 06:55 | 시험항목 IT-34-026 FlowGuard 저장 |

## 6. 후속 시험항목 (사용자 승인 2026-12-10 06:34:16)

운영 chaws 실행기 연결마다 대화를 보내 응답 모델이 연결 설정 모델과 같은지 보는 항목을 시험 목록에 넣었다. 시험 목록 원본은 FlowGuard(AIMBASE 프로젝트, tools/testbook/MOVED_TO_FLOWGUARD.md)다.

| 칸 | 값 |
|---|---|
| 번호 | IT-34-026 (TEST ID AIMBASE_34026, 판 2, 해시 a64bc99a61cf9017) |
| 영역, 흐름 | 34, Claude 모델 교체. 같은 흐름의 IT-34-019(CR-213)는 59 의 사용 중단 모델만 보고 운영 chaws 와 응답 모델은 보지 않아 고치지 않고 새로 넣었다 |
| 제목 | 운영 chaws 의 Claude 실행기 연결과 연결 묶음이 연결에 정한 모델(claude-opus-5-5)로 답한다 |
| 근거 | CR-232, CR-236 · BIZ-128, BIZ-150 · 우선순위 High |
| 판정 방식 | 기대결과 4줄 모두 서버 |

절차

1. 모든 테넌트의 연결 목록에서 adapter 가 anthropic-cli 인 연결의 id, config.model, 연결 묶음 구성 여부를 적는다
2. 1 의 연결마다 시험 번호를 붙인 「지금 쓰는 모델 이름을 한 줄로만 답하세요」 를 connection_id, stream false 로 보낸다
3. 1 의 연결이 들어 있는 연결 묶음마다 같은 문장을 connection_group_id 로 보낸다

기대결과

1. anthropic-cli 연결의 config.model 이 모두 claude-opus-5-5 다
2. 연결 묶음 구성원인 연결은 모두 200 이다
3. 200 으로 답한 연결은 응답 data.model 이 그 연결의 config.model 과 같다
4. 연결 묶음마다 200 이고 응답 data.model 이 claude-opus-5-5 다

- 검사: 저장 전 서식 0, 문구 0. 저장 결과 신규 1(판 1), 문구 하나를 고쳐 다시 저장(판 2). 다시 읽어 같은 내용 확인. 영역 34 준비 검사에서 서식, 문구, 판정없음, 수어긋남 0
- 남은 것: 서버 조회(probe)가 없다(조회없음 4, 영역 34 의 다른 항목도 모두 조회 없음). 운영 chaws 에 시험 대화를 남기는 항목이라 조회를 채우고 돌리는 /시험준비 는 따로 승인을 받아 한다
