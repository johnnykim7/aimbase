# CR-225 개발기 대화창 허용 주소 FlowGuard https 추가와 이관 표지 파일

- 발번: 2026-12-05
- 요청: 컨타 flowguard-45674 브리핑. 요청 쪽은 FlowGuard CR-232 의 개발기 https 승인요청과 개발기 이관 결과
- 규모: 소. 소스는 바꾸지 않는다. 개발기 설정값 한 칸, 시험 폴더 표지 파일 2개, 문서만 바꾼다
- 사용자 승인: 착수 2026-12-05 10:22(컨타 전달). 허용 주소 반영은 승인 대기
- 상태: 진행중

## 1. 배경

1. 개발기 FlowGuard 화면 주소가 `https://flowguard-dev.banpoom.co.kr` 로 바뀐다(DNS, 인증서는 사용자가 진행). 그 화면에 붙은 Aimbase 대화창은 개발기 Aimbase 의 대화창 허용 주소 목록에 화면 주소가 있어야 토큰을 받고 교차 출처 요청이 통과한다. 새 주소가 목록에 없어 막힌다. 지금 주소 `http://59.8.160.12:3180` 은 그대로 둔다.
2. aimbase 시험항목이 2026-12-05 개발기 FlowGuard 로 이관되었다. 프로젝트 `226a40cf-b339-4981-b5ef-6730df0cec1f`, 기준 origin/dev `edeb76e2`, 시험항목 428, 판정 기록 73. 이관 표지 파일 2개를 개발 브랜치 `tools/testbook/` 에 넣는다.

## 2. 확인 (2026-12-05)

### 2.1 허용 주소가 정해지는 곳

- 마스터 DB `global_config` 의 `widget.allowed-origins`(쉼표 구분) 한 칸이다. 소스는 이 값을 설정 서비스로만 읽는다. 설정 파일이나 컨테이너 환경변수로 정하는 길은 없다.
- 읽는 곳은 두 군데다. 위젯 경로의 교차 출처 허용(`CorsConfig.java:55`)과 대화창 토큰 발급의 출처 검사(`WidgetTokenController.java:53`).
- 설정 서비스는 값을 5분 동안 캐시한다. 관리 API `PUT /api/v1/platform/settings` 는 값을 저장하고 그 키의 캐시를 비우며 감사 기록을 남긴다(`PlatformSettingsService.java:146`). 재기동과 배포가 필요 없다.
- 개발기 59 현재값(관리 API 조회): 9개, 마지막 수정 CR-209(2026-11-29).
  - `http://localhost:3180`, `http://59.8.160.12:3180`, `http://woojinusbid.com`, `http://59.8.160.12:3094`, `http://localhost:3200`, `http://59.8.160.12:3201`, `https://wes.banpoom.co.kr`, `https://lexflow.site`, `http://localhost:5173`
- 운영(chaws, 우진비드 AWS)은 서버마다 DB 가 따로라 이 건에서 건드리지 않는다.

### 2.2 이관 표지 파일

- `MOVED_TO_FLOWGUARD.md`, `testbook.flowguard.json` 두 파일은 FlowGuard 저장소 사본과 내용이 같다(바이트 비교 일치).
- 연결 파일의 server 는 지금 주소 `http://59.8.160.12:8180` 이다. https 주소로 바꾸는 일은 플러그인 쪽 몫이라 사본 그대로 넣는다.

## 3. 처리안

| 순번 | 할 일 | 방법 | 상태 |
|---|---|---|---|
| 1 | 개발기 허용 주소에 `https://flowguard-dev.banpoom.co.kr` 추가 | 59 서버 안에서 관리 API 로 기존 9개 뒤에 덧붙이고 수정자를 CR-225 로 남긴다 | 승인 대기 |
| 2 | 이관 표지 파일 2개 | origin/dev 에서 만든 작업 사본 `_worktrees/aimbase-cr225` 에 넣어 커밋하고 개발 브랜치로 푸시한다 | 진행 |

## 4. 멈춰 둘 것

- 표지 파일을 넣은 뒤 이 저장소의 합동시험, 자동테스트, 스모크는 플러그인 새 판이 배포될 때까지 멈춘다.

## 5. 한 것

## 6. 완료 조건

1. 59 관리 API 조회에서 `widget.allowed-origins` 에 새 주소가 들어 있고 기존 9개가 그대로다.
2. 새 주소를 Origin 으로 보낸 위젯 경로 사전 확인 요청에 허용 머리글이 돌아온다. 목록에 없는 주소는 돌아오지 않는다.
3. 표지 파일 2개가 origin/dev `tools/testbook/` 에 있다.

## 7. 진행 기록

- 2026-12-05 10:25 착수
- 2026-12-05 10:30 허용 주소 위치 확인, 반영 방법 승인요청
