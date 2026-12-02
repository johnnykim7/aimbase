# CR-213 work02, work03 계정 정비: 사용자가 할 일

- 작성: 2026-12-02, Aimbase 창
- 대상 서버: 59 개발기
- 토큰 값과 승인 코드는 대화, 메시지, 문서 어디에도 적지 않습니다. 화면의 입력 칸에만 넣습니다

## 1. work03 (토큰 없음)

확인한 것: 59 에서 work03 연결을 부르면 `cli_account_token_missing:/home/appuser/.claude-accounts/work03` 으로 실패합니다.

1. 브라우저의 새 시크릿 창에서 claude.ai 에 work03 메일 계정으로 로그인합니다. 다른 계정이 로그인된 창을 쓰면 그 계정의 토큰이 발급됩니다
2. 맥 터미널에서 `claude setup-token` 을 실행합니다
3. 터미널에 나온 주소를 1번의 시크릿 창에서 열고 승인합니다. 승인 코드가 나오면 터미널에 붙여 넣습니다
4. 터미널에 나온 1년 토큰 값(`sk-ant-oat01-` 로 시작)을 복사합니다
5. `http://59.8.160.12:3200` 에 플랫폼 관리자로 로그인하고 플랫폼 메뉴 「실행기 계정 토큰」 을 엽니다
6. 찾기 칸에 `work03` 을 넣습니다. 1년 토큰 칸이 「없음」 인 줄이 나옵니다
7. 아래 표의 세 줄을 차례로 눌러 「1년 토큰」 창에 같은 값을 붙여 넣고 「토큰 넣기」 를 누릅니다. 「넣었습니다. 기한 …」 이 보이면 끝입니다

| 순번 | 테넌트 | 실행기 | 함께 해결되는 곳 |
|---|---|---|---|
| 1 | bp_office | cli-runner-bp-office | 같은 서버 폴더를 쓰는 cli-runner-bp-3plgw, cli-runner-bp-wes |
| 2 | bp_wes | cli-runner-bp-wes-cs | 이 실행기만 |
| 3 | bp_wes | cli-runner-bp-wes-assist | 이 실행기만 |

8. 터미널 창을 닫습니다

bp-office 만 급하면 1번 줄만 넣어도 됩니다.

## 2. work02 (조직이 Claude Code 구독 사용을 막음)

확인한 것: 모델을 바꾼 뒤에도 같은 오류가 납니다. bp_office, bp_3plgw, bp_wes 의 work02 연결 4개를 불러 모두 실패했습니다. 토큰은 들어 있고 기한은 2027-11-16 입니다.

> Your organization has disabled Claude subscription access for Claude Code · Use an Anthropic API key instead, or ask your admin to enable access

Claude Code 공식 문서는 이 오류를 Anthropic 서버의 조직 설정이라고 설명합니다. 같은 계정으로 다시 로그인해도 같은 오류가 나고, 59 설정으로는 풀 수 없습니다.

1. 브라우저의 새 시크릿 창에서 claude.ai 에 work02 메일 계정으로 로그인합니다
2. 설정의 결제 화면에서 Max 구독이 살아 있는지 봅니다. 끊겼거나 결제가 실패했으면 다시 결제합니다
3. 조직 관리 설정에 Claude Code 사용을 허용하는 항목이 있으면 켭니다
4. 항목이 없으면 `https://support.claude.com` 에 위 오류 문구를 붙여 문의합니다. 공식 문서도 관리자에게 그 항목이 보이지 않으면 지원에 문의하라고 안내합니다
5. 풀리면 컨타에 알려 주십시오. 먼저 지금 토큰으로 다시 불러 봅니다. 그래도 실패하면 1절의 방법으로 work02 토큰을 새로 받아 「바꾸기」 로 넣습니다

2번의 구독 문제는 추정입니다. 59 계정 폴더에는 개인 조직의 Max 구독으로 적혀 있지만 로그인할 때 저장된 값이라 지금 상태는 계정 화면에서만 보입니다. 같은 오류를 개인 구독에서 겪었다는 외부 신고도 여럿 있습니다.

## 3. 그때까지의 동작

- 연결 묶음 `cli-runner-bp-office-rr` 은 세 계정을 차례로 씁니다
- work03 차례는 서버가 다음 계정으로 넘깁니다
- work02 차례는 다음 계정으로 넘어가지 않고 그 호출이 실패합니다. 서버가 이 오류를 계정 문제로 분류하지 않기 때문입니다
- bp_3plgw 와 bp_wes 의 묶음도 같은 계정을 쓰므로 같은 일이 생깁니다(묶음 호출은 하지 않아 추정)

## 근거

- Claude Code 오류 안내: https://code.claude.com/docs/en/errors (2026-12-02 조회)
- 개인 구독 신고: https://github.com/anthropics/claude-code/issues/68212, https://github.com/anthropics/claude-code/issues/82700
- 토큰 화면: `docs/guides/aimbase-ops-guide.md` 2-22, 3-1
