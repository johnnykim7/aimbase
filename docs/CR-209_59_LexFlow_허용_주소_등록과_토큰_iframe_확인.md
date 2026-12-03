# CR-209 59 LexFlow 허용 주소 등록과 토큰·iframe 확인

> 설계 버전: 1.0 | 최종 수정: 2026-11-29 | 관련 CR: CR-203, CR-202

- 출처: LexFlow 검토 회신 2026-11-25 R2(화면 주소 확정)
- 승인: 사용자 2026-11-29 17:01(현황표 「59 LexFlow 허용 주소 2개 등록」 1번, 컨타 lexflow-7434 전달)
- 규모: 설정 작업 한 건. 소스, 설계서, 마이그레이션 변경이 없다
- 대상: 59 Aimbase(aimbase.banpoom.co.kr). 운영 서버는 대상이 아니다
- 상태: 완료(2026-11-29 22:49 사용자 승인, 컨타 전달)

## 1. 변경 내용

59 master `global_config` 의 `widget.allowed-origins` 끝에 두 주소를 더했다. 기존 7개는 그대로 두었다.

| 순번 | 더한 주소 | 쓰는 곳 |
|---|---|---|
| 1 | `https://lexflow.site` | LexFlow 서비스 화면 |
| 2 | `http://localhost:5173` | LexFlow 개발자 로컬 화면 |

- 변경 경로: 관리자 설정 API `PUT /api/v1/platform/settings`(운용 가이드 2-5 의 런타임 설정). 59 서버 안에서 `secrets/admin-password` 로 `platform-admin@aimbase.local` 로그인 뒤 호출했다. 비밀번호와 토큰은 서버 밖으로 옮기지 않았다.
- 등록 시각: 2026-11-29 17:06:05 KST. 응답 200, `updated: 1`. 다시 조회한 값의 `updatedBy` 는 `CR-209`, `updatedAt` 은 `2026-11-29T08:06:05Z` 다.

| 구분 | 값 |
|---|---|
| 바꾸기 전 | `http://localhost:3180,http://59.8.160.12:3180,http://woojinusbid.com,http://59.8.160.12:3094,http://localhost:3200,http://59.8.160.12:3201,https://wes.banpoom.co.kr` |
| 바꾼 뒤 | 위 7개에 `,https://lexflow.site,http://localhost:5173` 를 더한 9개 |

## 2. 재기동 필요 여부

재기동하지 않았고 필요하지 않다(59 소스 기준 origin/dev e1850316).

- 설정 API 로 바꾸면 그 키의 설정 캐시를 바로 지운다(`PlatformSettingsService.java:175`). DB 를 직접 고치면 캐시 5분(`PlatformSettingsService.java:25`)이 지나야 반영된다.
- 허용 주소를 쓰는 세 곳은 모두 요청마다 설정을 읽는다. 교차 출처 허용(`CorsConfig.java:55`), 위젯 토큰 발급(`WidgetTokenController.java:61`), 채팅창 전용 페이지 응답 머리(`WidgetFrameHeaderWriter.java:32`).
- 59 의 api 는 한 대(`aimbase-api-1`)라 다른 서버의 캐시가 남는 일이 없다.

## 3. 확인 결과(59, 2026-11-29 17:06 ~ 17:10 KST)

### 3.1 (a) 위젯 토큰 발급

lexflow 테넌트 연동키(LexFlow 레포 `.secrets/aimbase_lexflow.env`, 읽기만)로 `POST /api/v1/sessions/issue-widget-token` 을 불렀다. 본문은 `origin` 과 `user_ref: cr209-check` 이고, 붙이는 앱 서버가 부르는 것과 같이 `Origin` 머리 없이 보냈다.

| 순번 | 본문 origin | 결과 |
|---|---|---|
| 1 | `https://lexflow.site` | 200, `token` 있음(450자), scopes 7개 |
| 2 | `http://localhost:5173` | 200, `token` 있음(451자), scopes 7개 |

### 3.2 (b) 등록하지 않은 주소

| 순번 | 요청 | 결과 |
|---|---|---|
| 1 | 본문 origin `https://example.invalid`, `Origin` 머리 없음 | 400, `origin is not allowed for widget embedding` |
| 2 | 같은 요청에 `Origin: https://example.invalid` 머리를 붙임 | 403, `Invalid CORS request`(교차 출처 검사가 토큰 검사보다 먼저 막는다) |

### 3.3 (c) iframe 방식 응답 머리

CR-203 진행 기록의 59 확인(2026-11-28 15:15)과 같은 방법으로 `curl -D -` 로 응답 머리를 보았다.

| 순번 | 요청 | 결과 |
|---|---|---|
| 1 | `GET /widget/v1.0.0/frame.html` | 200, `Content-Security-Policy: frame-ancestors` 에 9개. 끝의 두 주소가 `https://lexflow.site http://localhost:5173` |
| 2 | `GET /widget/v1/frame.html` | 200, 위와 같은 9개 |
| 3 | `GET /widget/v1/index.html` | `X-Frame-Options: DENY` 그대로 |

`/widget/v1.0.0/frame.html` 은 `Cache-Control: max-age=31536000, public, immutable` 이다. 등록 전에 이 페이지를 받아 둔 브라우저는 캐시를 지우기 전까지 등록 전 머리를 쓸 수 있다.

### 3.4 (d) 고정 버전 파일 지문

`GET /widget/v1.0.0/manifest.json`(created_at `2026-11-29T08:14:40+09:00`)의 sha384 가 LexFlow 안내 문서의 값과 같다. 받은 파일을 직접 계산한 값도 같다.

| 순번 | 파일 | manifest | 직접 계산 | LexFlow 안내 문서 |
|---|---|---|---|---|
| 1 | `aimbase-chat.umd.global.js` | `2J3sTwK05XT/FempeTt1FseutKQNrzLFPw5BZK2bV2ysEkmUJiuG9TJs8UQKT+xp` | 같음 | 같음 |
| 2 | `aimbase-chat-frame.js` | `Nb4MNoARmTBR0/CrF3nNPLpO3JcjPvPIR6ThYFJWoWl51KVtjp7GohN0OWrLJukh` | 같음 | 같음 |

## 4. 운영 이전 시 할 일

LexFlow 가 운영 Aimbase 로 옮길 때 운영의 `widget.allowed-origins` 에도 같은 주소(서비스 화면 주소, 필요하면 로컬 주소)를 더해야 한다. 운영에는 화면이 없어 같은 설정 API 로 바꾼다(운용 가이드 2-5).

## 5. 진행 기록

| 일시(KST) | 내용 |
|---|---|
| 2026-11-29 17:05 | 59 현재 값 조회(7개, LexFlow 주소 없음) |
| 2026-11-29 17:06 | 설정 API 로 두 주소 등록, 다시 조회해 9개와 기존 7개 유지 확인 |
| 2026-11-29 17:10 | (a) ~ (d) 확인 통과 |
| 2026-11-29 22:49 | 완료 처리 승인(사용자 22:49, 컨타 전달) |
