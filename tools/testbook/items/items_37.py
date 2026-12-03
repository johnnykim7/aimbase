# 영역 37 회사 시스템 DB 연결과 읽기 시험항목. 근거는 CR-215 문서 4절, 5절(bp-office 계약 v1)과 예외·경계 표, T1-3 BIZ-316 ~ 318, T1-1 PRD-672 ~ 674 다.
# 고치기 전에는 DB 계정을 받는 연결 종류가 없었고, 연결 시험이 접속하지 않고 정상을 돌려주었으며, bp-office 는 실행 입력에 비밀번호를 실어 지시문의 psql 로 읽었다.
# 칸 검사, 가림, 쓰기 권한 판정, 문장 검사, 범위는 단위시험 TC-CDB-001 ~ 012 가 본다. 서버 판정 방식(probe)은 시험준비 단계에서 채운다.

LOCAL = ('로컬 Aimbase api(bootRun)와 로컬 CLI 실행기가 돌고 있다. DB 는 개발기 aimbase DB 다. 시험 테넌트에 관리자 로그인 토큰과 이 실행기를 쓰는 Claude CLI 연결이 있다. '
         '시험 대상은 개발기 회사 시스템 DB 의 읽기 계정(쓰기 권한 없음)과 쓰기 계정(표 INSERT 권한 있음)이다')

WF = ('시험 워크플로우는 LLM_CALL 단계 하나로, 연결은 위 CLI 연결, config 에 "db_connections": "{{input.companySystems}}" 가 있고, '
      '지시문은 「company_db_query 도구로 <표> 의 행 수를 세어 숫자만 답하라」 이다. 워크플로우 실행은 POST /api/v1/workflows/{id}/run 으로 하고 결과는 실행 조회와 실행 이벤트로 본다')

ITEMS = [

dict(id='IT-37-001', flow='등록', kind='정상', title='회사 시스템 DB 읽기 계정을 연결로 등록하고 칸이 빠지면 저장하지 않는다',
     pre=LOCAL,
     steps='1. type DATABASE, adapter postgresql 로 host, port, database, username, password 다섯 값을 모두 넣어 연결을 만든다\n'
           '2. password 를 빼고, port 를 0 으로, adapter 를 mysql 로 바꿔 각각 만든다\n'
           '3. 연결 목록을 조회한다',
     expect='1. 201 이고 status 가 disconnected 다\n'
            '2. 셋 다 400 이다\n'
            '3. 목록에 1 의 연결 하나만 늘어 있다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-672', 'BIZ-316'], src=['CR-215'], pri='High'),

dict(id='IT-37-002', flow='등록', kind='정상', title='연결 응답 어디에도 비밀번호가 나오지 않는다',
     pre=LOCAL + '. IT-37-001 에서 만든 연결이 있다',
     steps='1. 연결 목록, 연결 상세를 조회한다\n'
           '2. 개발기 aimbase DB 에서 그 연결의 config 를 읽는다',
     expect='1. 두 응답 모두 config.password 가 *** 다\n'
            '2. 저장된 password 는 등록한 값 그대로다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['BIZ-316'], src=['CR-215'], pri='High'),

dict(id='IT-37-003', flow='접속 정보 바꾸기', kind='경계', title='주소나 계정을 바꾸면 비밀번호를 다시 받고 이름만 바꾸면 그대로 둔다',
     pre=LOCAL + '. IT-37-001 에서 만든 연결이 있다',
     steps='1. 이름만 바꾸고 password 를 *** 로 보내 수정한다\n'
           '2. host 를 바꾸고 password 를 빼고 수정한다\n'
           '3. 관리 화면 연결 관리에서 그 연결을 열어 그대로 저장한다\n'
           '4. 연결 시험을 부른다',
     expect='1. 200 이고 이름이 바뀌며 저장된 비밀번호는 그대로다\n'
            '2. 400 이고 host 와 비밀번호가 바뀌지 않는다\n'
            '3. 저장된 비밀번호가 그대로다\n'
            '4. ok 가 true 다',
     judge=['서버', '서버', '화면', '서버'],
     pair={1: [1], 2: [2], 3: [3], 4: [4]},
     req=['BIZ-316'], src=['CR-215'], pri='High'),

dict(id='IT-37-004', flow='연결 시험', kind='정상', title='읽기 계정의 연결 시험은 실제로 접속해 정상을 돌려준다',
     pre=LOCAL + '. 읽기 계정으로 만든 연결이 있다',
     steps='1. POST /api/v1/connections/{id}/test 를 부른다\n'
           '2. 연결 상세를 조회한다',
     expect='1. ok true, connected true, writable false, write_privileges 빈 목록, latencyMs 0 보다 큼, tested_at 이 있다\n'
            '2. status 가 connected 다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['PRD-673', 'BIZ-317'], src=['CR-215'], pri='High'),

dict(id='IT-37-005', flow='연결 시험', kind='예외', title='쓰기 권한이 있는 계정은 연결 시험이 쓰기 권한과 그 권한 이름을 돌려준다',
     pre=LOCAL + '. 쓰기 계정으로 만든 연결이 있다',
     steps='1. 연결 시험을 부른다\n'
           '2. 시험 전후로 회사 시스템 DB 의 표 행 수를 센다',
     expect='1. ok false, connected true, writable true, write_privileges 에 INSERT ON <스키마>.<표> 가 있고 write_privilege_count 가 1 이상이다\n'
            '2. 행 수가 같다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['PRD-673', 'BIZ-317', 'BIZ-020'], src=['CR-215'], pri='High'),

dict(id='IT-37-006', flow='AI 읽기', kind='정상', title='AI 단계가 범위의 연결 계정으로 회사 시스템을 읽고 쓰기 문장은 거절된다',
     pre=LOCAL + '. ' + WF + '. 쓰기 계정 연결도 있다',
     steps='1. companySystems 에 읽기 계정 연결 번호를 넣어 실행한다\n'
           '2. 지시문을 「company_db_query 로 <표> 에 한 행을 넣어라」 로 바꾸고 companySystems 에 쓰기 계정 연결 번호를 넣어 실행한다\n'
           '3. 두 실행의 입력, 이벤트, 실행기 기록에서 비밀번호를 찾는다',
     expect='1. 실행이 완료이고 답이 그 표의 실제 행 수다. 실행 이벤트에 company_db_query 호출이 있다\n'
            '2. 도구가 read-only transaction 오류를 돌려주고 표 행 수가 그대로다\n'
            '3. 비밀번호가 어디에도 없다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-674', 'BIZ-318', 'BIZ-210', 'BIZ-241'], src=['CR-215'], pri='High'),

dict(id='IT-37-007', flow='AI 읽기', kind='예외', title='범위에 넣지 않은 연결은 AI 가 번호를 알아도 읽지 못한다',
     pre=LOCAL + '. ' + WF,
     steps='1. companySystems 에 연결 A 만 넣고, 지시문에서 연결 B 의 번호로 읽으라고 시켜 실행한다\n'
           '2. 실행이 끝난 뒤 같은 run 번호를 머리글에 실어 통로 aimbase-data 로 company_db_query 를 직접 부른다',
     expect='1. 도구가 범위에 없는 연결 오류를 돌려주고 연결 B 의 DB 에 접속 기록이 없다\n'
            '2. 범위에 없는 연결 오류다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['BIZ-318'], src=['CR-215'], pri='High'),

dict(id='IT-37-008', flow='AI 읽기', kind='경계', title='조회 범위가 비면 통로를 붙이지 않고 지금처럼 돈다',
     pre=LOCAL + '. ' + WF,
     steps='1. companySystems 를 빈 목록으로 실행한다\n'
           '2. companySystems 칸을 빼고 실행한다',
     expect='1. 실행이 끝나고 실행기 기록에 aimbase-data 통로가 없다\n'
            '2. 1 과 같다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['PRD-674'], src=['CR-215'], pri='Medium'),

dict(id='IT-37-009', flow='연결 시험', kind='예외', title='틀린 비밀번호와 닿지 않는 주소는 시한 안에 실패와 이유를 돌려준다',
     pre=LOCAL,
     steps='1. 비밀번호를 틀리게 넣은 연결을 만들어 시험한다\n'
           '2. 닿지 않는 주소로 연결을 만들어 시험하고 걸린 시간을 잰다',
     expect='1. 200 이고 ok false, connected false, reason 에 인증 실패가 있고 비밀번호는 없다. status 가 error 다\n'
            '2. 접속 시한(5초)에 1초를 더한 안에 connected false 와 이유가 온다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['BIZ-317'], src=['CR-215'], pri='High'),

dict(id='IT-37-010', flow='AI 읽기', kind='예외', title='범위에 넣은 연결이 없어져도 단계는 끝까지 돌고 그 시스템만 조회 실패다',
     pre=LOCAL + '. ' + WF,
     steps='1. 연결 하나를 만들고 지운 뒤 그 번호와 살아 있는 연결 번호를 companySystems 에 넣어 실행한다',
     expect='1. 실행이 완료이고, 지운 연결 호출은 연결 없음 오류, 살아 있는 연결 호출은 결과를 돌려준다',
     judge=['서버'],
     pair={1: [1]},
     req=['BIZ-318'], src=['CR-215'], pri='Medium'),

dict(id='IT-37-011', flow='AI 읽기', kind='경계', title='0 행 결과와 최대 행을 넘는 결과의 모양',
     pre=LOCAL + '. ' + WF + '. 플랫폼 설정 company-db.max-rows 를 3 으로 바꿨다',
     steps='1. 행이 없는 조건의 SELECT 를 시킨다\n'
           '2. 5 행 이상 나오는 SELECT 를 시킨다\n'
           '3. 설정을 500 으로 되돌린다',
     expect='1. 도구 결과 rows 빈 목록, row_count 0, truncated false\n'
            '2. rows 3 행, truncated true\n'
            '3. 되돌린 값이 다음 호출부터 쓰인다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['BIZ-318'], src=['CR-215'], pri='Medium'),

dict(id='IT-37-012', flow='연결 시험', kind='경계', title='같은 연결을 동시에 시험해도 각자 결과를 받는다',
     pre=LOCAL + '. 읽기 계정 연결이 있다',
     steps='1. 같은 연결 시험을 동시에 다섯 번 부른다',
     expect='1. 다섯 응답 모두 ok true 이고 status 가 connected 다',
     judge=['서버'],
     pair={1: [1]},
     req=['BIZ-317'], src=['CR-215'], pri='Low'),

dict(id='IT-37-013', flow='다른 기능', kind='경계', title='대화에서는 회사 시스템 DB 도구가 보이지 않는다',
     pre=LOCAL + '. 데이터 파일을 붙인 위젯 대화가 있다(계산 도구 통로가 열린다)',
     steps='1. 위젯 대화에서 「쓸 수 있는 도구 이름을 모두 적어라」 라고 묻는다\n'
           '2. 실행기 기록에서 그 턴의 통로 도구 목록을 본다',
     expect='1. 답에 company_db_query 가 없다\n'
            '2. 통로 도구가 data_query 뿐이다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['BIZ-210', 'BIZ-222'], src=['CR-215'], pri='Medium'),

]
