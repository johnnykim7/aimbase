# CR-236: 운영 AI 연결 모델을 Opus 5.5 로 교체

- 유형: 변경 (운영 설정)
- 규모: 소. 설치 파일의 모델 이름 5곳, 운영 연결 8개의 모델 값
- 결정: 사용자 「2=1」 2026-12-10 06:09:44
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

1 은 관리자 API(연결 PUT)로 바꾼다. 연결 묶음 구성원은 건드리지 않는다(work02 는 CR-232 에서 뺀 그대로).

실행기는 다시 만들지 않는다. 1절 4, 5행대로 연결로 들어오는 호출은 실행기 기본 모델을 쓰지 않는다. 2, 3 은 다음 실행기 배포(chaws-agent 대상) 때 들어간다. 실행기를 지금 다시 만들면 11-16 이후 main 의 실행기 소스가 함께 올라가 이 건 범위를 넘는다.

## 3. 확인 (2026-12-10 06:17 부터 06:20, chaws)

| 순번 | 확인 | 결과 |
|---|---|---|
| 1 | 연결 8개 모델과 실행기 키 | 모두 claude-opus-5-5, 실행기 키 있음 |
| 2 | work01 연결 4개 대화 (wms, wms relocation-plan, wes-cs, 3plgw) | 모두 200, 응답 모델 claude-opus-5-5, 2초에서 4초 |
| 3 | work02 연결 4개 대화 | 모두 500. api 기록 4건과 실행기 기록 모두 「Your organization has disabled Claude subscription access for Claude Code」. CR-232 1절 5행과 같은 계정 거부이고 모델과는 상관없다 |
| 4 | 연결 묶음 4개 대화 (cli-runner-bp-wms-rr, bp-wms-relocation-plan-rr, bp-wes-cs-rr, bp-3plgw-rr) | 구성원은 모두 work01 하나, 모두 200, 응답 모델 claude-opus-5-5 |
| 5 | 서버 build/chaws-bootstrap.sh | ./deploy.sh chaws-bootstrap 로 커밋 a7c1da9c 것을 둠. MODEL 기본값 claude-opus-5-5. 재기동 없음 |
| 6 | 로컬 설치 파일 | chaws-bootstrap.sh 문법 검사 통과, compose 실행기 4곳 claude-opus-5-5(bp-office 는 범위 밖이라 claude-sonnet-5-5) |

## 4. 남은 것

- 59 개발기 연결 모델 조사 결과는 docs/기록/CR-236_범위_질의_20261210.md 2절. 바꾸는 것은 사용자 승인 뒤
- 운영 bp-office 연결 2개와 설치값 2곳(CR-231 분)도 claude-sonnet-5-5. 같은 문서 1절로 승인을 묻는 중

## 5. 경과

| 때 | 무엇 |
|---|---|
| 2026-12-10 06:09 | 사용자 결정 「2=1」 |
| 2026-12-10 06:10 | 운영 연결과 실행기 조사, 59 연결 모델 조사 |
| 2026-12-10 06:13 | 설치 파일 기본값 수정, 범위 밖 두 가지 승인요청 |
| 2026-12-10 06:15 | main 병합(PR #18, a7c1da9c) |
| 2026-12-10 06:16 | CR-234 chaws 반영 끝남 확인, 운영 연결 8개 모델 교체 |
| 2026-12-10 06:17 | 연결 8개와 묶음 4개 대화 시험, chaws-bootstrap 반영 |
