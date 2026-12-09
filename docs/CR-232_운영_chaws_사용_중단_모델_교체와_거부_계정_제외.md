# CR-232: 운영 chaws 사용 중단 모델 교체와 거부 계정 제외

- 유형: 변경 (운영 설정)
- 규모: 소. 설치 파일의 모델 이름 5곳, 운영 연결 8개의 모델 값, 연결 묶음 5개의 구성원
- 결정: 사용자 「1」 2026-12-09 16:20 (모델 교체), 「1」 2026-12-09 17:09 (work02 제외)
- 원본: docs/origins/원본_요구사항_CR232_운영_chaws_사용_중단_모델_교체_20261209.md
- 발견 경위: CR-231 운영 반영 뒤 기존 실행기 점검

## 1. 지금 (2026-12-09 16:09 부터 16:30, chaws)

| 순번 | 본 것 | 결과 |
|---|---|---|
| 1 | bp_wms 워크플로우 실행 기록 | 11-30 까지 매일 완료, 12-01 부터 25번 모두 실패 |
| 2 | 그 25번의 오류 | 모두 「There's an issue with the selected model (claude-sonnet-4-5)」 |
| 3 | 모델이 claude-sonnet-4-5 인 연결 | bp_wms 4개(work01, work02, relocation-plan-work01, relocation-plan-work02), bp_wes 2개(wes-cs-work01, work02), bp_3plgw 2개(work01, work02) |
| 4 | 설치 파일 | docker-compose.chaws.yml 실행기 4곳의 AIMBASE_RUNNER_DEFAULT_MODEL, scripts/chaws-bootstrap.sh 의 MODEL 기본값 |
| 5 | 모델을 바꾼 뒤 연결별 대화 시험 | work01, work03 은 모두 응답. work02 는 실행기 4곳 모두에서 「Your organization has disabled Claude subscription access for Claude Code」 로 거부 |
| 6 | work02 가 든 묶음의 동작 | wes-cs 묶음 시험에서 work02 차례에 다른 구성원으로 넘기지 않고 500 으로 끝남 |

## 2. 변경

| 순번 | 대상 | 바꾼 것 |
|---|---|---|
| 1 | 운영 연결 8개 (1절 3행) | config.model 을 claude-sonnet-5-5 로. 다른 설정과 실행기 키는 그대로 |
| 2 | 운영 연결 묶음 5개 | cli-runner-bp-wms-rr, cli-runner-bp-wms-relocation-plan-rr, cli-runner-bp-wes-cs-rr, cli-runner-bp-wes-assist-rr, cli-runner-bp-3plgw-rr 에서 work02 연결을 빼고 순서를 다시 매김. work02 연결 자체는 남김 |
| 3 | docker-compose.chaws.yml | 실행기 4곳의 AIMBASE_RUNNER_DEFAULT_MODEL 을 claude-sonnet-5-5 로. 실행기를 다시 배포할 때 적용 |
| 4 | scripts/chaws-bootstrap.sh | MODEL 기본값을 claude-sonnet-5-5 로 |

1, 2 는 관리자 API 로 바꿨다(연결 PUT, 연결 묶음 PUT). 실행기와 api 는 다시 띄우지 않았다.

## 3. 확인

| 순번 | 확인 | 결과 |
|---|---|---|
| 1 | 연결 8개 모델과 실행기 키 | 모두 claude-sonnet-5-5, 실행기 키 있음 |
| 2 | smoke wms | 워크플로우 실행 completed |
| 3 | 묶음 5개 구성원 | work02 없음, 모두 사용 중 |
| 4 | smoke wes-cs | 200, wes_cs_ai, 모델 claude-sonnet-5-5 |

## 4. 남은 것

- work02 계정의 조직 설정. 다시 쓸 수 있게 되면 묶음에 되돌린다. 그 전에는 connections 단계를 다시 돌릴 때 ACCOUNTS="work01 work03" 처럼 계정을 정해 준다. 주지 않으면 토큰 파일이 있는 work02 가 묶음에 다시 들어간다.
- 묶음이 「조직이 구독 사용을 막음」 오류를 계정 오류로 보지 않아 다음 구성원으로 넘기지 않는 문제. CR 후보.
- 59 와 다른 서버의 claude-sonnet-4-5 연결은 이번에 보지 않았다.

## 5. 경과

| 때 | 무엇 |
|---|---|
| 2026-12-09 16:09 | CR-231 의 기존 실행기 점검에서 wms, wes-cs 실패 발견 |
| 2026-12-09 16:20 | 사용자 결정 「1」, 모델 교체 |
| 2026-12-09 16:22 | 연결 8개 모델 교체, smoke wms 완료 |
| 2026-12-09 16:24 | work02 거부 확인 |
| 2026-12-09 17:09 | 사용자 결정 「1」, work02 제외 |
| 2026-12-09 17:12 | 묶음 5개에서 work02 제외, smoke wes-cs 200 |
