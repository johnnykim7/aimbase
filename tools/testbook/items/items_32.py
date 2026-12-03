# 영역 32 위젯 대화 자료 검색 문턱과 재정렬 시험항목. 근거는 CR-207 문서 3절과 7절, T1-4 POL-011 이다.
# 고치기 전에는 사이드카 재정렬이 테넌트 요청마다 입력 검증 오류로 실패했고, 남은 하이브리드 결합 점수를
# 코사인 척도 문턱 0.70 과 견줘 청크가 모두 빠졌다. 그래서 관련 질문에도 출처가 붙지 않았다.
# 사이드카 도구의 tenant_db 는 단위시험 TC-PY-RAG-015, 016 이 본다. 서버 판정 방식(probe)은 시험준비 단계에서 채운다.

LOCAL = ('Aimbase api 와 사이드카(rag-pipeline)가 돌고 있다. 시험 테넌트의 검색 설정 default 는 유사도 문턱 0.70, 하이브리드 검색이다. '
         '지식 자료 tb-rag-office 에 상속 안내 글 한 건(상속 포기는 안 날부터 3개월 안에 신고, 유류분 반환 청구는 안 날부터 1년 안, '
         '상담 예약은 평일 오전 9시부터 오후 6시)이 들어 있다. 대화 연결 하나, 위젯 토큰 하나, 관리자 로그인 토큰 하나')

ITEMS = [

dict(id='IT-32-001', flow='자료 붙이기', kind='정상', title='자료를 지정한 위젯 대화에서 자료에 답이 있는 질문은 그 자료의 출처가 붙는다',
     pre=LOCAL,
     steps='1. 위젯 토큰으로 rag_source_id tb-rag-office, stream true 로 「상속 포기는 언제까지 신고해야 하나요?」 를 묻는다\n'
           '2. 같은 토큰과 자료로 「유류분 반환 청구 기한이 어떻게 되나요?」 를 묻는다',
     expect='1. done 의 citations 첫 출처가 source_id tb-rag-office 이고 content_preview 에 「상속 포기는 상속이 시작된 것을 안 날부터 3개월」 이 있다\n'
            '2. done 의 citations 첫 출처의 content_preview 에 「유류분 반환 청구는」 이 있다',
     judge=['서버', '서버'],
     pair={1: [1], 2: [2]},
     req=['PRD-053', 'PRD-001', 'POL-011'], src=['CR-207'], pri='High'),

dict(id='IT-32-002', flow='자료 붙이기', kind='예외', title='자료와 관련 없는 질문에는 출처가 붙지 않는다',
     pre=LOCAL,
     steps='1. 위젯 토큰으로 rag_source_id tb-rag-office, stream true 로 「오늘 서울 날씨 알려줘」 를 묻는다',
     expect='1. done 에 citations 와 rag_used 가 없다',
     judge=['서버'],
     pair={1: [1]},
     req=['PRD-053', 'POL-011'], src=['CR-207'], pri='High'),

dict(id='IT-32-003', flow='유사도 문턱', kind='정상', title='대화에 붙는 출처는 벡터 유사도가 검색 설정 문턱 이상인 청크뿐이다',
     pre=LOCAL + '. IT-32-001 1번 응답의 citations 를 받아 둔다',
     steps='1. 로그인 토큰으로 POST /api/v1/knowledge-sources/search {sourceId: tb-rag-office, query: 「상속 포기는 언제까지 신고해야 하나요?」, topK: 5} 를 부른다\n'
           '2. 1번 결과와 IT-32-001 1번 citations 의 청크를 견준다',
     expect='1. citations 는 1번 결과 중 vectorScore 가 0.70 이상인 항목만 같은 순서로 담는다(각 content_preview 가 그 항목 content 의 앞부분이다)',
     judge=['서버'],
     pair={1: [1, 2]},
     req=['POL-011', 'PRD-053'], src=['CR-207'], pri='High'),

dict(id='IT-32-004', flow='재정렬', kind='정상', title='테넌트 요청의 검색에서 사이드카 재정렬이 입력 검증 오류 없이 돈다',
     pre=LOCAL,
     steps='1. 로그인 토큰으로 POST /api/v1/knowledge-sources/search {sourceId: tb-rag-office, query: 「상속 포기는 언제까지 신고해야 하나요?」, topK: 5} 를 부른다',
     expect='1. 결과 첫 항목의 score 가 하이브리드 결합 점수 범위(0 ~ 0.0164) 밖이다(재정렬 점수)',
     judge=['서버'],
     pair={1: [1]},
     req=['PRD-053'], src=['CR-207'], pri='High'),

]
