# 영역 41 위젯 교차 출처 허용 시험항목. 근거는 CR-172(CR 문서 § 4, § 6, 운용 가이드 § 2-5, T3-5 TC-CORS-001 ~ 006)다.
# 허용 주소는 그 서버 widget.allowed-origins 에 든 것으로 쓴다. 59 는 http://59.8.160.12:3201 이다. 허용하지 않은 주소는 http://evil.example.com 이다.

ITEMS = [

dict(id='IT-41-001', flow='위젯 파일 읽기', kind='정상', title='허용 주소가 위젯 파일과 청크를 읽으면 허용 머리글을 받는다',
     pre='Aimbase api, widget.allowed-origins 에 허용 주소가 든 서버',
     steps='1. Origin <허용 주소> 로 GET /widget/v1/aimbase-chat.esm.js 한다\n'
           '2. 같은 Origin, Access-Control-Request-Method GET 으로 같은 파일에 OPTIONS 한다\n'
           '3. 같은 Origin 으로 esm 파일이 부르는 청크(/widget/v1/chunk-*.js) 하나를 GET 한다',
     expect='1. 200, Access-Control-Allow-Origin 이 허용 주소다\n'
            '2. 200, Access-Control-Allow-Origin 이 허용 주소다\n'
            '3. 200, Access-Control-Allow-Origin 이 허용 주소다',
     judge=['서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3]},
     src=['CR-172'], pri='High'),

dict(id='IT-41-002', flow='위젯 파일 읽기', kind='예외', title='허용하지 않은 주소는 머리글을 받지 않고 Origin 없는 script 요청은 그대로 받는다',
     pre='IT-41-001 과 같은 서버',
     steps='1. Origin http://evil.example.com 으로 GET /widget/v1/aimbase-chat.esm.js 한다\n'
           '2. 같은 Origin, Access-Control-Request-Method GET 으로 같은 파일에 OPTIONS 한다\n'
           '3. Origin 없이 GET /widget/v1/aimbase-chat.umd.global.js 한다\n'
           '4. Origin 없이 GET /widget/v1/aimbase-chat.esm.js 한다',
     expect='1. 403, Access-Control-Allow-Origin 이 없다\n'
            '2. 403, Access-Control-Allow-Origin 이 없다\n'
            '3. 200, Access-Control-Allow-Origin 이 없다\n'
            '4. 200, Access-Control-Allow-Origin 이 없다',
     judge=['서버', '서버', '서버', '서버'],
     pair={1: [1], 2: [2], 3: [3], 4: [4]},
     src=['CR-172'], pri='High'),

]
