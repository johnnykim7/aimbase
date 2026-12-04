# 영역 39 회사 준비 창구와 회사별 AI 연결 시험항목. 근거는 CR-217 문서 5절과 예외·경계 상황 표, T1-3 BIZ-321 ~ 324, T1-1 PRD-675 ~ 677 이다.
# 고치기 전에는 회사 테넌트를 SUPER_ADMIN 로그인으로만 만들 수 있었고, 새 회사 테넌트에는 실행기가 없어 Claude CLI, Codex CLI 연결이 돌지 않았다.
# 컨타 승인 문구 「회사 사이 자료가 섞이지 않는지 시험에 넣어 주세요」 는 IT-39-009 ~ 012, 014 가 본다.
# 단위시험은 TC-APPT-001 ~ 005, TC-AUTH-217-001, 002, TC-RUNROUTE-001, 002, TC-RUN-217-001 ~ 003, TC-CODEXLOGIN-001 이다. 서버 판정 방식(probe)은 시험준비 단계에서 채운다.

LOCAL = ('로컬 Aimbase api(bootRun, 개발기 DB)와 로컬 CLI 실행기가 돌고 있다. 플랫폼 관리자 로그인 토큰이 있고, '
         '소비앱 bp-office 회사 준비 키 하나(테넌트 없음, scope.tenant_prepare=true)와 다른 소비앱 lexflow 회사 준비 키 하나가 있다')

SHARED = (LOCAL + '. host 테넌트에 로컬 실행기 cli-runner-bp-office 가 등록돼 있고 공용 실행기 지정(bp-office, cli-runner-bp-office)이 있다. '
          '회사 준비 창구로 만든 회사 테넌트 A(c_test_a), B(c_test_b)와 각 회사 키가 있다. A, B 에 agent_name=cli-runner-bp-office 인 Claude CLI 연결이 있고 '
          '각 회사 계정 폴더에 서로 다른 Claude 계정의 1년 토큰을 넣었다')

ITEMS = [

dict(id='IT-39-001', flow='회사 준비', kind='정상', title='회사 준비 키로 회사 테넌트를 만들고 키를 받아 그 키로 워크플로우를 등록한다',
     pre=LOCAL,
     steps='1. bp-office 회사 준비 키로 POST /api/v1/app-tenants {tenant_id: c_test_a, name: 시험회사A} 를 부른다\n'
           '2. POST /api/v1/app-tenants/c_test_a/api-keys {name: 회사키} 로 키를 받는다\n'
           '3. 받은 키로 POST /api/v1/workflows 에 단계 하나짜리 워크플로우를 등록하고 GET /api/v1/workflows 를 본다\n'
           '4. 플랫폼 테넌트 목록에서 c_test_a 를 본다',
     expect='1. 201, created=true, domain_app=bp-office, status=active\n'
            '2. 201, key 원문이 응답에 있고 tenant_id=c_test_a\n'
            '3. 등록이 되고 목록에 그 워크플로우 하나만 있다\n'
            '4. domain_app=bp-office, admin_email 이 비어 있고 그 테넌트 DB users 가 0행이다',
     judge=['서버', '서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3], 4: [1, 4]},
     req=['PRD-675', 'BIZ-321'], src=['CR-217'], pri='High'),

dict(id='IT-39-002', flow='회사 준비', kind='예외', title='형식 밖 테넌트 ID 는 만들지 않는다',
     pre=LOCAL,
     steps='1. tenant_id 를 C_Test, c-test, ab, 51자, c_test\'x 로 각각 만들기를 부른다\n'
           '2. 개발기 master tenants 와 PostgreSQL DB 목록을 본다',
     expect='1. 다섯 다 400 tenant_id_invalid\n'
            '2. 그 이름의 테넌트 행과 aimbase_ DB 가 없다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['BIZ-322'], src=['CR-217'], pri='High'),

dict(id='IT-39-003', flow='회사 준비', kind='예외', title='같은 회사를 다시 만들면 이미 있음으로 받고 아무것도 바뀌지 않는다',
     pre=LOCAL + '. IT-39-001 로 만든 c_test_a 가 있다',
     steps='1. 같은 키로 POST /api/v1/app-tenants {tenant_id: c_test_a, name: 다른이름} 을 두 번 부른다\n'
           '2. GET /api/v1/app-tenants/c_test_a 를 본다',
     expect='1. 두 번 다 200, created=false\n'
            '2. name 이 처음 이름 그대로이고 created_at 이 바뀌지 않았다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['BIZ-321'], src=['CR-217'], pri='High'),

dict(id='IT-39-004', flow='소비앱 경계', kind='예외', title='bp-office 회사 준비 키로 다른 소비앱 테넌트를 다루지 못한다',
     pre=LOCAL + '. lexflow 회사 준비 키로 만든 테넌트 l_test_x 가 있다',
     steps='1. bp-office 회사 준비 키로 GET /api/v1/app-tenants 목록을 본다\n'
           '2. 같은 키로 l_test_x 조회, 정지, 삭제, 키 발급, 사용량을 부른다\n'
           '3. 같은 키로 POST /api/v1/app-tenants {tenant_id: l_test_x} 를 부른다\n'
           '4. l_test_x 상태를 플랫폼 창구로 본다',
     expect='1. l_test_x 가 목록에 없다\n'
            '2. 다섯 다 404 tenant_not_found\n'
            '3. 409 tenant_id_taken\n'
            '4. active 이고 키 수가 그대로다',
     judge=['서버', '서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3], 4: [4]},
     req=['BIZ-321', 'BIZ-024'], src=['CR-217'], pri='High'),

dict(id='IT-39-005', flow='정지와 다시 사용', kind='정상', title='정지한 회사의 키는 403 tenant_suspended 이고 다시 사용하면 된다',
     pre=LOCAL + '. c_test_a 와 그 회사 키가 있다',
     steps='1. 회사 준비 키로 POST /api/v1/app-tenants/c_test_a/suspend 를 부른다\n'
           '2. 회사 키로 GET /api/v1/workflows, POST /api/v1/chat/completions, POST /api/v1/connections 를 부른다\n'
           '3. 같은 suspend 를 한 번 더 부른다\n'
           '4. activate 를 부르고 2 를 다시 한다',
     expect='1. 200 status=suspended\n'
            '2. 셋 다 403, 본문 message=tenant_suspended, api 기록에 Unknown tenant 오류가 없다\n'
            '3. 200 status=suspended\n'
            '4. 200 status=active, 2 의 조회가 200',
     judge=['서버', '서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3], 4: [4]},
     req=['BIZ-323', 'PRD-675'], src=['CR-217'], pri='High'),

dict(id='IT-39-006', flow='삭제', kind='정상', title='회사를 지우면 DB 와 키가 없어지고 그 키는 403 이다',
     pre=LOCAL + '. 시험용 회사 c_test_del 과 그 회사 키 하나, 폐기한 키 하나가 있다',
     steps='1. 회사 준비 키로 DELETE /api/v1/app-tenants/c_test_del 을 부른다\n'
           '2. 그 회사 키로 GET /api/v1/workflows 를 부른다\n'
           '3. 같은 DELETE 를 다시 부른다\n'
           '4. master tenants, api_keys, PostgreSQL DB 목록을 본다',
     expect='1. 204\n'
            '2. 403\n'
            '3. 404 tenant_not_found\n'
            '4. 테넌트 행, 그 테넌트 키(폐기한 키 포함), 구독, aimbase_c_test_del DB 가 없다',
     judge=['서버', '서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3], 4: [4]},
     req=['PRD-675', 'BIZ-323'], src=['CR-217'], pri='High'),

dict(id='IT-39-007', flow='회사 키', kind='정상', title='회사 키를 더 발급하고 폐기하면 폐기한 키만 끊긴다',
     pre=LOCAL + '. c_test_a 와 그 회사 키 하나가 있다',
     steps='1. POST /api/v1/app-tenants/c_test_a/api-keys 로 키를 하나 더 받는다\n'
           '2. GET /api/v1/app-tenants/c_test_a/api-keys 를 본다\n'
           '3. 새 키를 DELETE 로 폐기하고 두 키로 GET /api/v1/workflows 를 부른다',
     expect='1. 201, 새 key 원문\n'
            '2. 두 줄, key 원문 칸이 없다\n'
            '3. 폐기한 키 403, 처음 키 200',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-675'], src=['CR-217'], pri='Medium'),

dict(id='IT-39-008', flow='사용량', kind='정상', title='회사 사용량에 그 달 토큰과 실행, 실패 수가 나온다',
     pre=LOCAL + '. c_test_a 에 이번 달 성공 실행 하나와 실패 실행 하나가 있다',
     steps='1. GET /api/v1/app-tenants/c_test_a/usage 를 부른다\n'
           '2. from=2026-01&to=2027-01 로 부른다\n'
           '3. c_test_a 를 정지하고 1 을 다시 부른다',
     expect='1. 이번 달 한 줄, workflow_runs=2, workflow_failed=1, 토큰이 tenant_usage_summary 와 같다\n'
            '2. 400\n'
            '3. 같은 달 한 줄, 토큰 칸은 있고 실행 두 칸이 null',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-675'], src=['CR-217'], pri='Medium'),

dict(id='IT-39-009', flow='회사 AI 연결', kind='정상', title='회사 Claude 연결은 공용 실행기의 그 회사 계정 폴더로 돈다',
     pre=SHARED,
     steps='1. A 키로 A 의 Claude CLI 연결에 대화 하나를 보낸다\n'
           '2. 실행기 기록과 회사 계정 폴더를 본다\n'
           '3. 1년 토큰을 넣기 전의 새 회사 C 연결로 대화를 보낸다',
     expect='1. 답이 온다\n'
            '2. 실행기가 <회사 기준 폴더>/c_test_a 계정으로 CLI 를 띄웠고 그 폴더 projects 아래에 대화 파일이 생겼다\n'
            '3. cli_account_token_missing:<회사 기준 폴더>/c_test_c 로 실패한다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-676', 'BIZ-324', 'BIZ-283'], src=['CR-217'], pri='High'),

dict(id='IT-39-010', flow='회사 사이 경계', kind='예외', title='회사 A 키로 회사 B 의 자료를 볼 수 없다',
     pre=SHARED + '. B 에 워크플로우와 실행 기록이 있다',
     steps='1. A 키로 GET /api/v1/workflows, /api/v1/connections, /api/v1/workflows/runs 를 부른다\n'
           '2. 같은 요청에 X-Tenant-Id: c_test_b 머리글을 붙인다\n'
           '3. A 키로 POST /api/v1/app-tenants 를 부른다',
     expect='1. A 의 것만 나온다\n'
            '2. 1 과 같다(B 것이 나오지 않는다)\n'
            '3. 403',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['BIZ-003', 'BIZ-321'], src=['CR-217'], pri='High'),

dict(id='IT-39-011', flow='회사 사이 경계', kind='예외', title='공용 실행기에서 회사 A 의 CLI 가 부른 Aimbase 도구는 A 의 자료만 본다',
     pre=SHARED + '. A, B, host 테넌트에 이름이 다른 워크플로우가 하나씩 있다. A 의 연결은 워크플로우 목록 도구를 쓸 수 있다',
     steps='1. A 키로 A 연결에 「워크플로우 목록 도구로 목록을 보여 줘」 를 보낸다\n'
           '2. 실행기가 띄운 CLI 의 MCP 설정(실행기 기록의 설정 요약)을 본다\n'
           '3. api 기록에서 그 도구 호출의 테넌트를 본다',
     expect='1. 답에 A 의 워크플로우만 있고 B, host 것이 없다\n'
            '2. Aimbase 서버 항목 인증이 Bearer 도구 토큰이고 실행기 키가 없다\n'
            '3. 도구 호출 테넌트가 c_test_a 다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['BIZ-324'], src=['CR-217'], pri='High'),

dict(id='IT-39-012', flow='회사 사이 경계', kind='예외', title='두 회사가 같은 대화 번호를 써도 일꾼과 계정 폴더가 섞이지 않는다',
     pre=SHARED,
     steps='1. A 키와 B 키로 같은 session_id(같은값-1)를 실어 각자 연결에 대화를 동시에 보낸다\n'
           '2. 실행기 기록의 실행 번호와 계정 폴더를 본다\n'
           '3. A 연결 config 에 config_dir=<회사 기준 폴더>/c_test_b 를 넣고 1년 토큰 넣기와 대화를 부른다',
     expect='1. 둘 다 답이 온다\n'
            '2. 실행 번호가 c_test_a:같은값-1, c_test_b:같은값-1 로 다르고 각자 자기 폴더로 CLI 를 띄웠다\n'
            '3. 토큰은 A 폴더에 들어가고 대화도 A 폴더로 돈다. B 폴더 토큰 파일 시각이 바뀌지 않았다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['BIZ-324'], src=['CR-217'], pri='High'),

dict(id='IT-39-013', flow='회사 AI 연결', kind='정상', title='회사 Codex 연결은 기기 코드 로그인으로 그 회사 계정을 붙인다',
     pre=SHARED + '. A 에 agent_name=cli-runner-bp-office 인 Codex CLI 연결이 있다. 로컬 실행기에 codex 가 깔려 있다',
     steps='1. A 키로 POST /api/v1/connections/{A Codex 연결}/codex-login 을 부른다\n'
           '2. 받은 주소에서 시험 ChatGPT 계정으로 코드를 넣고 GET .../codex-login/{login_id} 를 본다\n'
           '3. A Codex 연결로 대화 하나를 보낸다\n'
           '4. 다시 로그인을 시작하고 곧바로 한 번 더 시작한 뒤, 두 번째는 기한(시험에서는 짧게 둠)까지 두고 두 상태와 ps 를 본다',
     expect='1. 200, verification_url, user_code, expires_at 이 있다\n'
            '2. state=DONE, <회사 Codex 기준 폴더>/c_test_a 에 로그인 파일이 생겼다\n'
            '3. 답이 온다\n'
            '4. 첫 번째 FAILED, 두 번째 EXPIRED 이고 codex login 프로세스(node 와 그 아래 codex 둘 다)가 남지 않는다',
     judge=['사람', '사람', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3], 4: [4]},
     req=['PRD-677', 'BIZ-324'], src=['CR-217'], pri='High'),

dict(id='IT-39-014', flow='기존 동작', kind='회귀', title='host 테넌트 자신의 CLI 연결은 지금처럼 돈다',
     pre=SHARED + '. host 테넌트에 config_dir 가 있는 Claude CLI 연결이 있다',
     steps='1. host 테넌트 키로 그 연결에 대화를 보낸다\n'
           '2. 실행기 기록의 계정 폴더와 MCP 인증을 본다\n'
           '3. 플랫폼 실행기 계정 토큰 목록(CR-196)을 본다',
     expect='1. 답이 온다\n'
            '2. 연결 config 의 config_dir 로 돌고 실행 번호에 테넌트 접두사가 없으며 MCP 인증은 실행기 자기 키다\n'
            '3. host 줄과 회사 폴더 줄이 각각 보인다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-676', 'PRD-640'], src=['CR-217', 'CR-196'], pri='High'),

dict(id='IT-39-015', flow='개발기 반영', kind='정상', title='59 에서 bp-office 회사 준비부터 회사 Claude 대화까지 이어진다',
     pre='59 에 CR-217 api 와 bp-office 실행기가 반영됐고 공용 실행기 지정과 bp-office 회사 준비 키가 있다',
     steps='1. 회사 준비 키로 시험 회사를 만들고 키를 받는다\n'
           '2. 회사 키로 Claude CLI 연결과 연결 묶음을 만들고 1년 토큰을 넣는다\n'
           '3. 회사 키로 LLM_CALL 워크플로우를 등록해 실행한다\n'
           '4. 시험 회사를 지운다',
     expect='1. 201\n'
            '2. 토큰 넣기 200, present=true\n'
            '3. 실행 완료\n'
            '4. 204, 실행기의 그 회사 Claude, Codex 계정 폴더가 없다',
     judge=['서버', '서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3], 4: [4]},
     req=['PRD-675', 'PRD-676'], src=['CR-217'], pri='High'),

]
