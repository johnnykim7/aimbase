# CR-228: 59 LexFlow 실행기 Claude 계정 한도 소진으로 운영 초안 전부 실패 - Aimbase

- 발번: 2026-12-05
- 요청: lexflow 컨타(lexflow-20347), 요청 창 lexflow CR-015(작성법 판 5 운영 반영)
- 승인 범위: 사용자 2026-12-05 16:16 /전승. 실행기 계정을 한도가 남은 계정으로 바꾸고, 바꾼 뒤 판 5 운영 확인을 한다
- 규모: 소스 변경 없음. 59 테넌트 DB 의 실행기 연결 설정(계정 폴더)과 계정 폴더의 1년 토큰, 맥의 새 탭 계정 배정 목록을 바꾼다
- 상태: 완료 보고(완료 승인 대기)
- 결정: 2026-12-06 00:01 사용자 /전승(lexflow 컨타 전달). 계정 ①, 토큰 전달 ①
- 변경 이력 등록: CR_변경_이력.md (2026-12-05)

## 1. 증상

2026-12-05 16:08 KST LexFlow 작성법 판 5 운영 확인 실행(c06c71aa)이 작성 단계에서 11초 만에 실패했다(`EVALUATOR_LOOP step 'final': no successful generator output across 2 iterations`). 앞선 마지막 성공은 16e674b0(12/05 07:51 KST).

## 2. 실측 (2026-12-05 16:10~16:23 KST)

### 2-1. 실행기 로그인 방식

| 항목 | 값 | 본 곳 |
|---|---|---|
| 계정을 정하는 곳 | 실행기 환경변수가 아니라 연결 설정 `config.config_dir` 이다. 요청마다 그 폴더로 CLI 를 띄우고, 떠 있는 CLI 가 다른 폴더 것이면 새로 띄운다 | 59 테넌트 DB connections, ClaudeCliWorkerPool.liveMain(sameConfigDir) |
| 로그인 수단 | 계정 폴더의 `oauth-token.json`(1년 토큰, CR-196)을 CLI 에 환경변수로 넘긴다. 실행기 환경변수에는 Claude 토큰이 없다 | 59 aimbase-agent-lexflow 환경변수 이름 목록, RunnerAutoConfiguration |
| 토큰 관리 주체 | `AIMBASE_RUNNER_TOKEN_MANAGED_BY=platform` | 59 aimbase-agent-lexflow 환경변수 |
| 계정 폴더 | 59 `~/aimbase/claude-accounts` 를 모든 실행기가 같이 붙인다 | 59 컨테이너 마운트 |

59 계정 폴더 상태(토큰 값은 열지 않았다):

| 폴더 | 1년 토큰 | 계정 |
|---|---|---|
| local-agent-1 | 있음(2026-04-27 발급, 2027-04-27 기한) | 로그인 파일에 계정 이메일 없음. 아래 2-3 으로 sgshflix 로 판단 |
| work01 | 있음(2026-11-16 발급) | therecommerce.work01 |
| work02 | 있음(2026-11-16 발급) | therecommerce.work02 |
| work03 | 없음 | therecommerce.work03 (로그인 파일만 있음) |
| test-acct-1 | 없음 | 확인 불가 |

### 2-2. 같은 계정(local-agent-1)을 쓰는 연결과 지금 상태

| 테넌트 | 연결 | 최근 24시간(실행기 기록) |
|---|---|---|
| lexflow | cli-runner-lexflow-001, cli-runner-lexflow-chat | 주간 한도 거절 8, 성공 0 |
| bidding_system | cli-runner-bidding-001 | 호출 없음. 부르면 같은 계정이라 실패한다 |
| axopm_companyA | 290a3c4c, 6c215520 | 주간 한도 거절 174, 성공 0 |
| workmap | cli-runner-workmap-001 | 호출 없음 |
| bp_office | cli-runner-bp-office-001 | 실행기 전체 한도 거절 2(work01, work02 구성원도 있음) |
| bp_wes | cli-runner-bp-wes-001, cli-runner-bp-wms-field-issue-001 | wes 실행기 한도 거절 22 |

실행기 기록의 거절 문구: `You've hit your weekly limit · resets Dec 7, 5am (UTC)` (rate_limit_event: seven_day, utilization 1, overage 없음).

### 2-3. 한도가 소진된 까닭

| 항목 | 값 | 본 곳 |
|---|---|---|
| 맥 sgshflix 계정 | 주간 100%, 리셋 12/07(월) 14:00 KST | 맥 pick_account.py --status |
| 59 local-agent-1 | 주간 한도 거절, 리셋 Dec 7 05:00 UTC(= 12/07 14:00 KST) | 59 실행기 기록 |
| 이번 주(11/30 14:00 KST 이후) 맥 작업 창 사용량(sgshflix) | 출력 약 5,090만 토큰(Opus 5.5 4,616만, Fable 5.1 473만), 캐시 읽기 약 104억, 응답 54,000여 건 | 맥 ~/.claude-sgshflix/projects 대화 기록 합산 |
| 이번 주 59 실행기 사용량(local-agent-1) | 출력 약 70만 토큰(Opus 5.5 50만, Sonnet 5.5 16만, Sonnet 4.5 5만), 캐시 읽기 약 510만, 응답 330여 건 | 59 local-agent-1/projects 대화 기록 합산 |

네 계정의 주간 리셋 시각이 서로 다르고(work01 12/08 05:00, work03 12/12 16:00, sgshflix 12/07 14:00), local-agent-1 의 리셋 시각이 sgshflix 와 시 단위까지 같으며 둘 다 100% 다. local-agent-1 의 로그인 파일에는 계정 이메일이 없고 1년 토큰으로는 계정 조회가 되지 않아 직접 대조는 하지 못했다. 2026-10-26 기록(local-agent-1 은 sgshflix 로 추정)과도 맞는다.

결론: 맥 작업 창이 같은 계정(sgshflix)을 새 탭 배정 목록(`~/.claude/bin/accounts.conf`)에 두고 쓰면서 주간 한도의 약 98% 를 썼다. 운영 실행기 몫은 약 1.4% 다. 실행기가 작업 창과 계정을 나눠 쓰는 한 같은 일이 반복된다.

### 2-4. 맥 계정 현황(16:20 KST)

| 계정 | 주간 사용 | 주간 리셋 |
|---|---|---|
| work01 | 25% | 12/08(화) 05:00 |
| work02 | 사용량 확인 실패 | 확인 불가 |
| work03 | 0% | 12/12(토) 16:00 |
| sgshflix | 100% | 12/07(월) 14:00 |

## 3. 승인요청

### 3-1. 바꿀 계정

1. ① work03 을 운영 실행기 전용 계정으로 둔다 (권장)
   - 맥 새 탭 배정 목록에서 work03 을 뺀다. 이번 주 work03 을 쓴 맥 창은 없다(주간 0%)
   - local-agent-1 을 쓰는 실행기 연결 전부(lexflow 2, bidding 1, axopm 2, workmap 1, bp_office 1, bp_wes 2)의 계정 폴더를 work03 으로 바꾼다
   - 2026-10-26 결정(bp 계열이 아닌 실행기는 work 계정에 넣지 않음)을 바꾼다. 그 결정은 맥 창과 실행기가 계정을 나눠 쓰는 것을 전제로 했다
2. ② lexflow 연결 2개만 work03 으로 옮기고 맥 배정은 그대로 둔다 (잃는 것: 맥 창이 work03 을 쓰기 시작하면 다시 멈춘다. bidding, axopm, workmap 은 12/07 14:00 까지 실패)
3. ③ 새 계정을 마련해 실행기 전용으로 쓴다 (잃는 것: 마련할 때까지 lexflow 초안 실패가 이어진다)
4. ④ 12/07 14:00 리셋까지 기다린다 (잃는 것: 약 45시간 lexflow 초안 실패, 다음 주에 같은 일 반복)

### 3-2. 토큰 전달 방법

1. ① 사용자가 맥 터미널에서 명령 하나로 59 에 직접 넣는다 (권장)
   ```bash
   ssh -t therecommerce@59.8.160.12 'cd ~/aimbase && bash build/chaws-bootstrap.sh token aimbase-agent-lexflow work03'
   ```
   실행기 안에서 `claude setup-token` 이 뜬다. 찍힌 주소를 브라우저에서 therecommerce.work03 으로 로그인해 승인하고 코드를 붙여 넣으면 토큰이 찍힌다. 이어 묻는 칸(화면에 보이지 않음)에 그 값을 붙여 넣으면 59 work03 폴더의 `oauth-token.json` 에만 적히고, 실행기와 같은 인증으로 짧은 질문 하나를 던져 확인한다. 값은 대화와 기록에 남지 않는다. 실행기는 다시 올리지 않는다
2. ② 맥에서 `claude setup-token` 으로 받은 값을 플랫폼 화면 「실행기 계정 토큰」 에 붙여 넣는다 (잃는 것: 값이 맥 터미널 화면과 클립보드를 거친다)

### 3-3. 영향

- 재기동 없음. 연결 설정을 바꾸면 다음 요청부터 새 계정 폴더로 CLI 를 띄운다(떠 있는 local-agent-1 CLI 는 계정이 달라 쓰지 않는다)
- 연결 설정 변경은 59 운영 테넌트 DB 쓰기다. 관리 API(플랫폼 관리자 임퍼소네이션)로 바꿔 어댑터 캐시도 같이 비운다
- work03 에 토큰이 들어가면 지금 토큰이 없어 쓰지 못하던 bp 계열 work03 구성원 연결도 쓸 수 있게 된다

## 4. 진행 절차(승인 뒤)

1. 사용자가 3-2 명령으로 work03 토큰을 넣는다
2. 59 work03 폴더의 토큰 기한(파일의 issued_at, expires_at)만 확인한다
3. 맥 `~/.claude/bin/accounts.conf` 에서 work03 줄을 주석으로 돌린다(①일 때)
4. 승인된 범위의 연결 `config.config_dir` 을 `/home/appuser/.claude-accounts/work03` 으로 바꾼다
5. lexflow 실행기 기록에서 `configDir=.../work03` 으로 CLI 가 뜨는지 확인한다
6. lexflow 짧은 실행 1건(지어낸 사건)으로 완료를 본다. lexflow 키는 `lexflow/.secrets/aimbase_lexflow.env` 를 `set -a; . <파일>; set +a` 로만 읽는다

## 5. 결과 (2026-12-06)

| 항목 | 결과 | 본 곳 |
|---|---|---|
| 맥 새 탭 배정 | accounts.conf 의 work03 줄을 주석으로 돌리고 사유를 적었다. 배정 현황에서 work03 이 빠졌다 | 맥 pick_account.py --status |
| work03 1년 토큰 | 사용자가 3-2 ① 명령으로 넣었다. 07:23:02 KST 발급, 2027-12-06 기한 | 59 work03/oauth-token.json 의 issued_at, expires_at(값은 열지 않음) |
| 연결 이동 | 9개 모두 `config.config_dir` 을 local-agent-1 에서 work03 으로 바꿨다. 관리 API(PUT)로 바꿨고 다른 설정값은 그대로다 | 바꾼 뒤 다시 읽은 연결 설정 |
| 실행기 계정 | 바꾼 뒤 lexflow 실행기가 띄운 CLI 4개가 모두 `configDir=.../work03` 이고 한도 거절이 없다 | 59 lexflow 실행기 기록 |
| lexflow 확인 실행 | 1684deb2(평가용 가상 사건 hold_h01, 소장): completed, 217초, 2회 반복, loop_exhausted false, 초안 HTML 있음, 오류 없음 | 운영 lexflow-draft 실행 결과 |

AWS(chaws) 실행기에도 work03 토큰(2026-11-16 발급)이 따로 있다. 59 에 새로 받은 토큰과는 다른 토큰이다. AWS 쪽 토큰이 계속 유효한지는 확인하지 않았다. 이번 주 AWS 는 work03 을 쓰지 않았다.

## 6. 범위 밖

- bp 계열 연결 묶음의 work01, work02 구성원도 맥 작업 창과 계정을 같이 쓴다. 이번 건은 local-agent-1 을 쓰는 연결만 옮긴다. 묶음 구성원 분리는 별건 후보다
- docker-compose.prod.yml 의 실행기 주석(「OAuth 계정은 bidding 과 공유」)은 계정이 연결 설정으로 정해지는 지금 구조와 맞지 않는다. 계정은 compose 로 정해지지 않으므로 이번 건에서는 고치지 않는다
