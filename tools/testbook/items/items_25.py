# 영역 25 스킬 스크립트 단계 시험항목. 근거는 CR-199 문서 3절(3-1 config, 3-2 입출력 규약, 3-3 결과와 참조,
# 3-4 실패, 3-5 실행 기록, 3-6 저장 검증, 3-7 편집 화면)과 T3-7 18절, BIZ-285 다.
# 시험은 로컬이나 별도 워크플로우에서 한다. 59 의 lexflow 운영 워크플로우는 쓰지 않는다.

LOCAL = ('로컬 Aimbase api(bootRun)와 실행 컨테이너(skill-sandbox), 시험 테넌트에 LLM 연결 하나. '
         '시험 스킬 묶음 cr199-script 에 scripts/filter.py(input.plan.laws 에서 input.parties 이름이 든 항목을 버리고 '
         '조 번호를 4자리로 맞춰 {"laws": [...], "summary": "..."} 를 낸다), scripts/fail.py(stderr 에 한 줄 쓰고 종료 코드 2)를 올린 상태')

ITEMS = [

dict(id='IT-25-001', flow='스킬 스크립트 값 가공', kind='정상', title='스크립트가 거른 목록을 FOREACH 가 돌고 요약 글이 LLM 요청문에 실린다',
     pre=LOCAL + '. 워크플로우 cr199-test: query(SKILL_SCRIPT, script scripts/filter.py, input plan {{input.plan}}, parties {{input.parties}}), '
                 'each(FOREACH items {{query.output.laws}}), write(LLM_CALL, prompt 에 {{query.output.summary}})',
     steps='1. input.plan.laws 에 당사자 이름이 든 항목 하나와 든 것 없는 항목 둘, input.parties 에 그 이름을 주고 워크플로우를 실행해 끝날 때까지 조회한다\n'
           '2. 실행 조회(GET /api/v1/workflows/runs/{runId})의 query, each 단계 결과를 본다\n'
           '3. write 단계의 LLM 요청 기록(실행 사건 조회)을 본다',
     expect='1. 실행이 completed 로 끝난다\n'
            '2. query 결과 output 이 객체이고 laws 는 항목 2개 목록이며 당사자 이름이 없다. exit_code 0, duration_ms 가 있다. each 의 item_count 가 2 다\n'
            '3. 요청문에 summary 글이 그대로 있다(Java 객체 꼴 글이 아니다)',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-642', 'BIZ-285'], src=['CR-199'], pri='High'),

dict(id='IT-25-002', flow='스킬 스크립트 실패', kind='예외', title='스크립트가 0 이 아닌 코드로 끝나면 단계가 실패하고 까닭과 stderr 가 남는다',
     pre=LOCAL + '. cr199-test 의 query 를 scripts/fail.py 로 바꾼 워크플로우',
     steps='1. 워크플로우를 실행해 끝날 때까지 조회한다\n'
           '2. 실행 조회의 오류 문구와 실행 사건 조회의 query 단계 도구 사건을 본다',
     expect='1. 실행이 failed 로 끝나고 each, write 는 돌지 않는다\n'
            '2. 오류 문구가 SKILL_SCRIPT step \'query\': exit code 2: 로 시작하고 stderr 한 줄이 이어진다. 도구 이름 skill_script 의 도구 사용, 도구 결과 사건이 있고 결과는 실패다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['BIZ-285'], src=['CR-199']),

dict(id='IT-25-003', flow='스킬 스크립트 설정 오류', kind='예외', title='script 가 빈 SKILL_SCRIPT 단계는 저장 때 400 이다',
     pre='로컬 api, 시험 테넌트 API 키',
     steps='1. config 에 skill 만 있고 script 가 없는 SKILL_SCRIPT 단계 하나짜리 워크플로우를 저장(POST /api/v1/workflows)한다\n'
           '2. 같은 단계를 FOREACH body 로 둔 워크플로우를 저장한다',
     expect='1. 400 이고 문구에 config.script 가 있다\n'
            '2. 400 이고 문구에 config.script 가 있다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['PRD-642'], src=['CR-199']),

dict(id='IT-25-004', flow='스킬 스크립트 화면', kind='정상', title='편집 화면에서 스킬 스크립트 단계를 넣고 저장한 뒤 다시 열어도 설정이 그대로다',
     pre='로컬 화면, 테넌트 관리자 로그인, 빈 워크플로우 하나',
     steps='1. 워크플로우 편집 단계 목록에서 「스킬 스크립트」 를 끌어 놓고 스킬, 판 1, 스크립트, 시간 한도 30, 입력 JSON 을 채워 저장한다\n'
           '2. 워크플로우 상세 조회(GET /api/v1/workflows/{id})의 그 단계를 본다\n'
           '3. 편집 화면을 다시 열어 아무것도 바꾸지 않고 저장한 뒤 다시 조회한다',
     expect='1. 저장이 성공한다\n'
            '2. type 이 SKILL_SCRIPT 이고 version, timeout_seconds 는 숫자, input 은 객체다\n'
            '3. 저장이 성공하고 config 가 2 와 같다',
     judge=['화면', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-642'], src=['CR-199'], pri='Medium'),

]
