# CR-238: 운영 chaws 실행기 계정 막힘 넘김 적용

- 유형: 변경 (운영 배포와 운영 설정)
- 규모: 소. 소스 변경 없음. 운영 실행기 셋을 main 판으로 다시 배포하고, 운영 연결 4개와 연결 묶음 4개의 구성원을 바꾼다
- 결정: 사용자 「1」 2026-12-10 14:47 (CR 을 연다), 「1」 2026-12-10 19:26 (실행기 셋 배포와 work03 연결 추가)
- 원본: docs/origins/원본_요구사항_CR238_운영_chaws_실행기_계정_막힘_넘김_적용_20261210.md
- 앞 건: CR-213(조직이 막은 CLI 계정을 계정 문제로 분류해 묶음이 다음 구성원으로 넘긴다, 12-03), CR-232(CR 후보 11번)

## 1. 지금 (2026-12-10 14:50 부터 19:20, chaws)

| 순번 | 본 것 | 결과 |
|---|---|---|
| 1 | 실행기 배포 기록 | aimbase-agent(wms), aimbase-agent-wes-cs, aimbase-agent-3plgw 는 `980f4cb1`(11-16). aimbase-agent-wes-assist 는 12-10 14:47 에 다른 창이 `30f15ba6` 으로 올림 |
| 2 | CR-213 수정 `311f9509` 이 든 판 | `980f4cb1` 에는 없고 `30f15ba6` 과 main 에는 있다 |
| 3 | 거부 문구와 실행기의 판별 | 실행기 기록의 「Your organization has disabled Claude subscription access for Claude Code」 가 main 실행기의 판별 문자열 「has disabled claude subscription access」(`ClaudeCliWorker.ACCOUNT_DISABLED_MARKER`)에 걸린다. 걸리면 `cli_account_disabled:` 로 시작하는 실패를 내고, api 의 묶음 선택기가 계정 문제로 보고 다음 구성원으로 넘긴다 |
| 4 | 묶음 구성원 | wms 묶음 둘, wes-cs, 3plgw 는 work01 하나뿐(CR-232 에서 work02 를 뺌). wes-assist 는 work01, work03 |
| 5 | 실행기 계정 폴더의 1년 토큰 | 네 실행기 모두 work01, work02, work03 |

CR 후보 11번은 넘김 처리가 없는 것이 아니라, 넘김 처리가 든 판이 운영 실행기에 올라가지 않은 것이었다. 실행기를 올려도 구성원이 하나뿐인 묶음은 넘길 곳이 없다.

## 2. 변경

| 순번 | 대상 | 바꾼 것 |
|---|---|---|
| 1 | 운영 실행기 aimbase-agent, aimbase-agent-wes-cs, aimbase-agent-3plgw | main `3577a7bd` 로 다시 배포. 실행기마다 그 서비스만 다시 만든다 |
| 2 | 운영 연결 4개 새로 만듦 | cli-runner-bp-wms-work03, cli-runner-bp-wms-relocation-plan-work03, cli-runner-bp-wes-cs-work03, cli-runner-bp-3plgw-work03. 같은 묶음의 work01 연결 설정을 그대로 옮기고 계정 폴더만 work03 으로 바꿈(재배치 계획 연결의 안내문 포함) |
| 3 | 운영 연결 묶음 4개 | cli-runner-bp-wms-rr, cli-runner-bp-wms-relocation-plan-rr, cli-runner-bp-wes-cs-rr, cli-runner-bp-3plgw-rr 의 구성원을 work01, work03 으로 |

2, 3 은 관리자 API 로 바꿨다(연결 POST, 연결 묶음 PUT). work03 은 59 실행기와 같은 계정이라 주간 한도를 같이 쓴다.

## 3. 확인 (2026-12-10 19:27 부터 19:40, chaws)

| 순번 | 확인 | 결과 |
|---|---|---|
| 1 | 실행기 셋 배포 | 셋 모두 `3577a7bd` 로 배포 기록, healthy |
| 2 | 넘김 시험. 시험용 PRIORITY 묶음(첫째 wes-cs-work02, 둘째 wes-cs-work01)으로 bp-wes 앱 키 대화 | 200, 답 42. 실행기가 work02 실패를 `cli_account_disabled:` 로 내고, api 가 「failed with ACCOUNT_DISABLED (attempt 1)」 뒤 「work01 succeeded (attempt 2)」. 시험용 묶음은 지움(204) |
| 3 | 새 work03 연결 4개에 앱 키 대화 | 넷 모두 200, claude-opus-5-5 |
| 4 | smoke wes-cs | 200, wes_cs_ai |
| 5 | smoke wms | 워크플로우 실행 completed |
| 6 | smoke 3plgw | 워크플로우, 연결, 묶음 200, 실행기 health ok |

## 4. 남은 것

- work02 는 조직 설정이 풀리면 묶음에 되돌린다. 그때까지 connections 단계를 다시 돌릴 때는 ACCOUNTS="work01 work03" 처럼 계정을 정해 준다.
- work01 과 work03 이 함께 막히면 묶음은 넘길 곳이 없어 「connection_group_unavailable」 로 끝난다.

## 5. 경과

| 때 | 무엇 |
|---|---|
| 2026-12-10 14:47 | 사용자 결정 「1」, CR 을 연다 |
| 2026-12-10 19:26 | 사용자 결정 「1」, 실행기 셋 배포와 work03 연결 추가 |
| 2026-12-10 19:27 | wms 실행기 배포 |
| 2026-12-10 19:28 | 묶음 넷에 work03 연결 추가 |
| 2026-12-10 19:30 | wes-cs, 3plgw 실행기 배포 |
| 2026-12-10 19:31 | 넘김 시험 통과, work03 연결 넷 대화 시험, smoke wes-cs, wms, 3plgw 통과. 완료 |
