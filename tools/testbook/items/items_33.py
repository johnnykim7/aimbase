# 영역 33 응답 캐시 열쇠와 출처 시험항목. 근거는 CR-208 문서 1절과 3절, T1-3 BIZ-307, T1-1 PRD-128 이다.
# 고치기 전에는 세션 없는 비스트림 대화의 캐시 열쇠에 자료가 들어가지 않아, 자료 A 로 받은 답이 자료 B 로 같은 질문을 해도
# 그대로 나갔다. 캐시 답에는 출처와 rag_used 가 빠졌고, 비스트림 응답은 첫 답에도 출처를 싣지 않았다.
# 열쇠 구성과 저장 조건은 단위시험 TC-CACHE-001 ~ 013 이 본다. 서버 판정 방식(probe)은 시험준비 단계에서 채운다.

LOCAL = ('Aimbase api 와 사이드카(rag-pipeline)가 돌고 있다. 시험 테넌트에 지식 자료 두 개가 있다. '
         'tb-cache-office-a 에는 「갑 사무소 상담 시간은 평일 오전 9시부터 오후 6시」, '
         'tb-cache-office-b 에는 「을 사무소 상담 시간은 평일 오전 10시부터 오후 7시」 안내 글 한 건씩이 들어 있다. '
         '대화 연결 하나, 관리자 로그인 토큰 하나. 대화 요청은 POST /api/v1/chat/completions 에 stream false, session_id 없이 보낸다. '
         '질문마다 시험 시각을 붙여 앞 회차 캐시와 겹치지 않게 한다')

ITEMS = [

dict(id='IT-33-001', flow='자료별 캐시', kind='정상', title='같은 질문이라도 자료가 다르면 캐시 답을 쓰지 않고 그 자료의 출처로 새로 답한다',
     pre=LOCAL,
     steps='1. rag_source_id tb-cache-office-a 로 「상담 시간이 어떻게 되나요?」 를 묻는다\n'
           '2. 같은 질문을 rag_source_id tb-cache-office-b 로 묻는다',
     expect='1. 1번 응답 citations 첫 출처의 source_id 가 tb-cache-office-a 이다\n'
            '2. 2번 응답 id 가 cache-hit 이 아니다\n'
            '3. 2번 응답 citations 의 source_id 가 모두 tb-cache-office-b 이고 tb-cache-office-a 가 없다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [2]},
     req=['BIZ-307', 'PRD-128'], src=['CR-208'], pri='High'),

dict(id='IT-33-002', flow='캐시 답의 출처', kind='정상', title='같은 자료로 같은 질문을 다시 하면 캐시 답에도 처음 답의 출처와 자료 사용 표시가 실린다',
     pre=LOCAL,
     steps='1. rag_source_id tb-cache-office-a 로 「상담 예약은 몇 시부터 되나요?」 를 묻는다\n'
           '2. 같은 질문을 같은 자료로 다시 묻는다',
     expect='1. 2번 응답 id 가 cache-hit 이다\n'
            '2. 2번 응답 citations 가 1번 응답 citations 와 같다(source_id, document_id, content_preview 가 같다)\n'
            '3. 2번 응답 rag_used 가 true 이다',
     judge=['서버', '서버', '서버'],
     pair={1: [2], 2: [1, 2], 3: [2]},
     req=['BIZ-307', 'PRD-128'], src=['CR-208'], pri='High'),

dict(id='IT-33-003', flow='비스트림 출처', kind='정상', title='비스트림 대화의 첫 답에도 자료 출처와 자료 사용 표시가 실린다',
     pre=LOCAL,
     steps='1. rag_source_id tb-cache-office-a 로 「갑 사무소는 토요일에도 상담하나요?」 를 묻는다',
     expect='1. 응답 id 가 cache-hit 이 아니다\n'
            '2. 응답 citations 첫 출처의 content_preview 에 「갑 사무소 상담 시간은」 이 있다\n'
            '3. 응답 rag_used 가 true 이다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [1], 3: [1]},
     req=['PRD-053', 'BIZ-307'], src=['CR-208'], pri='High'),

dict(id='IT-33-004', flow='자료별 캐시', kind='예외', title='자료 없이 받은 답은 출처 칸이 없고, 같은 질문을 자료를 붙여 물으면 캐시 답을 쓰지 않는다',
     pre=LOCAL,
     steps='1. rag_source_id 없이 「상담 시간 안내를 부탁드립니다」 를 묻는다\n'
           '2. 같은 질문을 rag_source_id 없이 다시 묻는다\n'
           '3. 같은 질문을 rag_source_id tb-cache-office-a 로 묻는다',
     expect='1. 1번 응답에 citations 와 rag_used 가 없다\n'
            '2. 2번 응답 id 가 cache-hit 이다\n'
            '3. 2번 응답에 citations 와 rag_used 가 없다\n'
            '4. 3번 응답 id 가 cache-hit 이 아니다\n'
            '5. 3번 응답 citations 첫 출처의 source_id 가 tb-cache-office-a 이다',
     judge=['서버', '서버', '서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [2], 4: [3], 5: [3]},
     req=['BIZ-307', 'PRD-128'], src=['CR-208'], pri='Medium'),

dict(id='IT-33-005', flow='캐시 제외', kind='예외', title='응답 형식(response_format)을 정한 요청은 같은 질문을 다시 해도 캐시 답을 쓰지 않는다',
     pre=LOCAL,
     steps='1. response_format {type: json_schema, json_schema: {name: hours, schema: {type: object, properties: {hours: {type: string}}}}} 와 '
           'rag_source_id tb-cache-office-a 로 「상담 시간을 알려 주세요」 를 묻는다\n'
           '2. 같은 요청을 다시 보낸다',
     expect='1. 2번 응답 id 가 cache-hit 이 아니다',
     judge=['서버'],
     pair={1: [2]},
     req=['BIZ-307'], src=['CR-208'], pri='Medium'),

dict(id='IT-33-006', flow='캐시 제외', kind='예외', title='세션을 지정한 대화는 같은 질문을 다른 세션에서 해도 캐시 답을 쓰지 않는다',
     pre=LOCAL,
     steps='1. session_id 를 새로 정해(예: it33-006-a) rag_source_id tb-cache-office-a 로 「상담 시간이 언제인가요?」 를 묻는다\n'
           '2. 다른 새 session_id(예: it33-006-b)로 같은 질문을 같은 자료로 묻는다',
     expect='1. 2번 응답 id 가 cache-hit 이 아니다',
     judge=['서버'],
     pair={1: [2]},
     req=['BIZ-307'], src=['CR-208'], pri='Medium'),

dict(id='IT-33-007', flow='캐시 설정', kind='정상', title='런타임 설정 화면 Chat 묶음에 응답 캐시 유지 시간과 비슷한 질문 문턱이 나온다',
     pre='Aimbase 관리자 화면에 슈퍼관리자로 로그인해 있다. 응답 캐시 설정 두 값을 바꾼 적이 없다',
     steps='1. 런타임 설정 화면(/platform/settings)을 연다\n'
           '2. Chat 묶음을 본다',
     expect='1. Chat 묶음 설명에 「응답 캐시」 가 있다\n'
            '2. response-cache-ttl-minutes 줄의 값이 60 이고 설명에 「응답 캐시 유지 시간(분)」 이 있다\n'
            '3. response-cache-semantic-threshold 줄의 값이 0.95 이고 설명에 「비슷한 질문 문턱」 이 있다',
     judge=['가상', '가상', '가상'],
     pair={1: [2], 2: [2], 3: [2]},
     req=['BIZ-307'], src=['CR-208'], pri='Medium'),

dict(id='IT-33-008', flow='비슷한 질문', kind='정상', title='같은 자료로 말만 조금 다른 질문을 하면 캐시 답을 쓰고, 다른 자료나 다른 질문이면 새로 답한다',
     pre=LOCAL + '. 서버의 질문 임베딩(OpenAI 키)이 켜져 있다',
     steps='1. rag_source_id tb-cache-office-a 로 「갑 사무소 상담 시간이 어떻게 되나요?」 를 묻는다\n'
           '2. 1번 응답을 받고 5초 뒤 1번과 같은 시험 시각을 붙여 「갑 사무소 상담 시간은 어떻게 되나요?」 를 같은 자료로 묻는다\n'
           '3. 2번 질문을 rag_source_id tb-cache-office-b 로 묻는다\n'
           '4. rag_source_id tb-cache-office-a 로 「갑 사무소 휴무일은 언제인가요?」 를 묻는다',
     expect='1. 2번 응답 id 가 cache-hit 이다\n'
            '2. 2번 응답 citations 가 1번 응답 citations 와 같다(source_id, document_id, content_preview 가 같다)\n'
            '3. 3번 응답 id 가 cache-hit 이 아니다\n'
            '4. 3번 응답 citations 의 source_id 가 모두 tb-cache-office-b 이다\n'
            '5. 4번 응답 id 가 cache-hit 이 아니다',
     judge=['서버', '서버', '서버', '서버', '서버'],
     pair={1: [2], 2: [1, 2], 3: [3], 4: [3], 5: [4]},
     req=['BIZ-307', 'PRD-129'], src=['CR-208'], pri='Medium'),

]
