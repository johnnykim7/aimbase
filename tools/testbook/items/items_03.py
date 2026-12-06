# 영역 03 워크플로우 첨부 읽기 시험항목. 근거는 CR-159(API 가이드 § 4-4 실행 API session_id, 운용 가이드 LLM_CALL attachments)와
# CR-226(T1-3 BIZ-328 단계 첨부 PDF 문서 전체 싣기와 상한, API 가이드 § 4-4 실패 머리 attachment_too_large:)다.
# T1-1 에 행이 없어 req·fc 를 비워 두고 src 에 CR 번호를 적는다.

ITEMS = [

dict(id='IT-03-001', flow='첨부 그림 읽기', kind='정상', title='워크플로우 LLM 단계가 첨부로 받은 휴대폰 사진과 그림만 있는 스캔 PDF 의 글을 읽는다',
     pre='개발기(옛 서버) bp_office 테넌트의 API 키, LLM_CALL 단계 config 에 attachments "{{input.files}}" 를 둔 추출 워크플로우(CLI 연결 cli-runner-bp-office-001), '
         '적힌 글을 아는 휴대폰 사진 1장(긴 변 1568px 초과, 세로로 찍어 EXIF 방향 값이 있는 것)과 그림만 있는 3MB 이하 스캔 PDF 1개',
     steps='1. 세션 번호 하나를 정해 두 파일을 첨부로 올린다(POST /api/v1/chat/attachments, multipart session_id, file)\n'
           '2. 같은 세션 번호로 워크플로우를 실행(POST /api/v1/workflows/{id}/run?session_id=..., 입력 files 에 받은 첨부 번호 목록)하고 끝날 때까지 실행을 조회(GET /api/v1/workflows/runs/{runId})한다\n'
           '3. 그 실행의 LLM 단계 요청 기록을 조회(GET /api/v1/workflows/runs/{runId}/events)한다',
     expect='1. 두 올리기가 첨부 번호를 돌려준다\n'
            '2. 실행이 COMPLETED 로 끝나고 결과에 두 파일에 적힌 글이 담긴다\n'
            '3. 요청 기록 프롬프트 끝에 "[첨부] <사진 파일명> image/jpeg <크기>B, 그림(줄임 image/jpeg)" 줄과 "[첨부] <PDF 파일명> application/pdf <크기>B, PDF 통째 <PDF 쪽 수>쪽" 줄이 있다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     src=['CR-159', 'CR-226'], pri='High'),

dict(id='IT-03-002', flow='첨부 그림 읽기', kind='정상', title='3MB 를 초과하는 스캔 PDF 도 PDF 를 받는 연결에는 문서 통째로 보내 글을 읽는다',
     pre='IT-03-001 과 같은 테넌트와 워크플로우(PDF 를 받는 Claude CLI 연결), 적힌 글을 아는 그림만 있는 스캔 PDF 1개(3MB 초과 20MB 이하, 21쪽 이상 100쪽 이하)',
     steps='1. 세션 번호 하나로 PDF 를 첨부로 올리고 같은 세션 번호로 워크플로우를 실행해 끝날 때까지 조회한다(API 는 IT-03-001 과 같다)\n'
           '2. 그 실행의 LLM 단계 요청 기록을 조회(GET /api/v1/workflows/runs/{runId}/events)한다',
     expect='1. 실행이 COMPLETED 로 끝나고 결과에 PDF 마지막 쪽에 적힌 글이 담긴다\n'
            '2. 요청 기록 프롬프트 끝에 "[첨부] <PDF 파일명> application/pdf <크기>B, PDF 통째 N쪽" 줄이 있고 N 이 PDF 쪽 수와 같다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     src=['CR-159', 'CR-226'], pri='High'),

dict(id='IT-03-003', flow='긴 PDF 끝까지 읽기', kind='정상', title='30쪽이 넘는 계약서 PDF 의 마지막 쪽 조항을 Claude CLI 연결이 인용한다',
     pre='개발기 bp_office 테넌트의 API 키, LLM_CALL 단계 config 에 attachments "{{input.files}}" 와 마지막 조항의 조 번호, 본문, 확인 표지, 읽은 마지막 쪽을 답하라는 프롬프트를 둔 워크플로우(PDF 를 받는 Claude CLI 연결 묶음), '
         '글자 PDF 1개(31쪽 이상 100쪽 이하, 글 40,000자 초과, 20MB 이하). 마지막 쪽 마지막 조항에만 다른 곳에 없는 확인 표지(예: 은하수-7319)를 적어 둔다',
     steps='1. 세션 번호 하나로 PDF 를 첨부로 올리고 같은 세션 번호로 워크플로우를 실행해 끝날 때까지 조회한다(API 는 IT-03-001 과 같다)\n'
           '2. 그 실행의 LLM 단계 요청 기록을 조회(GET /api/v1/workflows/runs/{runId}/events)한다',
     expect='1. 실행이 COMPLETED 로 끝나고 결과의 조 번호가 PDF 마지막 조항의 조 번호와 같다\n'
            '2. 결과의 확인 표지가 마지막 쪽에 적어 둔 확인 표지와 같다\n'
            '3. 요청 기록 프롬프트 끝에 "[첨부] <PDF 파일명> application/pdf <크기>B, PDF 통째 N쪽" 줄이 있고 N 이 PDF 쪽 수와 같다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [1], 3: [2]},
     src=['CR-226'], pri='High'),

dict(id='IT-03-004', flow='긴 PDF 끝까지 읽기', kind='정상', title='30쪽이 넘는 계약서 PDF 의 마지막 쪽 조항을 Codex CLI 연결이 모든 쪽 그림과 자르지 않은 글로 인용한다',
     pre='IT-03-003 과 같은 테넌트, 프롬프트와 PDF. 단계의 연결만 Codex CLI 연결 묶음으로 둔 워크플로우, rag 사이드카가 떠 있는 개발기. PDF 의 글은 150,000자 이하',
     steps='1. 세션 번호 하나로 PDF 를 첨부로 올리고 같은 세션 번호로 워크플로우를 실행해 끝날 때까지 조회한다(API 는 IT-03-001 과 같다)\n'
           '2. 그 실행의 LLM 단계 요청 기록을 조회(GET /api/v1/workflows/runs/{runId}/events)한다',
     expect='1. 실행이 COMPLETED 로 끝나고 결과의 조 번호가 PDF 마지막 조항의 조 번호와 같다\n'
            '2. 결과의 확인 표지가 마지막 쪽에 적어 둔 확인 표지와 같다\n'
            '3. 요청 기록 프롬프트 끝에 "[첨부] <PDF 파일명> application/pdf <크기>B, 쪽 그림 N장과 추출한 글 M자" 줄이 있고 N 이 PDF 쪽 수와 같다\n'
            '4. 같은 줄의 M 이 40,000 을 넘는다(앞 32,000자로 자르지 않는다)',
     judge=['서버', '서버', '서버', '서버'],
     pair={1: [1], 2: [1], 3: [2], 4: [2]},
     src=['CR-226'], pri='High'),

dict(id='IT-03-005', flow='PDF 상한', kind='예외', title='100쪽을 넘는 PDF 는 모델을 부르지 않고 쪽 수 상한 초과로 단계가 실패한다',
     pre='IT-03-003 과 같은 테넌트와 워크플로우(Claude CLI 연결 묶음), 101쪽 PDF 1개(20MB 이하)',
     steps='1. 세션 번호 하나로 PDF 를 첨부로 올리고 같은 세션 번호로 워크플로우를 실행해 끝날 때까지 조회한다(API 는 IT-03-001 과 같다)\n'
           '2. 그 실행의 요청 기록을 조회(GET /api/v1/workflows/runs/{runId}/events)한다',
     expect='1. 실행이 FAILED 로 끝난다\n'
            '2. 실행 오류 문자열에 "attachment_too_large:measure=pages:value=101:limit=100:file=<PDF 파일명>" 이 들어 있다\n'
            '3. 요청 기록에 STEP_START 와 STEP_FAILED 만 있고 LLM_REQUEST 가 없다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [1], 3: [2]},
     src=['CR-226'], pri='High'),

dict(id='IT-03-006', flow='PDF 상한', kind='예외', title='글이 150,000자를 넘는 PDF 는 Codex CLI 연결에서 모델을 부르지 않고 글자 수 상한 초과로 단계가 실패한다',
     pre='IT-03-004 와 같은 테넌트와 워크플로우(Codex CLI 연결 묶음), 100쪽 이하 20MB 이하이고 글이 150,000자를 넘는 글자 PDF 1개',
     steps='1. 세션 번호 하나로 PDF 를 첨부로 올리고 같은 세션 번호로 워크플로우를 실행해 끝날 때까지 조회한다(API 는 IT-03-001 과 같다)\n'
           '2. 그 실행의 요청 기록을 조회(GET /api/v1/workflows/runs/{runId}/events)한다',
     expect='1. 실행이 FAILED 로 끝난다\n'
            '2. 실행 오류 문자열에 "attachment_too_large:measure=chars:value=<뽑은 글 글자 수>:limit=150000:file=<PDF 파일명>" 이 들어 있다\n'
            '3. 요청 기록에 STEP_START 와 STEP_FAILED 만 있고 LLM_REQUEST 가 없다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [1], 3: [2]},
     src=['CR-226'], pri='Medium'),

dict(id='IT-03-007', flow='PDF 상한', kind='예외', title='20MB 를 넘는 PDF 는 모델을 부르지 않고 크기 상한 초과로 단계가 실패한다',
     pre='IT-03-003 과 같은 테넌트와 워크플로우(Claude CLI 연결 묶음), 100쪽 이하이고 크기가 20,971,520B 를 넘고 첨부 올리기 상한(기본 32MB) 이하인 PDF 1개',
     steps='1. 세션 번호 하나로 PDF 를 첨부로 올리고 같은 세션 번호로 워크플로우를 실행해 끝날 때까지 조회한다(API 는 IT-03-001 과 같다)\n'
           '2. 그 실행의 요청 기록을 조회(GET /api/v1/workflows/runs/{runId}/events)한다',
     expect='1. 실행이 FAILED 로 끝난다\n'
            '2. 실행 오류 문자열에 "attachment_too_large:measure=bytes:value=<PDF 바이트 수>:limit=20971520:file=<PDF 파일명>" 이 들어 있다\n'
            '3. 요청 기록에 STEP_START 와 STEP_FAILED 만 있고 LLM_REQUEST 가 없다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [1], 3: [2]},
     src=['CR-226'], pri='Medium'),

]
