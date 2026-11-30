# 영역 35 단계 시한과 실행기 턴 시한 시험항목. 근거는 CR-192 문서 3절, 7절, 9절과 예외·경계 표, T1-3 BIZ-310, T1-1 PRD-210 이다.
# 고치기 전에는 AGENT_CALL 단계가 timeout_ms 로 30분을 주어도 CLI 실행기가 자기 설정 시한(우진비드 600초)에 턴을 끊었다.
# 값 전달과 상한, 세는 때는 단위시험 TC-TURN-001 ~ 007 이 본다. 서버 판정 방식(probe)은 시험준비 단계에서 채운다.

LOCAL = ('로컬 Aimbase api(bootRun)와 로컬 CLI 실행기가 돌고 있다. 실행기 설정 시한 AIMBASE_RUNNER_TURN_TIMEOUT_SECONDS 는 20, '
         '상한 AIMBASE_RUNNER_MAX_TURN_TIMEOUT_SECONDS 는 120 이다. 시험 테넌트에 이 실행기를 쓰는 Claude CLI 연결 하나와 관리자 로그인 토큰 하나가 있다. '
         '시험 워크플로우는 AGENT_CALL 단계 하나로, 프롬프트는 「bash 로 sleep <초> 를 실행한 뒤 끝 이라고만 답하라」 이다. '
         '워크플로우 실행은 POST /api/v1/workflows/{id}/run 으로 하고 결과는 실행 조회로 본다')

ITEMS = [

dict(id='IT-35-001', flow='단계 시한 따르기', kind='정상', title='단계 시한이 실행기 설정 시한보다 길면 실행기가 끊지 않고 끝까지 돈다',
     pre=LOCAL,
     steps='1. AGENT_CALL 단계 timeout_ms 90000, 프롬프트의 sleep 40 초로 워크플로우를 실행한다\n'
           '2. 실행이 끝날 때까지 기다려 실행 결과를 조회한다',
     expect='1. 실행 상태가 완료이고 단계 결과에 끝 이 있다\n'
            '2. 실행 결과 error 가 비어 있고 turn timeout 문구가 없다\n'
            '3. 실행기 기록에 이 실행의 턴 시한 90초가 남는다',
     judge=['서버', '서버', '서버'],
     pair={1: [2], 2: [2], 3: [1]},
     req=['BIZ-310', 'PRD-210'], src=['CR-192'], pri='High'),

dict(id='IT-35-002', flow='단계 시한 따르기', kind='예외', title='단계에 timeout_ms 가 없으면 실행기 설정 시한으로 끊는다',
     pre=LOCAL,
     steps='1. AGENT_CALL 단계에 timeout_ms 를 적지 않고 프롬프트의 sleep 40 초로 워크플로우를 실행한다\n'
           '2. 실행이 끝날 때까지 기다려 실행 결과를 조회한다',
     expect='1. 단계 결과가 실패이고 실행 결과 error 에 timed out 이나 turn timeout after 20s 가 있다\n'
            '2. 실행기 기록에 이 실행의 턴 시한이 남지 않고 설정 시한 20초로 끊긴다',
     judge=['서버', '서버'],
     pair={1: [2], 2: [1]},
     req=['BIZ-310'], src=['CR-192'], pri='High'),

dict(id='IT-35-003', flow='시한 실패 모양', kind='예외', title='단계 시한이 지나면 실행 결과에 시한 실패로 남는다',
     pre=LOCAL,
     steps='1. AGENT_CALL 단계 timeout_ms 30000, 재시도 끔, 프롬프트의 sleep 60 초로 워크플로우를 실행한다\n'
           '2. 실행이 끝날 때까지 기다려 실행 결과를 조회한다\n'
           '3. 같은 단계로 재시도 1회를 켜고 다시 실행해 결과를 조회한다',
     expect='1. 2번 실행 결과 error 가 {"step": "<단계 id>", "error": "AGENT_CALL failed: Subagent execution timed out"} 모양이다\n'
            '2. 실행기 기록에 그 턴이 30초 근처에서 끊기고 일꾼이 닫힌 기록이 있다\n'
            '3. 3번 재시도도 새 요청의 30초로 다시 세어 끝난다(앞 턴이 일꾼을 잡고 있어 오래 기다리지 않는다)',
     judge=['서버', '서버', '서버'],
     pair={1: [2], 2: [1], 3: [3]},
     req=['BIZ-310'], src=['CR-192'], pri='High'),

dict(id='IT-35-004', flow='상한', kind='경계', title='단계 시한이 실행기 상한보다 길면 상한에서 끊고 기록을 남긴다',
     pre=LOCAL,
     steps='1. AGENT_CALL 단계 timeout_ms 600000, 프롬프트의 sleep 150 초로 워크플로우를 실행한다\n'
           '2. 실행이 끝날 때까지 기다려 실행 결과를 조회한다',
     expect='1. 실행 결과 error 에 turn timeout after 120s 가 있다\n'
            '2. 실행기 기록에 요청 600초를 상한 120초로 줄였다는 경고가 있다',
     judge=['서버', '서버'],
     pair={1: [2], 2: [1]},
     req=['BIZ-310'], src=['CR-192'], pri='Medium'),

dict(id='IT-35-005', flow='다른 호출', kind='정상', title='채팅은 단계 시한과 관계없이 실행기 설정 시한을 쓴다',
     pre=LOCAL,
     steps='1. 같은 CLI 연결로 POST /api/v1/chat/completions 에 「bash 로 sleep 40 을 실행한 뒤 끝 이라고만 답하라」 를 보낸다\n'
           '2. 실행기 기록을 본다',
     expect='1. 실행기로 간 요청 본문에 turn_timeout_ms 가 없다\n'
            '2. 응답이 실패이고 turn timeout after 20s 문구가 있다',
     judge=['서버', '서버'],
     pair={1: [2], 2: [1]},
     req=['BIZ-310'], src=['CR-192'], pri='Medium'),

dict(id='IT-35-006', flow='연결 시한', kind='경계', title='실행기 실시간 응답이 단계 시한 안에서는 연결 시한에 끊기지 않는다',
     pre=LOCAL + '. 실행기 AIMBASE_AGENT_ASYNC_TIMEOUT_MS 는 30000, 서버 ANTHROPIC_CLI_HTTP_TIMEOUT_SECONDS 는 30 으로 둔다',
     steps='1. 실행기를 다시 띄우고 기동 기록의 실시간 응답 시한을 본다\n'
           '2. AGENT_CALL 단계 timeout_ms 90000, 프롬프트의 sleep 50 초로 워크플로우를 실행한다\n'
           '3. 실행이 끝날 때까지 기다려 실행 결과를 조회한다',
     expect='1. 기동 기록의 실시간 응답 시한이 30000 이 아니라 줄 서기 + MCP 연결 + 상한 120초를 덮는 값이다\n'
            '2. 실행 상태가 완료이고 단계 결과에 끝 이 있다(서버도 실행기도 30초에 끊지 않는다)',
     judge=['서버', '서버'],
     pair={1: [1], 2: [3]},
     req=['BIZ-310'], src=['CR-192'], pri='Medium'),

]
