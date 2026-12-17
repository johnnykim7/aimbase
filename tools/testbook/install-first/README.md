# 설치 묶음 첫 준비 시험 구성

통합 시험항목 영역 46 「설치 묶음 첫 준비」(IT-46-001 ~ IT-46-007, CR-237, CR-254)를 서버 판정으로 확인할 때 쓴다. 맥에 빈 Aimbase(DB, Redis, api, 문서 검색 서버, bp-office 실행기)를 따로 기동하고, 설치 스크립트 `scripts/chaws-bootstrap.sh` 의 단계를 HTTP 로 부르는 시험 창구를 연다.

## 지키는 것

- 맥에서만 사용한다. 도커 접속이 로컬 소켓이 아니거나 시험 구성의 api 가 `127.0.0.1:18902` 가 아니면 단계를 부르지 않고 멈춘다. 부를 주소는 인자로 받지 않는다
- 설치 스크립트는 사본을 쓰고 api 주소 한 줄만 시험 구성으로 바꾼다. 그 줄을 찾지 못하면 멈춘다
- Claude API 키와 1년 토큰은 창구를 기동할 때마다 새로 만드는 가짜 값이다. 실제 키를 넣지 않는다. 응답에는 값 대신 이름(first, second, oauth)만 나온다
- DB 비밀번호와 서명 키는 시험 구성마다 새로 만들어 작업 폴더(`~/.cache/aimbase-install-first`)에 권한 600 으로 둔다

## 준비

시험할 판의 이미지 세 개를 만든다. 작업 사본 루트에서 부른다.

```bash
(cd backend && ./gradlew :platform-core:bootJar :aimbase-agent:bootJar)
docker build -t aimbase-install-first/api:dev   -f backend/platform-core/Dockerfile backend
docker build -t aimbase-install-first/agent:dev -f backend/aimbase-agent/Dockerfile backend
docker build -t aimbase-install-first/rag:dev   python-sidecar
```

문서 검색 서버는 처음 기동할 때 임베딩 모델을 내려받는다. 시험 구성은 매번 새 컨테이너라 모델이 이미지 안에 있으면 기동이 빠르다. 다른 이름의 이미지를 쓰려면 `--api-image`, `--agent-image`, `--rag-image` 로 준다.

## 실행

```bash
python3 tools/testbook/install-first/bench.py
TESTBOOK_API_WES=http://127.0.0.1:18903 python3 "$JT/run_server.py" --run <회차> --area 46
```

`$JT` 는 합동시험 도구 폴더(ai-sdlc-team 플러그인의 `skills/joint-test/bin`)다. 일곱 항목에 6 ~ 7분 걸린다. 항목마다 첫 기대결과가 빈 구성을 새로 만들므로 항목 하나만 `--id` 로 지정해도 된다. 한 항목의 기대결과는 순서대로 이어지므로 중간부터 확인하지 않는다.

## 정리

새 구성을 만들 때 앞 구성은 정지만 하고 지우지 않는다. 시험이 끝나면 아래로 이 도구가 만든 컨테이너, DB 볼륨, 작업 폴더를 모두 지운다.

```bash
python3 tools/testbook/install-first/bench.py --down
```

## 확인하지 않는 것

- 실제 API 키로 답을 받는 것. 가짜 키라서 Claude 서버가 「Invalid API key」 로 거절하는 데까지 확인한다. 망이 막혀 Claude 에 닿지 못하면 「Connection refused」 로 달라 구분된다
- Codex 로그인이 있는 설치. Codex 연결과 묶음은 만들어지지 않는다
