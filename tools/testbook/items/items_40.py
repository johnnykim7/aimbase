# 영역 40 공용 워크플로우 실행 기록 시험항목. 근거는 CR-218 문서 6절과 예외·경계 상황 표, T1-3 BIZ-325, BIZ-116, T1-1 PRD-043, T3-2 SUB_WORKFLOW 스텝(CR-016) 이다.
# 고치기 전에는 실행 기록 표의 워크플로우 번호 외래키가 공용 실행 번호(platform:<공용 번호>)를 거절해 하위 실행 기록이 저장되지 않았고 단계가 세 번 실패했다.
# 번호 상수와 platform: 번호 거절은 단위시험 TC-WFRUNID-001, 002 가 본다. 서버 판정 방식(probe)은 시험준비 단계에서 채운다.

LOCAL = ('로컬 Aimbase api(bootRun)와 로컬 CLI 실행기(실제 Claude CLI)가 돌고 있고 테넌트 마이그레이션 V99 가 적용돼 있다. '
         '시험 테넌트에 이 실행기를 쓰는 Claude CLI 연결(NATIVE) 하나와 관리자 로그인 토큰 하나, 플랫폼 관리자 로그인 토큰 하나가 있다. '
         '워크플로우 실행은 POST /api/v1/workflows/{id}/run, 실행 조회는 GET /api/v1/workflows/runs/{id}, 자식 실행은 GET /api/v1/workflows/runs/{id}/children, '
         '워크플로우별 실행 목록은 GET /api/v1/workflows/{id}/runs 로 본다')

ITEMS = [

dict(id='IT-40-001', flow='하위 실행 저장', kind='정상', title='같은 번호의 테넌트 워크플로우 없이 공용 워크플로우를 하위로 불러도 자식 실행이 저장되고 부모가 완료된다',
     pre=LOCAL + '. 공용 워크플로우 하나는 LLM_CALL 한 단계(짧은 답)이고, 시험 워크플로우는 그 공용 워크플로우를 부르는 SUB_WORKFLOW 다음에 자식 출력을 받는 LLM_CALL 이다. '
                 '테넌트에 platform:<공용 번호> 번호의 워크플로우는 없다',
     steps='1. 테넌트 워크플로우 목록에 platform:<공용 번호> 가 없는지 본다\n'
           '2. 시험 워크플로우를 실행하고 끝날 때까지 실행 조회를 한다\n'
           '3. 부모 실행의 자식 실행 목록을 본다\n'
           '4. 부모 실행의 단계 결과와 실행 단계 기록을 본다',
     expect='1. platform:<공용 번호> 번호의 테넌트 워크플로우가 없다\n'
            '2. 부모 실행이 완료(completed)로 끝난다\n'
            '3. 자식 실행이 하나이고 workflow_id 가 platform:<공용 번호>, parent_run_id 가 부모 실행 번호, 상태가 완료다\n'
            '4. SUB_WORKFLOW 단계 결과에 sub_workflow_run_id 가 자식 실행 번호로 있고 다음 LLM_CALL 단계가 완료다. SUB_WORKFLOW 단계의 재시도와 실패 기록이 없다',
     judge=['서버', '서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3], 4: [4]},
     req=['BIZ-325', 'PRD-043'], src=['CR-218', 'CR-065'], pri='High'),

dict(id='IT-40-002', flow='테넌트 워크플로우 실행 기록', kind='예외', title='테넌트 워크플로우 실행 기록은 전처럼 저장되고 없는 테넌트 번호는 DB 가 거절한다',
     pre=LOCAL + '. LLM_CALL 한 단계의 테넌트 워크플로우가 하나 있다. 시험 테넌트 DB 에 psql 로 접속할 수 있다',
     steps='1. 테넌트 워크플로우를 실행하고 끝날 때까지 실행 조회를 한다\n'
           '2. 그 워크플로우의 실행 목록을 본다\n'
           '3. 실행 기록 표의 외래키를 조회한다\n'
           '4. 되돌리는 트랜잭션 안에서 실행 기록 표에 없는 테넌트 번호, platform:<아무 번호>, 비운 번호의 행을 하나씩 넣어 보고 되돌린다',
     expect='1. 실행이 완료로 끝나고 workflow_id 가 그 테넌트 워크플로우 번호다\n'
            '2. 목록 첫 줄이 이 실행이다\n'
            '3. 외래키가 tenant_workflow_id 칸에서 workflows(id) 로 걸려 있고 workflow_id 칸에는 외래키가 없다\n'
            '4. 없는 테넌트 번호는 외래키 위반으로 거절되고, platform: 번호와 비운 번호는 들어간다. 되돌린 뒤 남은 행이 없다',
     judge=['서버', '서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3], 4: [4]},
     req=['BIZ-325', 'BIZ-116'], src=['CR-218'], pri='Medium'),

dict(id='IT-40-003', flow='테넌트 워크플로우 번호', kind='예외', title='platform: 으로 시작하는 번호로 테넌트 워크플로우를 만들 수 없다',
     pre=LOCAL,
     steps='1. POST /api/v1/workflows 에 번호 platform:it40-003 으로 워크플로우를 만든다\n'
           '2. 테넌트 워크플로우 목록과 GET /api/v1/workflows/platform:it40-003 을 본다\n'
           '3. 같은 본문에서 번호만 it40-003 으로 바꿔 만든다',
     expect='1. 400 이다. 응답 본문은 이 API 의 다른 400 과 같은 모양이다(사유 문장은 본문에 없다, CR-218 문서 9절 2)\n'
            '2. 목록에 없고 상세는 404 다\n'
            '3. 지금처럼 만들어진다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['BIZ-325'], src=['CR-218'], pri='Medium'),

]
