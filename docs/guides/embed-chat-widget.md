# Aimbase Chat Widget — 소비앱 통합 가이드

> **대상 독자**: OMS/WMS/OpenMall/Rescue 등 Aimbase 를 사용하는 소비앱의 개발자·운영자.
> **이 문서 하나만 읽으면** 관리자 세팅 → BFF 구현 → 브라우저 삽입 → 트러블슈팅까지 순서대로 완결됩니다.

## 0. 전체 플로우 한눈에 보기

```
┌────────────────┐     ┌──────────────────┐     ┌───────────────────┐
│ 소비앱 브라우저   │     │  소비앱 BFF (BE)  │     │   Aimbase 서버     │
│ (oms.com 등)   │     │  API Key 보관 유일 │     │ (aimbase.com)     │
│                │     │                  │     │                   │
│ <aimbase-chat> │───▶│ /my-bff/aimbase- │───▶│ /api/v1/sessions/ │
│  authResolver()│     │   token          │     │  issue-widget-    │
│                │◀───│  (서버간 호출)     │◀───│   token (단기 JWT) │
│                │     └──────────────────┘     └───────────────────┘
│                │
│ 위젯 토큰으로 직결:                            ┌───────────────────┐
│ /chat/completions (SSE) ──────────────────▶│                   │
│ /workflows/runs/{id}/subscribe (SSE) ─────▶│    Aimbase API     │
│ /knowledge-sources/.../chunks/... ────────▶│                   │
└────────────────┘                          └───────────────────┘
```

붙이는 방법은 두 가지입니다. 위젯 스크립트를 소비앱 화면에 직접 넣는 `<aimbase-chat>`(§ 3-1 ~ 3-3)과, Aimbase 가 띄우는 채팅창 전용 페이지를 iframe 으로 끼우는 `<aimbase-chat-frame>`(§ 3-6)입니다. 토큰을 받는 BFF 는 두 방법이 같습니다.

**핵심 원칙**: 브라우저에 Aimbase API Key 를 절대 내려보내지 마세요. 소비앱 BFF 가 서버간 호출로 **30분 TTL 단기 JWT** 를 대리 발급받아 브라우저에 전달하는 3-Tier 구조가 유일한 안전 경로입니다.

---

## 1. 관리자 세팅 (Aimbase 운영자가 1회 수행)

소비앱을 새로 연결할 때마다 다음 2가지를 한다.

### 1-1. 소비앱 전용 API Key 발급

```bash
curl -X POST "$AIMBASE/api/v1/platform/api-keys" \
  -H "Authorization: Bearer $SUPER_ADMIN_JWT" \
  -H "Content-Type: application/json" \
  -d '{
        "name":"OMS 위젯 BFF 키",
        "domainApp":"oms",
        "tenantId":"rescue_prod"
      }'
# 응답의 apiKey 값은 1회만 조회 가능. BFF 환경변수로 안전하게 전달.
```

### 1-2. 소비앱 Origin 을 화이트리스트에 추가

```sql
-- Aimbase 관리자 UI (Platform > Runtime Settings) 또는 psql 직접
UPDATE global_config
   SET config_value='https://oms.company.com,https://rescue.company.com',
       updated_by='ops', updated_at=NOW()
 WHERE config_key='widget.allowed-origins';
```

> CSV 로 여러 origin 지정 가능. 프로토콜 + 도메인 + 포트가 **정확히** 일치해야 허용. `*` 와일드카드 불가.
>
> iframe 방식(§ 3-6)에서는 이 목록이 채팅창 전용 페이지를 끼울 수 있는 화면도 정합니다. 목록에 없는 화면에 끼우면 브라우저가 막습니다. 바꾼 값은 5분 안에 반영됩니다.

관련 설정 4종(상세 운영 절차는 `docs/guides/aimbase-ops-guide.md` § 2-5 참조):

| 키 | 기본 | 설명 |
|---|---|---|
| `widget.allowed-origins` | (빈 문자열) | 허용 Origin CSV |
| `widget.allowed-scopes` | `chat:stream,workflow:subscribe,rag:read` | 토큰 부여 가능 scope |
| `widget.token-ttl-seconds` | `1800` | 기본 TTL |
| `widget.token-max-ttl-seconds` | `3600` | 최대 TTL 하드캡 |

### 1-3. 사무소(지점)별 지식 자료 [CR-206]

사무소마다 다른 자료를 쓰는 소비앱이면 운영자가 지식 자료를 사무소별로 등록하고(운용 가이드 § 3-6) 자료 ID 를 소비앱에 알린다. 소비앱 BFF 는 토큰을 받을 때 그 사용자 사무소의 ID 를 `rag_source_ids` 로 싣는다(§ 2-1). 그 토큰은 목록 안의 자료만 쓴다. API 가이드 § 39.

### 1-4. 앱 API 조회를 AI 에게 맡길 때 [CR-233]

AI 도우미가 소비앱 API 를 그 사용자 권한으로 읽게 하려면 운영자가 위임 대상 HTTP 연결과 AI 도우미 연결을 둔다(운용 가이드 § 2-26). BFF 는 토큰을 받을 때 `connection_ids` 에 AI 도우미 연결 ID 를, `delegation` 에 대상 연결 ID 와 앱이 만든 위임 값을 싣는다(`user_ref` 필수, `share_key` 는 함께 쓸 수 없다). 앱 여러 곳을 조회하면 `delegations` 배열에 앱마다 하나씩 싣는다(CR-258). 위임 값은 토큰과 브라우저에 실리지 않고 Aimbase 서버에만 있다가 AI 가 그 연결을 부를 때 머리글로 붙는다. 그 토큰의 위젯은 `connection-id`, `connection-group-id` 를 목록 밖으로 바꾸면 403 이다. API 가이드 § 44.

---

## 2. BFF 구현 (소비앱 백엔드 개발자)

### 2-1. 토큰 프록시 엔드포인트 하나만 만들면 됩니다

BFF 의 유일한 역할은 **API Key 를 env 에 보관**하고 **브라우저의 토큰 요청을 Aimbase 로 중계**하는 것. 필요 시 소비앱 자체 로그인 검증을 앞에 둔다.

#### Node.js (Express 없이 내장 http)

```js
const http = require("http");

async function issueWidgetToken() {
  const res = await fetch(`${process.env.AIMBASE_URL}/api/v1/sessions/issue-widget-token`, {
    method: "POST",
    headers: {
      "X-API-Key": process.env.AIMBASE_API_KEY,
      "X-Tenant-Id": process.env.AIMBASE_TENANT_ID,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      origin: process.env.ALLOWED_ORIGIN,  // 소비앱 브라우저 origin
      scopes: ["chat:stream", "workflow:subscribe", "rag:read"],
      ttl_seconds: 1800,
      rag_source_ids: ["kb_office_a"],     // CR-206 이 사용자가 쓸 지식 자료. 사무소별 자료가 없으면 생략
    }),
  });
  if (!res.ok) throw new Error(`Aimbase token ${res.status}: ${await res.text()}`);
  return (await res.json()).data; // { token, expires_at, refresh_after, scopes }
}

http.createServer(async (req, res) => {
  if (req.method === "POST" && req.url === "/my-bff/aimbase-token") {
    // TODO: 여기서 자체 사용자 세션 검증
    try {
      const token = await issueWidgetToken();
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify(token));
    } catch (e) {
      res.writeHead(500, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ error: e.message }));
    }
  }
}).listen(3000);
```

> 완전한 샘플: Aimbase 공개 URL `GET /widget/v1/sample-bff/server.js` (파일 하나, 외부 의존 0).

#### Spring Boot (Java)

```java
@RestController
public class AimbaseTokenController {
    @Value("${aimbase.url}")        private String aimbaseUrl;
    @Value("${aimbase.api-key}")    private String apiKey;
    @Value("${aimbase.tenant-id}")  private String tenantId;
    @Value("${widget.allowed-origin}") private String origin;

    private final RestClient rest = RestClient.create();

    @PostMapping("/my-bff/aimbase-token")
    public Map<String, Object> issueToken() {
        // TODO: 여기서 SecurityContext 의 로그인 사용자 검증
        var body = Map.of("origin", origin,
                          "scopes", List.of("chat:stream", "workflow:subscribe", "rag:read"),
                          "ttl_seconds", 1800);
        @SuppressWarnings("unchecked")
        Map<String, Object> wrapper = rest.post()
            .uri(aimbaseUrl + "/api/v1/sessions/issue-widget-token")
            .header("X-API-Key", apiKey)
            .header("X-Tenant-Id", tenantId)
            .body(body)
            .retrieve().body(Map.class);
        return (Map<String, Object>) wrapper.get("data");
    }
}
```

#### FastAPI (Python)

```python
import os, httpx
from fastapi import APIRouter

router = APIRouter()

@router.post("/my-bff/aimbase-token")
async def issue_token():
    async with httpx.AsyncClient() as client:
        r = await client.post(
            f"{os.environ['AIMBASE_URL']}/api/v1/sessions/issue-widget-token",
            headers={
                "X-API-Key": os.environ["AIMBASE_API_KEY"],
                "X-Tenant-Id": os.environ["AIMBASE_TENANT_ID"],
            },
            json={
                "origin": os.environ["ALLOWED_ORIGIN"],
                "scopes": ["chat:stream", "workflow:subscribe", "rag:read"],
                "ttl_seconds": 1800,
            },
        )
    r.raise_for_status()
    return r.json()["data"]
```

### 2-2. 체크리스트

- [ ] API Key 는 **환경변수**에만 저장. 코드·로그·클라이언트 번들에 절대 넣지 않는다.
- [ ] BFF 엔드포인트 호출 전에 **자체 사용자 인증** 검증 (미인증 요청이 토큰을 받아가지 못하게).
- [ ] `origin` 파라미터는 BFF 가 **고정값**으로 주입하거나 검증 — 클라이언트가 마음대로 바꿀 수 없게.
- [ ] 지난 대화 목록과 프로젝트를 쓰려면 토큰 요청 본문에 그 사용자를 가리키는 `user_ref`(예: 상담원 id)를 BFF 가 로그인 정보로 채운다. 없으면 위젯에 대화 목록이 보이지 않는다 (CR-178, API 가이드 § 17-2, § 34).

---

## 3. 브라우저 삽입 (소비앱 프론트엔드 개발자)

소비앱은 위젯 번들을 **CDN 방식으로 쓰거나, 다운받아 자기 서버에 두거나** 자유롭게 선택.

### 3-1. CDN 방식 (Aimbase 가 정적 서빙)

운영 화면은 버전 고정 주소에 무결성 값을 붙여 씁니다(CR-202). 버전 폴더는 올린 뒤 바뀌지 않고, 새 버전은 변경 안내 문서를 받은 뒤 주소를 바꿔 올립니다. 주소 고르는 법과 새 버전을 내는 순서는 [채팅창 버전과 변경 안내](chat-widget-versions.md).

```html
<script src="https://aimbase.company.com/widget/v1.0.0/aimbase-chat.umd.global.js"
        integrity="sha384-<v1.0.0/manifest.json 의 aimbase-chat.umd.global.js sha384>"
        crossorigin="anonymous"></script>
<aimbase-chat
  base-url="https://aimbase.company.com"
  token-endpoint="/my-bff/aimbase-token"
  display="bubble"
></aimbase-chat>
```

최신 주소 `/widget/v1/` 는 Aimbase 를 배포할 때마다 바뀝니다. 개발 환경에서 새 버전을 먼저 볼 때 씁니다.

```html
<script src="https://aimbase.company.com/widget/v1/aimbase-chat.umd.global.js"></script>
<aimbase-chat
  base-url="https://aimbase.company.com"
  token-endpoint="/my-bff/aimbase-token"
  display="bubble"
></aimbase-chat>
```

**장점**: 버전 고정 주소는 검토한 버전만 실행됩니다. 최신 주소는 Aimbase 가 배포하면 다음에 열 때 반영됩니다.
**단점**: Aimbase 서버/URL 에 의존. 오프라인·폐쇄망 불가.

### 3-2. 다운로드 방식 (소비앱 자체 호스팅)

로더(첫 파일)는 같은 폴더의 `aimbase-chat.esm.js` 와 조각 파일을 불러오므로 버전 폴더의 파일을 모두 받아 한 폴더에 둡니다. 받을 파일은 그 버전의 `manifest.json` 에 있습니다(CR-202).

```bash
# 소비앱 배포 스크립트에 한 번만 추가
V=v1.0.0; BASE=https://aimbase.company.com/widget/$V
mkdir -p public/assets/aimbase-chat && cd public/assets/aimbase-chat
curl -fsSO $BASE/manifest.json
for f in $(python3 -c 'import json;print(" ".join(x["name"] for x in json.load(open("manifest.json"))["files"]))'); do
  curl -fsSO $BASE/$f
done
```

```html
<script src="/assets/aimbase-chat/aimbase-chat.umd.global.js"></script>
<aimbase-chat base-url="https://aimbase.company.com"
              token-endpoint="/my-bff/aimbase-token"
              display="bubble"></aimbase-chat>
```

**장점**: Aimbase URL 변경·장애 영향 없음. 폐쇄망·규제 환경 가능. 버전 고정.
**단점**: Aimbase 가 버그 수정해도 수동으로 다시 받아 배포해야 반영.

### 3-3. npm 방식 (번들러 통합)

```bash
npm install @aimbase/chat-widget-embed
```

```ts
import { defineAimbaseChat, createWidget } from "@aimbase/chat-widget-embed";

// (A) Web Component 로 — HTML 에 <aimbase-chat> 사용
defineAimbaseChat();

// (B) JS API 로 직접 — React/Vue 컨테이너 내부
const handle = createWidget({
  baseUrl: "https://aimbase.company.com",
  authResolver: async () => {
    const res = await fetch("/my-bff/aimbase-token", { method: "POST" });
    return (await res.json()); // { token, expires_at, refresh_after }
  },
  display: "inline",
  target: document.getElementById("chat-container"),
  ragSourceId: "kb_rescue",
  contextProvider: () => ({ orderId: currentOrderId, page: "order-detail" }),
  on: {
    onWorkflowStep: (ev) => console.log("workflow", ev),
    onApprovalRequired: (ev) => openMyOwnApprovalFlow(ev),
  },
});
```

### 3-4. 주요 옵션

| 속성 | 값 | 기본 | 설명 |
|------|-----|------|------|
| `base-url` | URL | 필수 | Aimbase 서버 URL |
| `token-endpoint` | URL | — | BFF 프록시 경로 (authResolver 를 JS 로 주입 시 생략 가능) |
| `display` | `bubble` \| `inline` \| `panel` | `inline`(CE) | 렌더 모드 |
| `session-id` | string | auto UUID | 대화 세션. 그 대화가 이 사용자의 것으로 서버에 있으면 위젯이 뜰 때 내용을 읽어 보인다 (CR-178) |
| `rag-source-id` | string | 토큰의 기본 자료 | 지식 자료 ID. 지정하면 그 자료를 찾아 답하고 출처(citations)를 보인다. 토큰에 허용 자료(`rag_source_ids`)가 있으면 그 안이어야 하고, 비우면 첫 자료다. 목록 밖이면 404 `rag_source_not_found` (CR-206) |
| `theme-mode` | `light` \| `dark` \| `auto` | `auto` | 테마 |
| `connection-id` | string | 테넌트 기본 | 쓸 연결. 모델 목록과 깊게 생각하기 단추가 이 연결을 따른다 |
| `model` | string | 연결 기본 모델 | 처음 고른 모델. 연결의 허용 모델에 없으면 연결 기본 모델로 시작한다 |
| `suggestions` | JSON 배열 또는 언어별 JSON | 없음 | 첫 화면 추천 질문, 최대 4개. 예 `'["고객이 원하는 것은?","답변 초안"]'`. 화면 언어마다 다르게 주려면 `'{"ko":["주문 현황"],"en":["Order status"]}'` (CR-175, CR-177) |
| `empty-title` | string 또는 언어별 JSON | 위젯 기본 문구 | 첫 화면 안내 제목. `{` 로 시작하면 `'{"ko":"무엇을 도와드릴까요?","en":"How can I help?"}'` 처럼 언어별 글로 읽는다 (CR-175, CR-177) |
| `empty-subtitle` | string 또는 언어별 JSON | 없음 | 첫 화면 안내 한 줄. 언어별 글은 `empty-title` 과 같은 모양 (CR-175, CR-177) |
| `locale` | `ko` \| `en` | `ko` | 화면 언어 기본값. `en-US` 처럼 지역이 붙어도 된다. 사용자가 더 보기에서 바꾸면 그 브라우저에서는 그 값을 따른다 (CR-177) |
| `font-size` | `small` \| `medium` \| `large` | `medium` | 글자 크기 기본값. 사용자가 더보기에서 바꾸면 그 브라우저에서는 그 값을 따른다 (CR-175) |
| `allow-approval` | `true` \| `false` | `true` | 워크플로우 승인 카드에 승인, 거절 단추를 둘지. `false` 면 카드에 단추를 두지 않고 `onApprovalRequired` 로만 알린다. 붙이는 앱이 자기 결재 화면을 쓸 때 끈다. 대화 중 도구 승인 카드는 서버가 기다리므로 이 값과 상관없이 뜬다 (CR-185) |
| `screen-key` | string | 없음 | 화면 키. 그 화면에서 나눈 내 대화만 목록에 보이고, 위젯이 뜰 때 그 화면의 대화를 연다. 붙은 뒤 바꾸면 토큰을 다시 받고 그 화면의 대화로 바꾼다. 다른 속성을 바꾼 뒤 맨 마지막에 바꾼다. 위젯 토큰에 `user_ref` 가 있어야 한다 (CR-194) |
| `history-list` | `off` | 보임 | `off` 면 왼쪽 대화 목록과 목록 단추를 숨긴다. 붙은 뒤 바꿔도 바로 반영한다 (CR-194) |
| `connection-group-id` | string | 없음 | 계정 묶음 번호. 대화, 모델 목록, 다음 질문 제안이 그 묶음으로 가고 한 계정의 사용 한도가 차면 다음 계정이 답한다. `connection-id` 와 같이 주면 묶음을 쓴다. 붙은 뒤 바꾸면 설정을 다시 받는다(API 가이드 § 38-4) (CR-194) |
| `bubble-offset-right` | 숫자(px) | `20` | 떠 있는 위젯(`display="bubble"`)의 말풍선 오른쪽 여백. `0` 은 화면 끝에 붙는다. 빈 값, 음수, 숫자가 아니면 `20`. 기억한 창 자리가 없을 때 창도 이 여백에 맞춰 처음 연다. 사람이 말풍선을 끌어 옮기면 그 브라우저에서는 옮긴 자리가 이 여백보다 먼저다(CR-234). 붙은 뒤 바꾸면 다시 붙일 때 반영한다 (CR-202) |
| `bubble-offset-bottom` | 숫자(px) | `20` | 말풍선 아래 여백. 규칙은 `bubble-offset-right` 와 같다. 창은 처음 열 때 이 여백 + 70px 위에 연다. 사람이 옮긴 자리가 먼저다 (CR-202, CR-234) |
| `primary-color` | CSS 색(`#1d4ed8` 등) | 테마 색 | 주 색. 말풍선, 보내기 단추, 내 질문 말풍선 등에 쓰고, 그 위 글자는 대비가 큰 흰색이나 검은색이다. 어두운 테마에도 같은 색이다. 색이 아니면 무시한다. JS `theme.cssVars` 를 주면 그 값이 이긴다. 붙은 뒤 바꾸면 다시 붙일 때 반영한다 (CR-202) |
| `header-notice` | string 또는 언어별 JSON | 없음 | 머리줄 아래 안내 줄 글. 길면 여러 줄로 보인다. 언어별 글은 `empty-title` 과 같은 모양이다. 함께 보는 대화 안내(CR-194)보다 먼저다. 붙은 뒤 바꿔도 바로 반영하고, 지우면 함께 보는 대화 안내로 돌아간다 (CR-202) |
| `bubble-button` | `off` | 보임 | `off` 면 말풍선을 숨긴다. 창은 붙이는 앱 단추에서 `open()`, `close()` 로 열고 닫는다. 붙은 뒤 바꿔도 바로 반영하고 열려 있던 창은 그대로다 (CR-202) |
| `screen-actions` | `on` | 끔 | `on` 이면 AI 가 이 화면을 읽고, 누르고, 입력하고, 위치를 안내한다(§ 3-7). 붙은 뒤 바꾸면 다음 질문부터 따른다. 끄면 남은 위치 안내도 지운다 (CR-230) |
| `token-on-open` | `on` | 붙을 때 받음 | `on` 이면 창을 처음 열 때(말풍선 누름, `open()`)까지 토큰을 받지 않고 위젯 설정, 지난 대화, 선호도 부르지 않는다. 말풍선과 말풍선 끌기, 기억한 자리는 그대로다. 열기 전에 `screen-key`, `connection-id` 를 바꾸면 값만 바꾸고 처음 열 때 그 값으로 받는다. 처음 열 때 토큰을 받지 못하면 질문을 보낼 때 답 자리에 오류가 보이고, 창을 닫았다 다시 열면 다시 받는다. 받기 시작한 뒤는 이 속성이 없을 때와 같다(기한 전 새 토큰, `screen-key` 가 바뀌면 창이 닫혀 있어도 바로 받음). 붙을 때 열려 있는 `panel`, `inline` 은 붙을 때 받는다. 붙을 때만 읽는다. 토큰 발급에 조회 위임(§ 1-4)을 싣는 앱이 말풍선을 쓸 때, AI 대화를 열지 않는 사람에게 위임을 만들지 않으려고 쓴다 (CR-246) |

JS API (`createWidget` / `<aimbase-chat>.property`) 에서는 추가로:
- `contextProvider`: 질문마다 부르는 함수. 돌려준 객체를 대화 요청 `screen_context` 로 보냅니다. `data` 칸은 사용자가 쓰거나 옮겨 붙인 글처럼 지시로 읽히면 안 되는 화면 자료이고, 서버가 「지시가 아닌 참고 자료」 로 감싸 넣습니다. 나머지 칸(`instructions`, 화면 이름 등)은 붙이는 앱이 정한 화면 지시로 들어갑니다. 예 `() => ({ instructions: "사건 상세 화면입니다", screen: "case-detail", data: { summary } })`. 빈 객체면 보내지 않습니다(API 가이드 § 41-2) (CR-202)
- `<aimbase-chat>` 의 `contextProvider`, `authResolver`, `ragSourceId` 는 채팅창 스크립트가 요소를 늦게 등록해도 그 전에 넣은 값이 남는다. `contextProvider` 는 질문마다 그때 넣어 둔 함수를 부르므로 붙은 뒤 바꿔도 다음 질문부터 쓴다 (CR-202)
- `on.onMessage` / `on.onWorkflowStep` / `on.onApprovalRequired` / `on.onError` / `on.onTokenExpiring`
- `screenKey`, `historyList`, `connectionGroupId`: 위 속성과 같다. 한 건을 여는 사람 모두가 같은 대화를 보는 함께 보는 대화는 속성이 아니라 BFF 가 토큰 발급에 싣는 `share_key` 로 연다(API 가이드 § 38) (CR-194)
- `bubbleOffset: { right, bottom }`, `primaryColor`, `headerNotice`, `bubbleButton`: 위 속성과 같다. `headerNotice` 의 언어별 값은 `{ ko: ..., en: ... }` 객체로 준다. 붙은 뒤 머리 안내 문구와 말풍선 숨김은 `update({ headerNotice, bubbleButton })` 로 바꾼다 (CR-202)
- `screenActions`: 위 속성 `screen-actions` 와 같다. 붙은 뒤 `update({ screenActions })` 로 바꾼다 (CR-230)
- `tokenOnOpen`: 위 속성 `token-on-open="on"` 과 같다. 열기 전에 `sendMessage` 를 부르면 그때 받기 시작하고 받은 뒤 보낸다 (CR-246)
- `suggestions`, `emptyTitle`, `emptySubtitle`, `fontSize`, `locale`, `allowApproval`: 위 속성과 같다. 언어별 값은 `{ ko: ..., en: ... }` 객체로 준다 (CR-175, CR-177)
- `sendMessage(text)`: 위젯을 만든 직후 불러도 된다. 위젯이 서버의 위젯 설정과 사용자 선호를 받을 때까지 기다렸다가 파일 만들기와 고른 모델을 실어 보낸다. 길어도 10초 기다리고, 그때까지 받지 못하면 서버 기본값으로 보낸다. 입력칸에서 보낸 질문도 같다 (CR-188)
- `on.onNewConversation({previousSessionId, sessionId})`: 사용자가 새 대화를 시작했을 때. 엘리먼트로 붙였으면 `new-conversation` 이벤트(`detail` 에 같은 값). 앞 대화는 서버에 남는다 (CR-175)

### 3-5. 위젯이 스스로 하는 것 (CR-175, CR-179, CR-180, CR-184, CR-182, CR-181, CR-178, CR-186, CR-183, CR-198, CR-234)

붙이는 앱이 따로 만들 것 없이 위젯 안에 들어 있다.

| 순번 | 기능 | 붙이는 앱이 할 일 |
|---|---|---|
| 1 | 응답 중지(Esc), 다시 생성, 질문 수정, 복사, 새 대화, 크게 보기 | 없음 |
| 2 | 좋아요, 아쉬워요(이유와 한 줄 의견) | 없음. 운영자가 Aimbase 관리 화면 「응답 평가」에서 본다 |
| 3 | 모델 선택 | 없음. 운영자가 연결의 「허용 모델」에 둘 이상 넣어야 보인다 |
| 4 | 깊게 생각하기 | 없음. 연결이 지원할 때만 보인다 |
| 5 | 후속 질문 칩과 대화 제목 | 없음. 운영자가 런타임 설정에서 끌 수 있다 |
| 6 | 첫 화면 추천 질문 | `suggestions` 로 질문을 준다 |
| 7 | 글자 크기 | 기본값만 `font-size` 로 줄 수 있다 |
| 8 | AI 가 만든 파일을 옆 창에서 미리보기(pptx, docx, pdf, xlsx, csv, HTML, SVG, 그림, 마크다운, 글). 슬라이드는 「발표」로 화면 가득 넘긴다 | 없음. 파일 칩을 누르면 열리고, 받기는 칩 끝과 옆 창의 「다운로드」 단추로 한다 |
| 9 | 응답 안 HTML 코드 블록의 「실행」, SVG 코드 블록의 그림 보기와 「옆 창에서 보기」 | 없음. HTML 은 격리된 틀에서 돌고 바깥 주소로 데이터를 보내지 못한다 |
| 10 | + 메뉴 「그림 만들기」 와 그림 아래 크게 보기, 다운로드, 「그림 고치기」 (CR-184) | 없음. 운영자가 그 대화 연결에 「그림 연결」 을 선택해야 메뉴가 보인다(운용 가이드 § 2-16) |
| 11 | 화면 언어(한국어, English) | 기본값만 `locale` 로 줄 수 있다. 붙이는 앱이 주는 글은 언어별로 줄 수 있다 (CR-177) |
| 12 | AI 가 만든 워드, PDF, 엑셀, PPT, CSV 파일을 파일 칩으로 받기 (CR-182) | 없음. 운영자가 런타임 설정 `chat.file-create.enabled` 로 끌 수 있다 |
| 13 | 응답 아래 「저장」(PDF, 워드), 더 보기 「대화 내보내기」(PDF, 워드, 마크다운) (CR-182) | 없음. PDF 는 Aimbase 서버에 한글 글꼴이 있을 때만 보인다 |
| 14 | 더 보기 「공유 링크 만들기」, 파일 칩 끝 「공유」. 그 순간의 사본을 링크를 가진 사람이 기한 안에 로그인 없이 연다 (CR-182) | 없음. 운영자가 공개 주소 `chat.share.public-base-url` 을 넣어야 보인다(운용 가이드 § 2-17) |
| 15 | 더 보기 「기억과 선호」: 내 선호 글, 자동 기억 목록과 삭제, 켜고 끄기. 마지막에 선택한 모델과 깊게 생각하기를 새 대화에 다시 적용 (CR-179) | 토큰 발급 때 `user_ref` 를 사람마다 다르게 준다. 없으면 메뉴가 보이지 않는다. 새 대화의 처음 모델은 마지막에 선택한 모델, `model` 옵션, 연결 기본 모델 순이다 |
| 16 | 옆 창 아래 입력칸으로 문서를 대화로 고치기, 선택한 부분만 고치기, 버전 「이전」, 「다음」과 「이 버전으로 되돌리기」 | 없음. 원본 없는 파일(사람이 올린 pptx 등)은 실행기 연결에서만 입력칸이 보인다. 파일 만들기(`chat.file-create.enabled`)를 끄면 AI 가 만든 파일에도 입력칸이 없다 |
| 17 | 왼쪽 칸 지난 대화 목록(검색, 이어보기, 이름 바꾸기, 삭제)과 프로젝트(지시문, 자료). 더 보기 「프로젝트로 옮기기」, + 메뉴 「프로젝트 자료에서」 (CR-178) | 토큰을 받을 때 `user_ref` 를 싣는다(2-2). 없으면 목록 단추와 메뉴가 숨는다. 다른 화면에서 만든 지난 대화를 이어 물어도 맥락은 지금 화면의 `contextProvider` 값이 실린다 |
| 18 | 응답 아래 「읽어 주기」. 응답을 소리로 읽고, 다시 누르거나 Esc 로 멈춘다 | 토큰 scopes 에 `chat:tts` 를 넣는다 |
| 19 | 입력칸의 「음성 대화」. 말로 묻고 답을 소리로 듣는다. 질문과 답은 대화 칸에 글로도 쌓인다 | 토큰 scopes 에 `chat:voice` 를 넣는다. 위젯을 iframe 안에 두면 `allow="microphone"` 를 준다 |
| 20 | 파일 첨부: 사진, PDF, 엑셀(xlsx, xls), CSV, TSV, 워드(docx), 텍스트(txt, md). 엑셀, CSV, TSV 는 AI 가 계산 도구로 값을 구해 표와 그래프로 답한다 (CR-183) | 없음. 받는 종류와 크기 상한은 Aimbase 런타임 설정에서 온다(운용 가이드 § 2-21). 토큰 scopes 에 `chat:upload` |
| 21 | 응답 안 막대, 선 그래프와 수식. 그래프는 머리줄 「표」 로 같은 값을 표로 보고 복사, CSV, 엑셀로 받는다 (CR-183) | 없음 |
| 22 | + 메뉴 「이 화면 캡처」: 지금 보는 화면 한 장을 그림으로 첨부한다 (CR-183) | 없음. https 화면에서만 보이고 모바일처럼 화면 공유가 없는 브라우저에서는 숨는다. 위젯을 얹은 페이지가 iframe 안이면 그 iframe 에 `allow="display-capture"` 를 준다 |
| 23 | 승인 요청 카드. AI 가 승인이 필요한 도구를 부르면 응답 안에 카드가 떠 승인, 거절로 정한다. 워크플로우 승인 대기도 진행 칸의 같은 카드로 정한다 (CR-185) | 대화 중 도구 승인은 없음. 운영자가 정책 「도구 실행 전 승인」으로 대상 도구를 골라야 뜬다(운용 가이드 § 3-2). 워크플로우 카드에서 정하려면 토큰에 `workflow:approve` 가 있어야 하고, 승인자 목록이 있는 단계는 토큰을 받을 때 `user_ref` 를 줘야 한다. 없으면 단추 대신 「승인자만 정할 수 있습니다」 |
| 24 | 대화창 옮기기와 크기 바꾸기. 떠 있는 위젯(`bubble`)은 머리줄을 끌어 옮기고 네 변과 네 모서리를 끌어 크기를 바꾼다. 옆 칸 위젯(`panel`)은 왼쪽 변을 끌어 폭을 바꾼다. 창은 화면 가장자리 8px 안에 머물고 최소 크기는 떠 있는 창 320x400, 옆 칸 폭 320 이다. 크게 보기 동안은 옮기지 않고 닫으면 전 자리로 돌아온다 (CR-198) | 없음. 자리와 크기는 그 브라우저에만 기억한다(localStorage `aimbase-chat:floating-rect`, `aimbase-chat:side-width`). 칸 안 위젯(`inline`)은 붙이는 앱의 칸 크기를 따르므로 바뀌지 않는다 |
| 25 | 채팅 단추 끌어 옮기기. 떠 있는 위젯(`bubble`)의 말풍선 단추를 누른 채 끌면 옮겨지고, 끌고 놓으면 창은 열리지 않는다(마우스 3px, 손가락 8px 넘게 움직이면 끌기). 옮긴 자리는 가까운 모서리에서 떨어진 거리로 그 브라우저에 기억하고(`aimbase-chat:bubble-position`), 창 자리를 기억하지 않았으면 창을 단추 옆에서 연다. iframe 방식도 같다 (CR-234) | 없음. 끄는 옵션은 없다. `bubble-offset-*` 는 사람이 옮기기 전의 자리다 |

위젯 토큰에 `chat:stream` 이 있어야 한다. 마이크 단추는 토큰 scopes 에 `chat:stt` 가 있을 때만 보이므로, BFF 는 Aimbase 가 준 scopes 를 위젯에 그대로 넘긴다. 파일 미리보기는 받기와 같은 권한이라 토큰 scopes 에 `chat:upload` 가 있어야 한다. 「읽어 주기」는 `chat:tts`, 「음성 대화」는 `chat:voice` 가 있어야 보인다. 서버 API 는 API 가이드 § 28, § 29, § 32, § 33, § 34, § 35, § 36, 운영 설정은 운용 가이드 § 2-14, § 2-18, § 2-19, § 2-20, § 2-21.

### 3-6. iframe 방식 (CR-203)

채팅창 코드가 소비앱 화면과 같은 출처에서 돌면 안 되는 곳에 씁니다. 채팅창은 Aimbase 주소의 전용 페이지 안에서 돌아 소비앱의 쿠키와 브라우저 저장소에 닿지 않고, Aimbase 가 채팅창을 바꿔도 소비앱 화면 코드는 그대로입니다. 소비앱 화면에 남는 Aimbase 코드는 외부 의존이 없는 연결 스크립트 한 파일입니다. 채팅창의 모양과 기능은 § 3-1 방식과 같습니다.

```html
<script src="https://aimbase.company.com/widget/v1/aimbase-chat-frame.js"></script>
<aimbase-chat-frame
  base-url="https://aimbase.company.com"
  token-endpoint="/my-bff/aimbase-token"
  display="bubble"
  screen-key="case-12"
></aimbase-chat-frame>
<script>
  document.querySelector("aimbase-chat-frame").contextProvider = () => ({ caseId: 12, page: "case-detail" });
</script>
```

| 순번 | 항목 | 내용 |
|---|---|---|
| 1 | 연결 스크립트 | `/widget/v1/aimbase-chat-frame.js` 한 파일(약 27 KB, 화면 조작 실행 포함). 조각을 더 받지 않으므로 받아서 소비앱 서버에 두어도 됩니다(§ 3-2 와 같은 방법) |
| 2 | 요소와 속성 | `<aimbase-chat-frame>`. 속성은 § 3-4 표와 같고 `frame-src` 하나만 더합니다. 붙은 뒤 속성을 바꾸면 채팅창에 넘깁니다. `display`, `base-url`, `token-endpoint`, `frame-src`, `token-on-open` 은 붙을 때만 읽습니다. `token-on-open="on"` 이면 처음 열 때까지 전용 페이지가 토큰을 묻지 않습니다. 이 속성이 생기기 전 연결 스크립트는 이 속성을 넘기지 않으므로 지금처럼 붙을 때 받습니다 (CR-246) |
| 3 | `display` 기본값 | 적지 않으면 `inline`(칸 안)으로 `<aimbase-chat>` 과 같습니다. 칸 안은 부모 요소 높이를 채우고 최소 400px 입니다 |
| 4 | 전용 페이지 주소 | `frame-src` 가 있으면 그 주소, 없으면 연결 스크립트와 같은 폴더의 `frame.html` 입니다. 스크립트를 소비앱 서버에 복사해 두었으면 `base-url` 아래 `/widget/v1/frame.html` 입니다. 보통은 적지 않습니다 |
| 5 | 토큰 | BFF(§ 2)는 그대로입니다. 토큰 발급 요청의 `origin` 은 **소비앱 화면의 출처**입니다(iframe 안 Aimbase 주소가 아님). 다르면 채팅창 대신 「이 화면에서는 채팅창을 열 수 없습니다」가 보입니다 |
| 6 | 허용 주소 | `widget.allowed-origins`(§ 1-2)에 소비앱 화면 출처가 있어야 끼워집니다 |
| 7 | JS 속성 | `contextProvider`(Promise 를 돌려줘도 됩니다. JSON 값만 넘어가고 함수와 DOM 은 빠집니다), `authResolver`(token-endpoint 대신), `ragSourceId`. 스크립트를 `defer`, `async` 로 넣어 요소가 늦게 등록돼도 그 전에 넣은 값은 남습니다 |
| 8 | 메서드와 이벤트 | `open()`, `close()`, `isOpen()`, `new-conversation` 이벤트. § 3-4 의 `on.*` 콜백, `sendMessage`, `createWidget` 은 이 방식에 없습니다. `allow-approval="false"` 로 승인을 소비앱 결재 화면에서 받으려면 `<aimbase-chat>` 방식을 씁니다 |
| 9 | 창 자리와 크기 | 머리줄 끌기, 가장자리 크기 바꾸기, 크게 보기, 왼쪽 대화 목록은 `<aimbase-chat>` 과 같습니다. 기억도 같은 이름으로 소비앱 출처 브라우저 저장소에 남아 두 방식을 바꿔도 이어집니다 |
| 10 | 브라우저 기능 | 연결 스크립트가 iframe 에 마이크, 화면 캡처, 복사, 전체 화면을 허용합니다. 소비앱 화면 자체가 다른 iframe 안이면 그 iframe 에도 같은 허용을 줍니다 |
| 11 | 소비앱 CSP | 소비앱 화면에 보안 정책(CSP)이 있으면 `frame-src` 에 Aimbase 주소, `script-src` 에 연결 스크립트 주소를 넣습니다 |
| 12 | iframe 만 두지 않습니다 | 연결 스크립트 없이 `<iframe src=".../frame.html">` 만 두면 3초 뒤 「이 화면은 연결된 서비스 화면 안에서만 열 수 있습니다」만 보입니다. 토큰과 화면 자료는 연결 스크립트가 넘깁니다 |
| 13 | 화면 조작 | `screen-actions="on"` 이면 연결 스크립트가 소비앱 화면에서 화면 조작을 실행합니다(§ 3-7). 화면 조작이 들어가기 전 연결 스크립트를 소비앱 서버에 복사해 두었으면 속성을 켜도 꺼진 채이므로 새 스크립트로 바꿉니다 (CR-230) |

**두 방식 고르기**

| 순번 | 방식 | 고를 때 |
|---|---|---|
| 1 | `<aimbase-chat>` | 콜백(`on.*`)과 `sendMessage` 로 소비앱 화면이 채팅창과 깊게 주고받을 때, npm 으로 번들할 때 |
| 2 | `<aimbase-chat-frame>` | 채팅창 코드를 소비앱 출처와 갈라야 할 때, 여러 소비앱에 같은 방식으로 붙일 때 |

### 3-7. 화면 조작 (CR-230)

속성 `screen-actions="on"` 을 주면 위젯 AI 가 사용자가 보는 화면을 읽고, 단추를 누르고, 입력하고, 키를 누르고, 화면의 요소에 테두리와 말풍선을 띄워 위치를 안내합니다. 조작은 사용자 브라우저의 그 화면에서 일어나므로 화면이 보이는 권한 그대로이고, 서버나 계정을 더 열지 않습니다. 끄면 지금과 같습니다.

| 순번 | 소비앱이 할 일 | 내용 |
|---|---|---|
| 1 | 켜기 | `<aimbase-chat screen-actions="on">` 또는 JS `screenActions: true`. iframe 방식은 `<aimbase-chat-frame screen-actions="on">` |
| 2 | 승인 받을 단추 표시 | 저장, 삭제, 확정처럼 되돌리기 어려운 단추(또는 그 단추를 감싼 요소)에 `data-aimbase-confirm` 을 답니다. AI 가 누르기 전에 대화창에 승인 요청 카드(작업 「화면 누르기」)가 뜨고, 사용자가 승인해야 누릅니다 |
| 3 | 가릴 곳 표시 | 개인정보처럼 AI 에게 보내지 않을 영역에 `data-aimbase-hidden` 을 답니다. 그 안은 읽지도 만지지도 않습니다. 비밀번호 필드 값과 파일 필드는 표시가 없어도 읽지 않고 만지지 않습니다. 그 밖에 보이는 글은 AI 에게 가므로 가릴 곳은 소비앱이 표시합니다 |
| 4 | 화면 옮김 | AI 가 메뉴를 눌러 화면이 바뀌면(화면 키가 바뀌면) 위젯을 다시 띄우지 않고 지금 대화를 이어 갑니다. 응답이 도는 동안과 마지막 누르기, 입력, 키 뒤 5초까지입니다. 그 밖에 사용자가 옮기면 지금처럼 그 화면의 대화로 다시 뜹니다. 이어 간 대화를 그 화면의 토큰으로 이어 쓸 수 없으면(함께 보는 대화 키가 다름 등) 그 화면의 새 대화로 다시 뜨고 「화면이 바뀌어 새 대화를 시작했습니다」 를 남깁니다 |
| 5 | 연결 | 연결 방식(API, Claude CLI)과 도구 노출 설정은 바꾸지 않아도 됩니다. 화면 조작 도구는 화면 조작을 켠 위젯 대화에만 붙습니다 |

- 조작은 화면에 프로그램 이벤트(포인터, 마우스, 키, input, change)를 냅니다. 실제 누름(`isTrusted`)만 받는 부품은 반응하지 않으며, 그때 AI 는 바뀌지 않은 화면을 보고 다른 방법을 쓰거나 위치 안내로 사용자에게 누르게 합니다
- 한 번에 읽는 요소 수(`chat.screen-read-max-items`, 기본 300)와 동작 하나를 기다리는 시간(`chat.screen-action-timeout-seconds`, 기본 15초)은 런타임 설정입니다

---

## 4. UI 모드 선택 가이드

| 모드 | 용도 예시 |
|------|---------|
| `bubble` | 전역 도우미 — 모든 페이지 우하단. 사용자가 필요할 때 연다 |
| `inline` | 특정 기능 내장 — 주문 상세 페이지에서 "이 주문 환불 처리해줘" 전용 채팅 영역 |
| `panel` | 관리자 도구 — 항상 열린 측면 패널. 워크플로우 스튜디오 병행 작업 |

---

## 5. 트러블슈팅

| 증상 | 원인 | 해결 |
|------|------|------|
| 위젯 마운트 시 CORS 에러 | `widget.allowed-origins` 에 소비앱 origin 미등록 | 관리자가 CSV 추가 (§ 1-2). 프로토콜·포트 정확히 일치해야 함 |
| `401 API Key is required` | BFF 가 JWT 로 Aimbase 호출 | 반드시 `X-API-Key` 헤더로 호출 |
| `400 origin is not allowed` | 토큰 발급 body 의 `origin` 과 화이트리스트 불일치 | 둘을 맞춘다. 프로토콜·포트 포함 |
| `403` 가 간헐 발생 | 위젯 토큰 만료 | 위젯이 자동 갱신하지만 네트워크 오류 시 실패 가능. `on.onTokenExpiring` 콜백에서 재시도 |
| 답 대신 「질문이 많아 잠시 받을 수 없습니다. N초 뒤 다시 시도」 가 보인다 | 테넌트의 채팅 분당 요청 한도(위젯 토큰 요청만 따로 센다)를 넘어 429 (CR-205) | N초 뒤 「다시 시도」. 자주 보이면 Aimbase 운영자에게 「구독 관리」 의 채팅 분당 요청 한도 조정을 요청한다 |
| `done` 이벤트에 citations 없음 | `rag-source-id` 미지정(토큰에도 허용 자료 없음), 검색 결과 0건, 또는 Aimbase 서버가 CR-206 전 판이라 이 칸을 받지 않음 | 속성이나 토큰 `rag_source_ids` 로 자료를 정하고 그 자료에 넣은 문서를 확인한다. 서버를 올린다 |
| `404 rag_source_not_found` | 속성 `rag-source-id` 가 토큰 허용 자료 밖이거나 테넌트에 없는 자료 | BFF 가 실은 `rag_source_ids` 와 속성 값을 맞춘다. 사무소별 자료는 속성을 비우고 토큰에만 싣는다 (CR-206) |
| 워크플로우 subscribe 연결은 되는데 이벤트 없음 | 이미 종료된 run | `workflow.snapshot` + `workflow.done` 1회씩만 오고 close 되는 정상 동작 |
| 모델 선택 칸이 없다 | 연결의 허용 모델이 비었거나 하나 | 운영자가 연결 「허용 모델」에 둘 이상 넣는다 (운용 가이드 § 2-14) |
| 깊게 생각하기 단추가 없다 | 그 연결이 요청마다 생각을 바꾸지 못함 | Anthropic API 나 Claude CLI 연결을 쓴다 |
| 다시 생성, 평가 단추가 없다 | Aimbase 서버가 CR-175 전 판이라 `done` 에 `turn_seq` 가 없음 | 서버를 올린다 |
| 마이크 단추가 없다 | 위젯에 넘긴 토큰 scopes 에 `chat:stt` 가 없음 | BFF 가 받은 scopes 를 그대로 넘긴다 |
| 「읽어 주기」, 「음성 대화」 단추가 없다 | 토큰 scopes 에 `chat:tts`, `chat:voice` 가 없음, 또는 운영자가 끔 | BFF 가 토큰을 받을 때 두 scope 를 넣고 위젯에 그대로 넘긴다. 운영 설정은 운용 가이드 § 2-20 |
| 「음성 대화」를 누르면 「마이크 권한이 필요합니다」 | 브라우저 마이크 권한 거부, 또는 iframe 에 `allow="microphone"` 없음 | 권한을 허용하고 iframe 속성을 더한다. https 화면이어야 마이크가 열린다 |
| 파일 칩을 눌러도 받기만 된다 | Aimbase 서버가 CR-180 전 판이라 파일 목록에 미리보기 종류가 없음 | 서버를 올린다 |
| HTML 「실행」 화면에서 스크립트나 바깥 그림이 돌지 않는다 | 붙이는 앱 화면의 보안 정책(CSP)이 실행 틀에도 걸림 | 앱의 CSP 가 그 스크립트와 주소를 허용해야 한다 |
| 「공유 링크 만들기」, 「공유」 가 없다 | Aimbase 런타임 설정에 공개 주소가 없음 | 운영자에게 `chat.share.public-base-url` 을 요청한다 |
| 「저장」, 「대화 내보내기」 가 없다 | Aimbase 서버가 CR-182 전 판이라 위젯 설정에 형식 목록이 없음 | 서버를 올린다 |
| iframe 방식: 채팅창 자리가 비고 브라우저 콘솔에 `frame-ancestors` | `widget.allowed-origins` 에 소비앱 화면 출처가 없음 | § 1-2 로 넣는다. 5분 안에 반영 (CR-203) |
| iframe 방식: 「이 화면에서는 채팅창을 열 수 없습니다」 | 토큰 발급 요청의 `origin` 이 소비앱 화면 출처와 다름 | BFF 가 화면 출처를 `origin` 으로 보낸다 (CR-203) |
| iframe 방식: 「이 화면은 연결된 서비스 화면 안에서만 열 수 있습니다」 | `frame.html` 을 바로 열었거나 연결 스크립트 없이 iframe 만 둠 | `<aimbase-chat-frame>` 으로 붙인다 (CR-203) |
| iframe 방식: 칸 안 채팅창이 낮다 | 부모 요소에 높이가 없음 | 부모 요소에 높이를 준다. 최소 400px (CR-203) |

---

## 6. 서버 API 상세 (참고)

상세한 엔드포인트 스펙·요청/응답 포맷은 별도 문서:
- **API 레퍼런스**: `docs/guides/aimbase-api-guide.md` § 17, § 28
- **운영 가이드**: `docs/guides/aimbase-ops-guide.md` § 2-5, § 2-14, 시나리오 N
- **위젯 패키지 README**: `packages/chat-widget-embed/README.md`

## 7. 빌드 산출물 (공개 URL)

| URL | 용도 |
|-----|------|
| `/widget/v1.0.0/aimbase-chat.umd.global.js` | 버전 고정 주소의 로더. 같은 폴더에 esm, 조각, `aimbase-chat.d.ts`, `manifest.json` 이 있습니다 (CR-202) |
| `/widget/v1.0.0/manifest.json` | 그 버전의 파일 이름, 크기, 무결성 값(sha384) (CR-202) |
| `/widget/v1/aimbase-chat.umd.global.js` | `<script>` 로드 (약 17 KB) |
| `/widget/v1/aimbase-chat.esm.js` | 번들러 import (약 25 KB) |
| `/widget/v1/aimbase-chat.d.ts` | TypeScript 타입 |
| `/widget/v1/aimbase-chat-frame.js` | iframe 방식 연결 스크립트 (약 27 KB, § 3-6) |
| `/widget/v1/frame.html` | iframe 방식 채팅창 전용 페이지. 연결 스크립트가 끼우며 소비앱이 직접 쓰지 않는다 |
| `/widget/v1/aimbase-chat.frame.js` | 전용 페이지 스크립트. 전용 페이지가 부른다 |
| `/widget/v1/guide.html` | 이 가이드의 HTML 버전 (공개 서빙) |

위 모두 **인증 없이** 접근 가능. 소비앱은 이 URL 을 `<script src>` 로 직접 쓰거나 curl 로 받아 자기 서버에 배치할 수 있다.

**버전 폴더 (2026-11-28, CR-202)**: `/widget/v<메이저>.<마이너>.<패치>/` 의 파일은 올린 뒤 바뀌지 않아 모두 1년 캐시(`immutable`)다. 아래 브라우저 캐시 설명은 최신 주소 `/widget/v1/` 의 것이다.

**브라우저 캐시 (2026-11-12, CR-175)**: 위 파일들은 이름이 판마다 같으므로 브라우저가 열 때마다 바뀌었는지 묻게 둔다(`Cache-Control: no-cache`, 바뀌지 않았으면 304). 이름 끝에 내용 해시가 붙은 나머지 조각(`chunk-XXXXXXXX.js` 등)만 1년 캐시(`immutable`)다. 그래서 Aimbase 를 배포하면 소비앱이 할 일 없이 다음 열 때 새 위젯이 뜬다.

그 전에는 모든 파일이 30일 캐시였다. 그때 받아 둔 사본은 기한까지 브라우저가 다시 묻지 않으므로, 소비앱은 **한 번만** 로더 주소 끝에 판 표시를 붙인다(예 `aimbase-chat.umd.global.js?v=2`). 로더는 자기 주소의 쿼리를 그대로 esm 주소에 붙여 부르므로 두 파일 모두 옛 사본을 건너뛴다. 표시는 Aimbase 가 이 변경을 반영한 뒤에 붙인다. 먼저 붙이면 새 주소에 옛 30일 설정이 다시 걸린다.

---

## 8. 후속 기능 (현재 범위 외)

- CR-059: Vue/Svelte 전용 래퍼
- CR-060: 음성 입력 (STT) UI
- CR-061: 파일 업로드
- CR-062: CDN 배포 인프라 (필요 시 외부 CDN 도입)

**문의**: CR-058 관련 개선 요청은 Aimbase 프로젝트 저장소 이슈로.
