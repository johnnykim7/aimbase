# 영역 30 위젯 iframe 방식 시험항목. 근거는 CR-203 문서 4절(전용 페이지, 연결 스크립트, 상자, 메시지)과 5절 서버다.
# 대상 기능은 T1-1 PRD-660 ~ 663 이라 req 에 그 번호를 적고 src 에 CR 번호를 적는다.
# 화면 판정은 헤드리스 브라우저로 붙이는 앱 화면 안 iframe 상자의 자리와 크기, 요청 머리글을 잰다.
# 서버 판정은 로컬 api 응답 머리글과 인증 결과를 본다.

LOCAL = ('로컬 api, widget.allowed-origins 에 붙이는 앱 흉내 화면 A 출처를 넣은 상태, '
         '붙이는 앱 BFF 가 토큰 origin 을 화면 A 출처로 받는 상태')
HOST_A = '붙이는 앱 흉내 화면 A(허용 출처)에 <aimbase-chat-frame> 을 넣은 화면, 브라우저 창 1280x800'
HOST_B = '붙이는 앱 흉내 화면 B(허용 목록에 없는 출처)'
HOST_C = '붙이는 앱 흉내 화면 C(허용 출처지만 BFF 가 토큰 origin 을 화면 A 출처로 받는 화면)'
FRESH = '화면 A 출처 브라우저 저장소에 aimbase-chat:floating-rect, aimbase-chat:side-width 가 없는 상태'
BUBBLE = HOST_A + ', display bubble'

ITEMS = [

dict(id='IT-30-001', flow='끼우기 허용', kind='정상', title='전용 페이지에만 끼우기 허용 머리글이 붙고 다른 응답은 그대로 막힌다',
     pre=LOCAL,
     steps='1. GET /widget/v1/frame.html 의 응답 머리글을 본다\n'
           '2. GET /widget/v1/aimbase-chat-frame.js 의 응답 머리글을 본다\n'
           '3. GET /widget/v1/index.html 과 GET /api/v1/sessions/me 의 응답 머리글을 본다',
     expect='1. 200, Content-Security-Policy: frame-ancestors 에 widget.allowed-origins 목록이 그대로 있고 X-Frame-Options 가 없다\n'
            '2. 200, Cache-Control no-cache\n'
            '3. 둘 다 X-Frame-Options: DENY',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-662', 'BIZ-300'], src=['CR-203'], pri='High'),

dict(id='IT-30-002', flow='끼우기 허용', kind='예외', title='허용 목록에 없는 화면은 전용 페이지를 끼우지 못한다',
     pre=LOCAL + '. ' + HOST_B,
     steps='1. 화면 B 를 연다',
     expect='1. iframe 안이 브라우저 오류 화면이고 콘솔에 frame-ancestors 위반 오류가 나온다',
     judge=['화면'],
     pair={1: [1]},
     req=['PRD-662', 'BIZ-300'], src=['CR-203'], pri='High'),

dict(id='IT-30-003', flow='토큰 검사', kind='정상', title='전용 페이지 안 요청은 토큰 origin 과 Origin 이 달라도 인증된다',
     pre=LOCAL + '. 토큰 origin 이 화면 A 출처인 위젯 토큰 하나',
     steps='1. Origin 을 Aimbase 주소로, Sec-Fetch-Site same-origin 을 붙여 GET /api/v1/chat/sessions 를 부른다\n'
           '2. Origin 을 Aimbase 주소로, Sec-Fetch-Site cross-site 를 붙여 같은 API 를 부른다\n'
           '3. Origin 없이 같은 API 를 부른다',
     expect='1. 200\n'
            '2. 403 이고 api 기록에 Widget token origin mismatch 경고가 남는다\n'
            '3. 200',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-663', 'BIZ-302'], src=['CR-203'], pri='High'),

dict(id='IT-30-004', flow='질문과 답', kind='정상', title='버블로 연 iframe 채팅창에서 질문하면 답이 오고 화면 자료와 화면 키가 실린다',
     pre=LOCAL + '. ' + BUBBLE + ', screen-key case-12, contextProvider 가 화면 자료를 돌려주는 상태. ' + FRESH,
     steps='1. 화면 A 를 연다\n'
           '2. 버블 단추로 창을 연다\n'
           '3. 질문을 하나 보낸다',
     expect='1. 오른쪽 아래에 56x56 버블 단추만 보인다\n'
            '2. 창이 오른쪽 20px, 아래 90px 자리에 높이 600px 로 열리고(대화 목록을 붙이면 왼쪽으로 240px 넓어진다) isOpen() 이 true 다\n'
            '3. 답이 온다. 질문 요청에 화면 자료가 실리고 Sec-Fetch-Site same-origin 이며, 대화 목록 요청에 screen_key=case-12 가 붙는다',
     judge=['화면', '화면', '화면'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-660', 'PRD-661'], src=['CR-203'], pri='High'),

dict(id='IT-30-005', flow='옮기기와 크기 바꾸기', kind='정상', title='머리줄 끌기와 변 끌기로 iframe 상자가 옮겨지고 커지며 다시 열어도 기억한다',
     pre=LOCAL + '. ' + BUBBLE + '. ' + FRESH + '. 창을 열어 둔 상태',
     steps='1. 머리줄 제목을 잡아 왼쪽으로 300px, 위로 80px 끌고 놓는다\n'
           '2. 왼쪽 변을 잡아 왼쪽으로 100px 끈다\n'
           '3. 화면 A 를 새로 고쳐 다시 창을 연다',
     expect='1. 상자가 같은 크기로 왼쪽 300px, 위 80px 옮겨진다\n'
            '2. 폭이 100px 늘고 오른쪽 변은 그대로다. 화면 A 출처 저장소 aimbase-chat:floating-rect 에 자리가 남는다\n'
            '3. 2번의 자리와 크기로 열린다',
     judge=['화면', '화면', '화면'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-661', 'BIZ-286', 'BIZ-288'], src=['CR-203'], pri='High'),

dict(id='IT-30-006', flow='크게 보기', kind='정상', title='크게 보기는 화면 가장자리 28px 안쪽을 채우고 뒷막을 누르면 끝난다',
     pre=LOCAL + '. ' + BUBBLE + '. 창을 열어 둔 상태',
     steps='1. 머리줄의 크게 보기 단추를 누른다\n'
           '2. 뒷막을 누른다',
     expect='1. 상자가 1224x744 로 가장자리 28px 안쪽을 채우고 뒤에 어두운 막이 깔린다\n'
            '2. 크게 보기 전 자리와 크기로 돌아간다',
     judge=['화면', '화면'],
     pair={1: [1], 2: [2]},
     req=['PRD-660', 'PRD-661'], src=['CR-203'], pri='Medium'),

dict(id='IT-30-007', flow='붙이는 앱 연동', kind='정상', title='화면 키 바꾸기, 새 대화 알림, open 과 close 가 붙이는 앱에서 된다',
     pre=LOCAL + '. ' + BUBBLE + '. 창을 열어 둔 상태',
     steps='1. 요소의 screen-key 속성을 case-13 으로 바꾼다\n'
           '2. 채팅창에서 새 대화를 시작한다\n'
           '3. 요소의 close() 를 부른다\n'
           '4. 요소의 open() 을 부른다',
     expect='1. 전용 페이지 채팅창의 화면 키가 case-13 으로 바뀐다\n'
            '2. 화면 A 의 요소에서 new-conversation 이벤트가 previousSessionId, sessionId 와 함께 온다\n'
            '3. 버블 단추만 남고 isOpen() 이 false 다\n'
            '4. 닫기 전 자리와 크기로 열린다',
     judge=['화면', '화면', '화면', '화면'],
     pair={1: [1], 2: [2], 3: [3], 4: [4]},
     req=['PRD-661'], src=['CR-203'], pri='High'),

dict(id='IT-30-008', flow='옆 칸', kind='정상', title='panel 은 오른쪽 세로 전체로 열리고 왼쪽 변으로 폭을 바꾼다',
     pre=LOCAL + '. ' + HOST_A + ', display panel. ' + FRESH,
     steps='1. 화면 A 를 연다\n'
           '2. 왼쪽 변을 잡아 왼쪽으로 100px 끈다\n'
           '3. 요소의 close() 를 부른다',
     expect='1. 상자가 오른쪽에 폭 420px, 높이 800px 로 열려 있다\n'
            '2. 폭이 520px 이 된다\n'
            '3. 상자가 숨는다',
     judge=['화면', '화면', '화면'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-661', 'BIZ-287'], src=['CR-203'], pri='Medium'),

dict(id='IT-30-009', flow='칸 안', kind='정상', title='display 를 적지 않으면 요소 칸을 채우는 inline 으로 뜨고 질문과 답이 된다',
     pre=LOCAL + '. ' + HOST_A + ', display 속성 없음, 요소 칸 520x560',
     steps='1. 화면 A 를 연다\n'
           '2. 질문을 하나 보낸다',
     expect='1. 상자가 요소 칸 520x560 을 채운다\n'
            '2. 답이 온다',
     judge=['화면', '화면'],
     pair={1: [1], 2: [2]},
     req=['PRD-661'], src=['CR-203'], pri='Medium'),

dict(id='IT-30-010', flow='토큰 검사', kind='예외', title='토큰 origin 과 부모 화면 출처가 다르면 채팅창 대신 안내만 보인다',
     pre=LOCAL + '. ' + HOST_C + ', display bubble',
     steps='1. 화면 C 를 열고 버블 단추로 창을 연다',
     expect='1. 채팅창 대신 "이 화면에서는 채팅창을 열 수 없습니다" 안내가 보이고 질문 요청이 나가지 않는다',
     judge=['화면'],
     pair={1: [1]},
     req=['PRD-660', 'BIZ-301'], src=['CR-203'], pri='High'),

dict(id='IT-30-011', flow='단독 열기', kind='예외', title='전용 페이지를 바로 열거나 연결 스크립트 없이 끼우면 안내만 보인다',
     pre=LOCAL,
     steps='1. 브라우저 주소창에 /widget/v1/frame.html 을 바로 연다\n'
           '2. 화면 A 출처의 빈 화면에 연결 스크립트 없이 iframe 으로 frame.html 을 끼운다',
     expect='1. "이 화면은 연결된 서비스 화면 안에서만 열 수 있습니다" 안내가 보인다\n'
            '2. 3초 뒤 1번과 같은 안내가 보인다',
     judge=['화면', '화면'],
     pair={1: [1], 2: [2]},
     req=['PRD-660'], src=['CR-203'], pri='Medium'),

dict(id='IT-30-012', flow='기존 방식', kind='정상', title='기존 요소 방식은 그대로이고 두 방식의 창 자리가 같다',
     pre=LOCAL + '. 화면 A 에 기존 <aimbase-chat> 칸과 <aimbase-chat-frame> 칸을 같이 둔 화면. ' + FRESH,
     steps='1. 기존 방식 창에서 질문을 하나 보낸다\n'
           '2. 두 방식의 떠 있는 창을 각각 처음 연다\n'
           '3. 브라우저 창 폭을 680px 보다 좁게 줄이고 iframe 방식 창을 연다',
     expect='1. 답이 온다\n'
            '2. 두 창의 자리와 크기가 같다\n'
            '3. 대화 목록을 붙이지 않은 폭 400px 로 열린다',
     judge=['화면', '화면', '화면'],
     pair={1: [1], 2: [2], 3: [3]},
     req=['PRD-661'], src=['CR-203'], pri='High'),

dict(id='IT-30-013', flow='스크립트 넣는 방법', kind='예외', title='연결 스크립트를 defer 로 넣어도 먼저 넣은 화면 자료 함수가 남는다',
     pre=LOCAL + '. ' + BUBBLE + ', 연결 스크립트를 defer 로 넣고 그 전에 contextProvider 를 넣은 화면',
     steps='1. 창을 열고 질문을 하나 보낸다',
     expect='1. 질문 요청에 화면 자료가 실린다',
     judge=['화면'],
     pair={1: [1]},
     req=['PRD-661'], src=['CR-203'], pri='Medium'),

]
