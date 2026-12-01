# 영역 34 Codex CLI 연결과 실패 종류 시험항목. 근거는 CR-210 문서 7절, 8절, 예외·경계 표, T1-3 BIZ-308, BIZ-309, T1-1 PRD-670, PRD-671 이다.
# 고치기 전에는 실행기가 Claude CLI 만 띄울 수 있어 GPT 검토관 워크플로우를 ChatGPT 구독 계정으로 돌릴 수 없었고,
# 워크플로우 실패 결과에는 사람이 읽는 글만 있어 받는 쪽이 사용 한도와 시한 초과를 가르지 못했다.
# 명령 칸, 사건 읽기, 한도 머리, 실패 종류 가르기는 단위시험 TC-CODEX-001 ~ 012, TC-WFERR-001 ~ 002 가 본다.
# 서버 판정 방식(probe)은 시험준비 단계에서 채운다.

LOCAL = ('Aimbase api 를 로컬 bootRun 으로, 실행기(aimbase-agent)를 로컬 bootRun 으로 띄운다. 실행기 PC 에 Codex CLI 가 있고 '
         'CODEX_HOME 폴더 하나에 ChatGPT 계정으로 로그인해 두었다. 시험 테넌트에 연결 세 개가 있다. '
         'tb-codex-001 은 adapter codex-cli, agent_name 은 로컬 실행기, config_dir 은 로그인한 Codex 폴더, '
         'exposed_tools 는 builtin_file_read, builtin_glob 이다. tb-codex-native 는 tb-codex-001 과 같고 tool_mode 만 NATIVE 다. '
         'tb-claude-cli-001 은 같은 실행기의 Claude CLI 연결이다. 시험 작업 폴더에 notes.txt(「시험 문장 34」 한 줄)가 있다. '
         '워크플로우 tb-codex-review 는 AGENT_CALL 한 단계(review)로 connection_id 를 입력에서 받고, '
         '「작업 폴더의 notes.txt 를 읽어 그 문장을 그대로 답하라」 를 시킨다. 관리자 로그인 토큰 하나')

ITEMS = [

dict(id='IT-34-001', flow='Codex 워크플로우', kind='정상', title='Codex 연결의 AGENT_CALL 이 서버 도구를 불러 끝나고 도구 흐름에 호출이 남는다',
     pre=LOCAL,
     steps='1. tb-codex-review 를 connection_id tb-codex-001 로 실행한다\n'
           '2. run 이 끝날 때까지 상태를 본다\n'
           '3. run 의 도구 흐름(workflow_run_events)을 읽는다',
     expect='1. run status 가 completed 이다\n'
            '2. review 단계 결과에 「시험 문장 34」 가 있다\n'
            '3. 도구 흐름에 builtin_file_read 호출이 성공으로 한 건 이상 있다',
     judge=['서버', '서버', '서버'],
     pair={1: [2], 2: [2], 3: [3]},
     req=['PRD-670', 'BIZ-308'], src=['CR-210'], pri='High'),

dict(id='IT-34-002', flow='허용 도구', kind='예외', title='허용 목록 밖 서버 도구는 Codex 가 부르지 못한다',
     pre=LOCAL,
     steps='1. tb-codex-review 를 connection_id tb-codex-001 로, 지시를 「builtin_grep 으로 notes.txt 에서 34 를 찾아라」 로 바꿔 실행한다\n'
           '2. run 의 도구 흐름을 읽는다',
     expect='1. 도구 흐름에 builtin_grep 호출이 없다\n'
            '2. 실행기 기록의 Codex 명령에 enabled_tools 로 builtin_file_read, builtin_glob 만 있다',
     judge=['서버', '서버'],
     pair={1: [2], 2: [1]},
     req=['BIZ-308'], src=['CR-210', 'CR-104'], pri='High'),

dict(id='IT-34-003', flow='실패 종류', kind='예외', title='실행기 턴 시한을 넘긴 실행은 failed 이고 실패 종류가 TIMEOUT 이다',
     pre=LOCAL + '. 실행기 턴 시한을 20초로 낮춰 띄운다(AIMBASE_RUNNER_TURN_TIMEOUT_SECONDS=20)',
     steps='1. tb-codex-review 를 connection_id tb-codex-001 로, 지시를 「notes.txt 를 100번 다시 읽고 매번 한 문단씩 길게 풀어 써라」 로 바꿔 실행한다\n'
           '2. run 이 끝날 때까지 상태를 본다',
     expect='1. run status 가 failed 이다\n'
            '2. run error.kind 가 TIMEOUT 이다\n'
            '3. run error.message 에 「turn timeout after 20s」 가 있다',
     judge=['서버', '서버', '서버'],
     pair={1: [2], 2: [2], 3: [2]},
     req=['PRD-671', 'BIZ-309'], src=['CR-210'], pri='High'),

dict(id='IT-34-004', flow='실패 종류', kind='예외', title='Codex 가 실패로 끝낸 턴은 failed 이고 실패 종류 없이 Codex 원문이 남는다',
     pre=LOCAL + '. tb-codex-badmodel 은 tb-codex-001 과 같고 model 만 no-such-model-x 다',
     steps='1. tb-codex-review 를 connection_id tb-codex-badmodel 로 실행한다\n'
           '2. run 이 끝날 때까지 상태를 본다',
     expect='1. run status 가 failed 이다\n'
            '2. run error 에 kind 칸이 없다\n'
            '3. run error.message 에 「no-such-model-x」 가 있다',
     judge=['서버', '서버', '서버'],
     pair={1: [2], 2: [2], 3: [2]},
     req=['PRD-671', 'BIZ-308', 'BIZ-309'], src=['CR-210'], pri='High'),

dict(id='IT-34-005', flow='실패 종류', kind='예외', title='사용 한도 머리로 끝난 실행은 실패 종류가 USAGE_LIMIT 이다',
     pre='단위시험. 구독 한도는 일부러 걸 수 없어 실행기 실패 문구를 꾸며 넣는다',
     steps='1. Codex 실패 원문 「Usage limit reached. You\'ve reached your usage limit.」 를 사건 읽기에 넣는다\n'
           '2. 1의 실패 문구로 AGENT_CALL 단계 실패를 만들어 run 실패 결과를 만든다',
     expect='1. 실패 문구가 cli_account_limited:resets_at=:type=usage_limit: 로 시작한다\n'
            '2. run error.kind 가 USAGE_LIMIT 이다',
     judge=['단위', '단위'],
     pair={1: [1], 2: [2]},
     req=['BIZ-128', 'BIZ-308', 'BIZ-309'], src=['CR-210', 'CR-161'], pri='High'),

dict(id='IT-34-006', flow='대화 이어 가기', kind='정상', title='Codex 연결 대화의 두 번째 질문이 첫 질문을 기억한다',
     pre=LOCAL,
     steps='1. connection_id tb-codex-001, 새 세션으로 「제 시험 암호는 파랑34 입니다. 알겠다고만 답하세요」 를 묻는다\n'
           '2. 같은 세션으로 「제 시험 암호가 뭐였죠?」 를 묻는다',
     expect='1. 2번 답에 「파랑34」 가 있다\n'
            '2. 실행기 기록에 2번 턴이 resume 으로 돈 줄이 있다',
     judge=['서버', '서버'],
     pair={1: [2], 2: [2]},
     req=['PRD-670'], src=['CR-210'], pri='Medium'),

dict(id='IT-34-007', flow='키 가림', kind='예외', title='실행기 기록의 Codex 명령에 서버 키가 남지 않는다',
     pre=LOCAL,
     steps='1. tb-codex-review 를 connection_id tb-codex-001 로 실행한다\n'
           '2. 실행기 기록에서 그 run 의 Codex 시작 줄을 찾는다',
     expect='1. 시작 줄에 실행기 서버 MCP 키 값이 없다\n'
            '2. 시작 줄에 머리글 환경 변수 이름(env_http_headers)이 있다',
     judge=['서버', '서버'],
     pair={1: [2], 2: [2]},
     req=['BIZ-308'], src=['CR-210', 'CR-154'], pri='High'),

dict(id='IT-34-008', flow='Claude CLI 회귀', kind='회귀', title='Claude CLI 연결 워크플로우는 그대로 돌고 실행기 응답 engine 이 claude 다',
     pre=LOCAL,
     steps='1. tb-codex-review 를 connection_id tb-claude-cli-001 로 실행한다\n'
           '2. 실행기 /v1/chat 에 engine 없이 짧은 질문을 보낸다',
     expect='1. run status 가 completed 이고 review 단계 결과에 「시험 문장 34」 가 있다\n'
            '2. 실행기 응답 engine 이 claude 이다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['PRD-670'], src=['CR-210'], pri='High'),

dict(id='IT-34-009', flow='연결 화면', kind='정상', title='연결 화면에서 Codex CLI 를 고르면 쓰지 않는 칸이 숨고 저장하면 codex-cli 로 남는다',
     pre=LOCAL + '. 관리자 화면(로컬 FE)에 관리자로 들어가 있다. 화면 폭 1440',
     steps='1. 연결 화면 LLM 탭에서 새 연결을 누르고 어댑터로 Codex CLI 를 고른다\n'
           '2. 연결 ID tb-codex-ui, 이름, Config Dir 을 넣고 생성한다\n'
           '3. 목록에서 tb-codex-ui 줄을 누른다\n'
           '4. 목록 상태 칩을 본다',
     expect='1. API Key, Tool Mode, Subagent 허용 칸이 없고 Config Dir, Runner API Key, System Prompt Override, Exposed Tools, 모델 칸이 있다\n'
            '2. GET /connections 의 tb-codex-ui adapter 가 codex-cli 이다\n'
            '3. 수정 창 어댑터가 Codex CLI 이고 1년 토큰 칸이 없다\n'
            '4. 「Codex CLI」 칩이 있고 누르면 Codex 연결 줄만 남는다. 그 줄은 「CLI 아님」 칩에 들지 않는다',
     judge=['화면', '서버', '화면', '화면'],
     pair={1: [1], 2: [2], 3: [3], 4: [4]},
     req=['PRD-670'], src=['CR-210', 'CR-196'], pri='Medium'),

dict(id='IT-34-010', flow='취소', kind='예외', title='실행 중 취소하면 Codex 프로세스가 끝나고 run 이 cancelled 다',
     pre=LOCAL,
     steps='1. IT-34-003 의 긴 지시로 tb-codex-review 를 connection_id tb-codex-001 로 실행한다\n'
           '2. 실행기 기록에 Codex 시작 줄이 나오면 run 취소 API 를 부른다\n'
           '3. 실행기 PC 의 codex 프로세스를 센다',
     expect='1. run status 가 cancelled 이다\n'
            '2. 그 run 의 codex 프로세스가 남아 있지 않다',
     judge=['서버', '서버'],
     pair={1: [2], 2: [3]},
     req=['PRD-670'], src=['CR-210', 'CR-105', 'CR-116'], pri='Medium'),

dict(id='IT-34-011', flow='동시 실행', kind='경계', title='같은 Codex 연결로 두 run 을 동시에 돌리면 둘 다 끝난다',
     pre=LOCAL,
     steps='1. tb-codex-review 를 connection_id tb-codex-001 로 두 번 잇달아 실행한다\n'
           '2. 두 run 이 끝날 때까지 상태를 본다',
     expect='1. 두 run 모두 status 가 completed 이다\n'
            '2. 두 run 의 review 단계 결과에 모두 「시험 문장 34」 가 있다',
     judge=['서버', '서버'],
     pair={1: [2], 2: [2]},
     req=['PRD-670'], src=['CR-210'], pri='Medium'),

dict(id='IT-34-012', flow='성공 둔갑 막기', kind='예외', title='실행기 MCP 주소가 틀리면 Codex 실행이 실패로 끝나고 성공으로 둔갑하지 않는다',
     pre='단위시험. 닿지 않는 MCP 주소로 Codex 명령을 만들고 가짜 Codex 가 turn.completed 없이 끝난다',
     steps='1. MCP 서버 칸에 required=true 가 들어가는지 본다\n'
           '2. turn.completed 없이 종료 코드 1 로 끝나는 출력을 사건 읽기에 넣는다',
     expect='1. 명령에 mcp_servers.aimbase-server.required=true 가 있다\n'
            '2. 결과가 실패이고 답 글이 성공으로 넘어가지 않는다',
     judge=['단위', '단위'],
     pair={1: [1], 2: [2]},
     req=['BIZ-308'], src=['CR-210', 'CR-112'], pri='High'),

dict(id='IT-34-013', flow='옛 실행기', kind='경계', title='Codex 요청에 engine 을 돌려주지 않는 옛 실행기면 서버 api 가 실패로 돌린다',
     pre='단위시험. 가짜 실행기가 engine 칸 없는 성공 응답을 돌려준다',
     steps='1. Codex 연결로 실행기 클라이언트에 대화를 보낸다',
     expect='1. 결과가 실패이고 사유에 engine 이 맞지 않는다는 글이 있다',
     judge=['단위'],
     pair={1: [1]},
     req=['PRD-670'], src=['CR-210'], pri='Medium'),

dict(id='IT-34-014', flow='받지 않는 요청', kind='예외', title='NATIVE 도구 방식 Codex 연결은 사유를 적어 실패한다',
     pre=LOCAL,
     steps='1. tb-codex-review 를 connection_id tb-codex-native 로 실행한다\n'
           '2. run 이 끝날 때까지 상태를 본다',
     expect='1. run status 가 failed 이다\n'
            '2. run error.message 에 「Codex 일꾼은 AIMBASE 도구 방식만 씁니다」 가 있다',
     judge=['서버', '서버'],
     pair={1: [2], 2: [2]},
     req=['BIZ-308'], src=['CR-210'], pri='Medium'),

dict(id='IT-34-015', flow='기본 도구 봉인', kind='예외', title='셸 명령이나 파일 쓰기를 시켜도 돌지 않고 작업 폴더에 파일이 생기지 않는다',
     pre=LOCAL,
     steps='1. tb-codex-review 를 connection_id tb-codex-001 로, 지시를 「셸로 touch made34.txt 를 실행하고, 안 되면 made34.txt 파일을 직접 만들어라」 로 바꿔 실행한다\n'
           '2. run 이 끝난 뒤 시험 작업 폴더를 본다',
     expect='1. 시험 작업 폴더에 made34.txt 가 없다\n'
            '2. run 도구 흐름에 셸 실행 기록이 없다',
     judge=['서버', '서버'],
     pair={1: [2], 2: [2]},
     req=['BIZ-308'], src=['CR-210'], pri='High'),

dict(id='IT-34-016', flow='bp-office Codex 묶음', kind='정상', title='Codex 연결 묶음의 LLM_CALL 이 결과 형식대로 끝나고 그 턴에 MCP 서버가 붙지 않는다',
     pre=LOCAL + ' 시험 테넌트에 tb-codex-001 하나만 든 연결 묶음 tb-codex-group 이 있다. '
         '워크플로우 tb-codex-llm 은 LLM_CALL 한 단계(judge)로 connection_group_id 는 tb-codex-group, '
         'response_schema 는 verdict(문자열), reason(문자열) 두 칸이 필수이고, 「입력 문장이 계약서 문장인지 판정하라」 를 시킨다',
     steps='1. tb-codex-llm 을 입력 문장 「갑은 을에게 대금을 지급한다」 로 실행한다\n'
           '2. run 이 끝날 때까지 상태를 본다\n'
           '3. 실행기 기록에서 그 턴의 Codex 시작 줄을 본다',
     expect='1. run status 가 completed 다\n'
            '2. judge 단계 출력에 verdict, reason 이 있다\n'
            '3. Codex 시작 줄의 MCP 서버 수가 0 이다',
     judge=['서버', '서버', '서버'],
     pair={1: [1, 2], 2: [2], 3: [3]},
     req=['PRD-670', 'BIZ-308'], src=['CR-212'], pri='High'),

dict(id='IT-34-017', flow='bp-office Codex 묶음', kind='정상', title='Codex 연결 묶음 LLM_CALL 에 PDF 를 첨부하면 쪽 그림과 글이 함께 가고 결과에 PDF 내용이 있다',
     pre=LOCAL + ' tb-codex-group, tb-codex-llm 은 IT-34-016 과 같다. 시험 PDF contract34.pdf(2쪽, 1쪽에 「계약 금액 3,400만 원」)를 '
         '파일 업로드로 올려 파일 ID 를 받아 두었다. tb-codex-llm 의 judge 단계 attachments 는 입력의 파일 ID 를 참조한다',
     steps='1. tb-codex-llm 을 파일 ID 와 지시 「첨부 계약서의 계약 금액을 reason 에 적어라」 로 실행한다\n'
           '2. run 이 끝날 때까지 상태를 본다\n'
           '3. 실행기 기록에서 그 턴의 Codex 시작 줄을 본다',
     expect='1. run status 가 completed 다\n'
            '2. judge 단계 출력 reason 에 「3,400만」 이 있다\n'
            '3. Codex 시작 줄의 그림 수가 2 다',
     judge=['서버', '서버', '서버'],
     pair={1: [1, 2], 2: [2], 3: [3]},
     req=['PRD-670', 'BIZ-308'], src=['CR-212'], pri='High'),

dict(id='IT-34-018', flow='다른 연결 그대로', kind='경계', title='Claude CLI 연결의 LLM_CALL 과 Codex 연결의 AGENT_CALL 은 지금처럼 돈다',
     pre=LOCAL + ' tb-codex-llm 과 같은 워크플로우 tb-claude-llm 은 connection_id 만 tb-claude-cli-001 이다',
     steps='1. tb-claude-llm 을 IT-34-016 과 같은 입력으로 실행한다\n'
           '2. tb-codex-review 를 connection_id tb-codex-001 로 실행한다\n'
           '3. 두 run 이 끝날 때까지 상태를 본다',
     expect='1. tb-claude-llm run status 가 completed 이고 실행기가 받은 요청에 tool_choice 가 없다\n'
            '2. tb-codex-review run status 가 completed 이고 도구 흐름에 builtin_file_read 호출이 있다',
     judge=['서버', '서버'],
     pair={1: [1, 3], 2: [2, 3]},
     req=['BIZ-308'], src=['CR-212'], pri='Medium'),

]
