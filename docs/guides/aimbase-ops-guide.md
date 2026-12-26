# Aimbase 운용 가이드

> **v3.69.2** | 2026-12-27 | Aimbase v8.18.0 기준

Aimbase 플랫폼을 운영하기 위한 관리자 가이드입니다.
소비앱 연동은 [aimbase-api-guide.md](aimbase-api-guide.md)를 참조하세요.

---

## 접속 정보

| 용도 | URL | 비고 |
|------|-----|------|
| **관리 UI** | `http://{서버IP}:3200` | React SPA (nginx 프록시) |
| **REST API** | `http://{서버IP}:8280/api/v1` | Spring Boot |
| **RAG Sidecar** | `http://{서버IP}:8281` | Python MCP Server (내부용) |

> 관리 UI에 접속하면 `/api/**` 요청이 BE로 자동 프록시됩니다. 소비앱에서 API를 직접 호출할 때만 8280 포트를 사용하세요.

---

## 대상 독자

| 역할 | 사용 범위 | 이 문서에서 다루는 내용 |
|------|----------|----------------------|
| **플랫폼 관리자** (SUPER_ADMIN) | Aimbase Platform UI | 테넌트 생성, 구독/과금, API Key 발급, 모니터링 |
| **테넌트 관리자** (ADMIN) | Aimbase 테넌트 UI | Connection, 정책, 프롬프트, 스키마, 워크플로우, RAG, MCP 설정 |
| **소비앱 개발자** | — | 이 문서 대상 아님 → [aimbase-api-guide.md](aimbase-api-guide.md) |

---

## 1. 초기 세팅 플로우

새 서비스를 Aimbase에 온보딩할 때의 순서입니다.

```
[1] 테넌트 생성 → [2] Connection 등록 → [3] 정책 세팅 → [4] 지식소스 준비
     ↓                                                        ↓
[5] 프롬프트/스키마 등록                                   [6] RAG 인제스션
     ↓                                                        ↓
[7] 워크플로우 구성 ─────────────────────────────────────→ [8] API Key 발급 → 소비앱 연동
```

각 단계를 아래에서 상세히 설명합니다.

---

## 2. 플랫폼 관리 (SUPER_ADMIN)

> 모든 `/api/v1/platform/**` 엔드포인트는 Master DB에서 동작합니다.

### 2-1. 테넌트 관리

테넌트는 Database-per-Tenant 격리 단위입니다. 테넌트 생성 시 전용 DB 스키마가 자동 프로비저닝됩니다.

**UI 경로**: Platform > Tenants

| 작업 | API | 설명 |
|------|-----|------|
| 목록 조회 | `GET /platform/tenants` | status, domain_app 필터 가능 |
| 생성 | `POST /platform/tenants` | DB 스키마 자동 생성 + Flyway 마이그레이션 |
| 상세 조회 | `GET /platform/tenants/{id}` | 구독, 사용량 이력 포함 |
| 수정 | `PUT /platform/tenants/{id}` | 테넌트 정보 변경 |
| 일시 정지 | `POST /platform/tenants/{id}/suspend` | 접근 차단 (데이터 보존) |
| 재활성화 | `POST /platform/tenants/{id}/activate` | 정지 해제. 테넌트 DB 연결과 DB 판 올리기가 끝난 뒤 `active` 가 되고, 실패하면 500 이며 `suspended` 그대로입니다. 원인을 없앤 뒤 같은 요청을 다시 보냅니다 |
| 삭제 | `DELETE /platform/tenants/{id}` | DB 포함 완전 삭제 (비가역) |

**생성 시 필수 필드**:

```json
{
  "name": "LexFlow CompanyA",
  "identifier": "lexflow_companya",
  "domainApp": "lexflow",
  "dbHost": "db.example.com",
  "dbPort": 5432,
  "dbName": "aimbase_lexflow_companya",
  "adminEmail": "admin@companya.com"
}
```

> **주의**: `identifier`는 생성 후 변경 불가. 소비앱에서 `X-Tenant-Id` 헤더로 사용하는 값이므로 신중히 결정하세요.

### 2-2. 구독/과금 관리

**UI 경로**: Platform > Subscriptions

| 작업 | API | 설명 |
|------|-----|------|
| 구독 목록 | `GET /platform/subscriptions` | 전체 테넌트 플랜 현황 |
| 플랜 변경 | `PUT /platform/subscriptions/{tenantId}` | 플랜, 쿼터 변경. 다른 플랜으로 바꾸면 분당 요청 한도도 그 플랜의 기본 한도로 바뀐다 [CR-191] |
| 분당 요청 한도 변경 | `PUT /platform/subscriptions/{tenantId}` | `{"apiRpmLimit": 600}`. 0 은 무제한 [CR-169] |
| 플랜 목록 | `GET /platform/plans` | 플랜 이름과 플랜별 분당 요청 한도, 채팅 분당 요청 한도 [CR-191, CR-205] |
| 채팅 분당 요청 한도 변경 | `PUT /platform/subscriptions/{tenantId}` | `{"chatRpmLimit": 300}`. 위젯 토큰 요청(채팅)만 따로 세는 상한. 0 은 무제한 [CR-205] |

**테넌트 분당 요청 한도** [CR-169]: 「구독 관리」 화면의 「분당 요청 한도」 칸이나 API 의 `apiRpmLimit` 으로 바꿉니다. 0 은 무제한이고, 음수와 정수가 아닌 값은 400 으로 거절합니다. 재기동 없이 다음 요청부터 적용됩니다. 그 분에 이미 센 수는 그대로라, 지금 수보다 낮게 바꾸면 그 분이 끝날 때까지 거절될 수 있습니다.

운영 chaws 에는 화면이 없어 API 로 바꿉니다. api 는 서버 `127.0.0.1:8280` 에서만 열려 있고(§ 2-10), 로그인 비밀번호는 서버의 `secrets/admin-password` 에 있습니다. 비밀번호를 화면과 파일에 옮겨 적지 않습니다.

**플랜과 분당 요청 한도** [CR-191]: 플랜은 free, starter, pro, enterprise 넷이고, 플랜별 기본 한도는 「운영 설정」의 「플랜」 카드(`plan.<플랜>.api-rpm-limit`, 처음 값 60, 300, 1000, 0)에서 바꿉니다. 테넌트를 만들 때와 플랜을 다른 플랜으로 바꿀 때 그 플랜의 한도가 들어갑니다. 플랜과 `apiRpmLimit` 을 같이 보내면 보낸 값이 들어갑니다. 플랜별 한도를 바꿔도 이미 있는 테넌트는 그대로이니 기존 테넌트는 구독 변경으로 고칩니다. 목록에 없는 플랜 이름은 400 으로 거절합니다. 플랜을 새로 더하려면 한도 설정 행이 있어야 하므로 마이그레이션으로 넣습니다. 운영 chaws 는 화면이 없어 `PUT /platform/settings` 로 바꿉니다.

**채팅 분당 요청 한도** [CR-205]: 채팅창(위젯 토큰)이 보내는 요청은 테넌트 분당 요청 한도와 별개의 칸으로 셉니다. 소비앱 서버가 연동키로 부르는 요청은 채팅이 몰려도 거절되지 않습니다. 값은 「구독 관리」 화면의 「채팅 분당 요청 한도」 칸이나 API 의 `chatRpmLimit` 으로 바꾸고, 규칙(0 은 무제한, 400 거절, 다음 요청부터 적용)은 분당 요청 한도와 같습니다. 플랜별 초기값은 「운영 설정」 플랜 카드의 `plan.<플랜>.chat-rpm-limit`(60, 300, 1000, 0)이고 테넌트를 만들 때와 플랜을 바꿀 때 들어갑니다. 반영(master V96) 때 이미 있는 테넌트는 그때의 분당 요청 한도와 같은 값으로 채워집니다. 429 응답의 `X-RateLimit-Scope` 머리가 어느 칸인지(`tenant`, `chat`) 알립니다.

### 2-3. 사용량 모니터링

**UI 경로**: Platform > Monitoring

| 작업 | API | 설명 |
|------|-----|------|
| 대시보드 | `GET /platform/usage` | 전체 플랫폼 사용량 집계 |

### 2-4. 시스템 API Key 관리

소비앱이 JWT 없이 Aimbase API를 호출할 수 있도록 API Key를 발급합니다.

**UI 경로**: Platform > API Keys

| 작업 | API | 설명 |
|------|-----|------|
| 발급 | `POST /platform/api-keys` | domainApp + tenantId 바인딩 |
| 목록 | `GET /platform/api-keys` | tenantId 필터 가능 |
| 폐기 | `DELETE /platform/api-keys/{id}` | 즉시 비활성화 |
| 재발급 | `POST /platform/api-keys/{id}/regenerate` | 기존 키 폐기 → 동일 설정 신규 발급 |

**발급 예시**:

```json
{
  "name": "LexFlow CompanyA 연동키",
  "domainApp": "lexflow",
  "tenantId": "lexflow_companya",
  "scope": null,
  "expiresAt": null
}
```

> **주의**: 발급 시 반환되는 `apiKey` 값은 최초 1회만 조회 가능합니다. 즉시 안전한 곳에 저장하세요.

### 2-5. 임베드 위젯(Chat Widget) 운영 [CR-058]

소비앱 브라우저에 채팅 + 워크플로우 + RAG 출처 카드를 얹기 위한 전역 설정. 소비앱 BFF 가 API Key 로 Aimbase 의 `POST /api/v1/sessions/issue-widget-token` 을 호출해 단기 JWT 를 대리 발급받고 브라우저로 전달하는 구조이므로, 아래 설정이 비어 있으면 CORS 미허용 또는 발급 거부로 위젯이 붙지 않는다.

**UI 경로**: Platform > Runtime Settings (CR-040) → `widget.*` 카테고리
**저장소**: Master DB `global_config` 테이블. `PlatformSettingsService` 5분 캐시 적용. 수정 시 감사 로그 기록.

| 설정 키 | 타입 | 기본값 | 설명 |
|---------|------|--------|------|
| `widget.allowed-origins` | CSV | *(빈 문자열)* | 위젯 임베드를 허용할 전역 Origin. 비어 있으면 위젯 호출이 전부 CORS 거부된다. 위젯 파일(`/widget/**`)을 실행 중에 읽어 오는 요청도 이 목록으로 판정한다(CR-172). Origin 없는 `<script>` 요청은 판정 대상이 아니다. iframe 방식(CR-203)에서는 채팅창 전용 페이지(`/widget/*/frame.html`)를 끼울 수 있는 화면도 이 목록이다(`Content-Security-Policy: frame-ancestors`). 예: `https://oms.company.com,https://rescue.company.com` |
| `widget.allowed-scopes` | CSV | `chat:stream,chat:upload,workflow:subscribe,rag:read` | 위젯 토큰에 부여 가능한 scope 화이트리스트. 발급 요청 scope 와 교집합만 적용. CR-061: `chat:upload` 미포함 시 위젯 파일 첨부 동작 불가 |
| `widget.token-ttl-seconds` | int | `1800` | 위젯 토큰 기본 TTL (초) |
| `widget.token-max-ttl-seconds` | int | `3600` | 위젯 토큰 최대 TTL 하드캡. 요청 TTL 이 이를 초과하면 cap 적용 + 로그 |

**iframe 방식** [CR-203]: 소비앱이 `<aimbase-chat-frame>` 으로 채팅창 전용 페이지를 끼우는 방식이다. 운영자가 할 일은 소비앱 화면 출처를 `widget.allowed-origins` 에 넣는 것뿐이고 설정 항목은 늘지 않는다. 전용 페이지 응답에만 `frame-ancestors` 가 붙고 그 밖의 응답은 `X-Frame-Options: DENY` 그대로다. 앞단 nginx 가 `/widget/` 응답에 `X-Frame-Options` 나 `frame-ancestors` 를 더하면 전용 페이지가 끼워지지 않으므로 더하지 않는다. 목록에 없는 화면에 끼우면 브라우저 콘솔에 `frame-ancestors` 위반이 찍힌다. API 가이드 § 17-12.

**사무소(지점)별 지식 자료** [CR-206]: 한 테넌트 안에서 사무소마다 다른 자료를 쓰게 하려면 지식 자료를 사무소별로 등록하고(§ 3-6) 자료 ID 를 소비앱에 알린다. 소비앱 서버가 위젯 토큰을 받을 때 `rag_source_ids` 로 그 사용자 사무소의 자료를 실으면, 그 토큰의 대화와 청크 원문 조회는 목록 안의 자료만 쓴다. 위젯 토큰은 지식 자료 API 중 청크 원문 조회만 부를 수 있다. 설정 항목은 늘지 않는다. API 가이드 § 39.

**Tenant Flyway 마이그레이션 자동 적용 [CR-066]**:

CR-066 부터 신규 tenant 마이그레이션(`V54` / `V58` 등)은 **Admin API 또는 기동 훅으로 자동 재실행** 가능하다. `TenantMigrationRunner` 는 `Flyway.migrate()` 의 `baselineOnMigrate` / `outOfOrder` / `ignoreMigrationPatterns("*:missing")` / `repair()` 옵션을 이미 적용하므로 **재실행이 안전**하다. 1개 테넌트 실패는 격리되어 나머지 진행.

**(A) Admin API — 권장 방식**:

```bash
# 1. 전체 활성 테넌트 일괄 migrate (dryRun=true 로 먼저 확인)
curl -X POST http://<aimbase-host>:8181/api/v1/platform/tenants/migrate \
  -H "Authorization: Bearer <SUPER_ADMIN_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{"dryRun": true}'
# → {"success": true, "data": {"total": 3, "success": 3, "failed": 0, "skipped": 0,
#     "details": [{"tenantId":"dev","dbName":"aimbase_dev","status":"SUCCESS","migrationsApplied":2}, ...]}}

# 2. 실제 적용 (body 생략 시 활성 테넌트 전체)
curl -X POST http://<aimbase-host>:8181/api/v1/platform/tenants/migrate \
  -H "Authorization: Bearer <SUPER_ADMIN_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{}'

# 3. 특정 테넌트만 migrate
curl -X POST http://<aimbase-host>:8181/api/v1/platform/tenants/migrate \
  -H "Authorization: Bearer <SUPER_ADMIN_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{"tenantIds": ["dev","prod-a"]}'

# 4. 단일 테넌트 현황 조회 (적용 버전 + 대기 버전)
curl -H "Authorization: Bearer <SUPER_ADMIN_TOKEN>" \
  http://<aimbase-host>:8181/api/v1/platform/tenants/dev/migrations
# → {"success": true, "data": {"tenantId":"dev","dbName":"aimbase_dev",
#     "currentVersion":"58","applied":[...], "pendingVersions":[]}}
```

**(B) 기동 시점 자동 훅 — opt-in**:

`application.yml` 또는 환경변수로 켠다. 기본값 `false`.

```yaml
platform:
  tenant:
    migration:
      auto-migrate-on-startup: true   # 또는 TENANT_AUTO_MIGRATE_ON_STARTUP=true
```

켜면 `ApplicationReadyEvent` 시 활성 테넌트 전체에 migrate 수행 후 로그 출력:
```
CR-066 startup auto-migrate done — total=3, success=3, failed=0, skipped=0
```

실패가 있어도 기동은 계속 진행됨 (실패 격리). 실패한 테넌트는 Admin API 로 재시도한다.

**(C) 레거시 수동 절차 (Admin API 불가 시 폴백)**:

기존 수동 절차(테넌트별 `psql -f V__.sql` + `flyway_schema_history` INSERT 스크립트 루프)는 여전히 유효하다. 단 **CR-066 의 Admin API 가 주(主) 수단**이고, 수동은 긴급 상황(BE 기동 불가 등) 시 폴백으로만 사용한다.

<details>
<summary>레거시 수동 스크립트 (접기)</summary>

```bash
# 각 활성 테넌트 DB 목록 (master 에서 조회)
psql -U platform -h <master-host> -p 5432 aimbase_master \
  -tAc "SELECT id, db_name FROM tenants WHERE status='active';"

# 각 테넌트 DB 에 V__ 적용 (WHERE NOT EXISTS 가드 필수 — flyway_schema_history 유니크 제약 없음)
for TENANT_DB in aimbase_tenant_dev aimbase_tenant_<other>; do
  psql -U platform -h <tenant-host> -p 5432 "$TENANT_DB" \
    < backend/platform-core/src/main/resources/db/migration/tenant/V58__cr061_chat_attachments.sql
  psql -U platform -h <tenant-host> -p 5432 "$TENANT_DB" -c "
    INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
    SELECT COALESCE(MAX(installed_rank),0)+1, '58', 'cr061 chat attachments', 'SQL',
           'V58__cr061_chat_attachments.sql', 0, 'ops-deploy', 0, true
    FROM flyway_schema_history
    WHERE NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version='58');"
done
```

</details>

> 신규 온보딩하는 테넌트에는 `TenantOnboardingService` 가 자동으로 최신까지 migrate 하므로 별도 조치 불필요.

**관리자 수정 절차 (psql 직접)**:
```bash
psql -U platform -h localhost -p 5432 aimbase_master
# 전역 허용 Origin 추가 (CSV 교체)
UPDATE global_config SET config_value='https://oms.company.com,https://rescue.company.com',
    updated_by='ops', updated_at=NOW()
  WHERE config_key='widget.allowed-origins';
```
> `PlatformSettingsService` 캐시가 최대 5분 유지되므로 즉시 반영이 필요하면 Runtime Settings UI 에서 "캐시 비우기" 를 실행하거나 서버 재시작.

**등록 체크리스트 (신규 소비앱 온보딩)**:
- [ ] 소비앱 origin 을 `widget.allowed-origins` 에 추가
- [ ] 소비앱 BFF 가 보관할 API Key 를 § 2-4 절차로 발급
- [ ] 소비앱 BFF 가 `/api/v1/sessions/issue-widget-token` 호출 테스트 → JWT 수신 확인
- [ ] 브라우저에서 `Origin` 헤더가 whitelist 에 있는지 확인 (서버 로그 `Widget token denied — origin '...' not in whitelist` 검색으로 확인)

**공통 실수**:
- CORS 가 안 된다고 `allowed-origins` 에 `*` 를 넣으면 동작하지 않는다 — 목록에 있는 구체 origin 문자열과 정확히 일치해야 한다 (프로토콜 + 도메인 + 포트)
- `scopes` 를 전부 제거하면 모든 발급이 400. 최소 `chat:stream` 은 남긴다
- `widget.token-max-ttl-seconds` 를 1시간 이상으로 늘리지 않는다. 브라우저 유출 시 피해 시간을 제한하는 핵심 안전장치

**로그/감사**:
- `widget.*` 설정 변경은 `audit_logs` 에 `platform_setting_change` 이벤트로 기록
- 위젯 토큰 발급 성공/실패는 `WidgetTokenController` 로거 경유 (origin, scope 교집합, TTL cap 여부)

---

### 2-6. 위젯 파일 첨부 운영 [CR-061]

CR-061 은 위젯에서 업로드한 이미지/PDF 를 `chat_attachments` 테이블(테넌트 DB) + StorageService(로컬 또는 S3) 에 저장한다. 관리자는 용량 모니터링과 설정 조정, GC 상태 확인을 담당한다.

**UI 경로**: Platform > Runtime Settings → `widget.attachment.*` 카테고리
**저장소 경로**: `widget-attachments/{session_id}/{원본파일명}` — StorageService 활성 구현체(`LocalStorageService` 는 `storage.local.base-path` 아래, `S3StorageService` 는 설정 버킷)
**GC**: `AttachmentGcScheduler` 가 매 5분 최대 100건 만료 배치 삭제 (스토리지 → DB 순, 스토리지 실패해도 DB 정리 진행)

| 설정 키 | 타입 | 기본값 | 설명 |
|---------|------|--------|------|
| `widget.attachment.max-image-bytes` | int | `10485760` (10MB) | 이미지 단일 최대. 초과 시 400 FG-ATT-4002 (BIZ-099) |
| `widget.attachment.max-pdf-bytes` | int | `33554432` (32MB) | PDF 단일 최대. Anthropic document 블록 상한과 동일 (BIZ-099) |
| `widget.attachment.max-per-session` | int | `10` | 세션당 활성 첨부 상한. 초과 시 409 FG-ATT-4091 (BIZ-100) |
| `widget.attachment.ttl-seconds` | int | `86400` (24h) | 세션 TTL 과 동기화 권장. GC 가 `expires_at < now()` 기준으로 정리 (BIZ-101) |

**스토리지 사용량 모니터링 (권장)**:
```sql
-- 테넌트 DB 에서 실행
SELECT
    DATE_TRUNC('day', created_at) AS day,
    COUNT(*) AS files,
    SUM(size_bytes) / 1024 / 1024 AS total_mb,
    SUM(CASE WHEN media_type = 'application/pdf' THEN 1 ELSE 0 END) AS pdfs,
    SUM(CASE WHEN media_type LIKE 'image/%' THEN 1 ELSE 0 END) AS images
FROM chat_attachments
WHERE created_at > NOW() - INTERVAL '30 days'
GROUP BY day ORDER BY day DESC;

-- 만료 대기 건 (GC 배치가 처리할 대상)
SELECT COUNT(*), MAX(expires_at) FROM chat_attachments WHERE expires_at < NOW();
```

**GC 스케줄러 관찰**:
- 애플리케이션 로그에서 `Attachment GC — purged=X storageFailed=Y total=Z` 5분 주기로 기록
- `storageFailed > 0` 가 지속되면 StorageService 권한/네트워크 점검 필요
- Docker 재기동 후 첫 GC 는 60초 후 (`initialDelay = 60_000`)

**장애 대응**:
- **스토리지 용량 초과**: 우선 기본값을 낮춰 신규 업로드 차단 (`max-image-bytes=0` 일시 설정) → 볼륨 증설/S3 버킷 정리 → 복구. 기존 업로드 건은 TTL 로 자동 정리되므로 24h 내 자연 감소
- **Python 사이드카 다운 시 PDF 폴백 실패**: 비-Anthropic 모델로 PDF 첨부 시 `PdfTextExtractor.extract()` 가 빈 텍스트 반환(graceful) — 사용자에겐 "첨부 문서: {filename}\n(텍스트 추출 실패)" 가 보인다. 운영자는 Python 사이드카 상태를 먼저 점검
- **chat_attachments 테이블 스캔 느려짐**: `idx_chat_attachments_session`, `idx_chat_attachments_expires` 인덱스가 있으나 수백만 건 누적 시 `VACUUM ANALYZE chat_attachments` 주기적으로 실행

**배포 전 체크리스트 (CR-061 이후 업그레이드)**:
- [ ] § 2-5 의 V58 수동 마이그레이션을 모든 기존 테넌트 DB 에 적용
- [ ] Master `global_config.widget.allowed-scopes` 값이 있는 테넌트 — **수동으로 `chat:upload` 추가 필수** (폴백 기본값은 새 문자열이 되지만 DB 에 이미 값이 있으면 폴백 미적용)
- [ ] `/widget/v1/aimbase-chat.umd.global.js` 번들이 최신(24KB+)인지 확인 — Gradle `copyWidgetBundle` 태스크가 빌드 시 자동 수행
- [ ] 위젯 샘플 consumer 로 이미지 1장 / PDF 1건 업로드 → 채팅 전송 → 응답 확인 (골든 패스)

---

### 2-7. 위젯 음성 입력 STT 운영 [CR-060]

**기본값 seed** (V19 마이그레이션 — BE 재기동 시 Flyway 가 자동 적용. 기존 테넌트에 수동 적용 필요 없음, 마스터 DB 1회만 작동):

```bash
# 신규 DB면 BE 가 알아서 Flyway 실행. 기존 운영 DB에도 master 는 1개 이므로 재기동 1회로 충분.
# 수동 확인만 필요한 경우:
psql -U platform -h localhost -p 5432 -d aimbase_master -c "
SELECT config_key, config_value FROM global_config WHERE config_key LIKE 'widget.stt.%';"
```

**런타임 설정** (`global_config` — 관리자 UI 또는 psql UPDATE 로 변경):

| Key | 기본값 | 의미 | BIZ |
|-----|--------|------|-----|
| `widget.stt.max-duration-seconds` | 60 | 녹음 시간 상한 (Whisper duration 응답 기준 사후 검증) | BIZ-102 |
| `widget.stt.max-size-bytes` | 26214400 (25MB) | 업로드 크기 상한. Whisper API 절대 상한 | BIZ-103 |
| `widget.stt.allowed-mime-types` | `audio/webm,audio/mp4,audio/mpeg,audio/wav,audio/ogg` | 허용 오디오 MIME (magic number 판정 기준) | — |
| `widget.stt.rate-limit-per-minute` | 10 | 세션당 분당 호출 한도 | BIZ-104 |
| `widget.stt.default-language` | `auto` | 요청에 `language` 가 없을 때 Whisper 에 전달할 값. `auto` 면 자동 감지 | — |

**사용량 모니터링**:

```bash
# 최근 1시간 STT 호출 건수 (감사 로그 기반, 변환 텍스트 본문은 저장되지 않음)
psql -U platform -h localhost -p 5432 -d {tenant_db} -c "
SELECT
  DATE_TRUNC('minute', created_at) AS minute,
  COUNT(*) AS calls,
  SUM((detail->>'size_bytes')::bigint) AS total_bytes,
  AVG((detail->>'duration_sec')::float) AS avg_duration_sec
FROM audit_logs
WHERE action = 'stt_transcribe'
  AND created_at > NOW() - INTERVAL '1 hour'
GROUP BY 1 ORDER BY 1 DESC;"
```

```bash
# 현재 Redis rate-limit 카운터 확인 (세션별)
redis-cli -h localhost -p 6379 --scan --pattern 'stt:rate:*' | head -20
redis-cli -h localhost -p 6379 get "stt:rate:sess-abc"
```

**장애 대응**:
- **OpenAI Connection 미설정 / 키 만료**: 사용자에게 503 `STT_PROVIDER_UNAVAILABLE` 반환. 운영자는 테넌트 Connection 페이지에서 OpenAI 항목 점검
- **Whisper 5xx 지속**: 502 `STT_UPSTREAM_ERROR` 로 사용자에게 반환됨. OpenAI Status 페이지 확인 + 일시적이면 재시도 안내
- **Redis 다운**: `SttRateLimiter` 는 fail-open — rate limit 검사 통과. 로그에 `STT rate limiter Redis failure, failing open` 기록. OpenAI 호출 비용 급증 우려 있으니 Redis 복구 우선
- **특정 테넌트 남용**: `widget.stt.rate-limit-per-minute` 를 일시적으로 낮춤 (e.g., 3). 변경 즉시 5분 캐시 TTL 후 반영

**사용자 측 트러블슈팅 FAQ (소비앱 운영자가 사용자에게 전달)**:
- "마이크 권한이 필요합니다" → 브라우저 주소창의 🔒 아이콘 → "마이크" 허용. iOS Safari 는 매 세션 재허용 요구 가능 (정상)
- "HTTPS 환경에서만 사용 가능" → 위젯은 HTTPS 페이지 또는 `localhost` 에서만 동작. HTTP 페이지에 임베드 시 마이크 버튼 자동 숨김
- "음성 입력 버튼이 안 보임" → 위젯 토큰에 `chat:stt` scope 이 있는지 BFF 확인. `widget.allowed-scopes` 에 `chat:stt` 포함되어야 함
- "잠시 후 다시 시도해주세요 (분당 10회 제한)" → BIZ-104 rate limit. `widget.stt.rate-limit-per-minute` 상향 또는 사용자 대기

**배포 전 체크리스트 (CR-060 업그레이드)**:
- [ ] BE 재기동으로 V19 Flyway 적용 확인 — `SELECT * FROM flyway_schema_history_master WHERE version='19'` 에 `success=t` 로우 존재
- [ ] `global_config.widget.allowed-scopes` 에 `chat:stt` 포함 확인
- [ ] `/widget/v1/aimbase-chat.umd.global.js` 번들이 최신(33KB+)인지 확인 — Gradle `copyWidgetBundle` 태스크가 빌드 시 자동 수행
- [ ] 테넌트 Connection 에 OpenAI 등록 + `connected` 상태 확인 (위젯 STT 는 테넌트 OpenAI 키를 공유)
- [ ] 샘플 consumer HTTPS 환경에서 마이크 버튼 노출 → 녹음 5초 → 입력창 자동 삽입 확인 (골든 패스)

### 2-8. 플랫폼 공용 스킬과 실행 컨테이너 운영 [CR-147]

Claude Code 스킬 묶음(`.skill`, `.zip`)을 그대로 올려 모든 테넌트가 같이 쓰게 합니다. 테넌트 전용 스킬은 § 3-17, API 는 api-guide § 24.

**화면**: 사이드바 Super Admin 묶음의 "공용 스킬"(`/platform/skill-bundles`).

| 작업 | 방법 | 결과 |
|---|---|---|
| 올리기 | 묶음 올리기 단추, 파일 선택 | 결과 창에 판 번호와 경고. 내용이 직전 판과 같으면 새 판을 만들지 않는다 |
| 새 판 | 상세 창의 새 판 올리기 | 판 번호가 1 는다. 옛 판은 그대로 남는다 |
| 보기 | 행 선택 | 판 목록, 안내서, 파일, 올릴 때 경고 |
| 끄기 | 상세 창의 비활성으로, 확인 | 모든 테넌트에서 쓰이지 않는다. 같은 이름의 테넌트 전용이 없는 테넌트는 이 스킬을 지정한 단계가 실패한다 |
| 다시 켜기 | 활성으로, 또는 다시 올리기 | 활성으로 돌아온다 |

같은 이름을 테넌트가 올리면 그 테넌트에서는 테넌트 전용이 먼저 쓰입니다(BIZ-120). 올릴 때 경고(안내서가 가리키는 파일이 없음, 폴더 이름과 스킬 이름이 다름, 실행 컨테이너가 돌리지 못하는 스크립트)는 거부가 아니므로 묶음 작성자에게 알려 고칩니다.

**런타임 설정**: 사이드바 Super Admin 묶음 "런타임 설정" 의 Skills 카드.

| 키 | 기본값 | 뜻 |
|---|---|---|
| skills.bundle-max-bytes | 20971520 | zip 크기와 푼 합계 상한 |
| skills.bundle-max-files | 500 | 파일 수 상한 |
| skills.file-max-bytes | 10485760 | 파일 하나 상한 |
| skills.description-max-chars | 1024 | SKILL.md 앞머리 description 글자 수 |
| skills.ignored-entries | `__MACOSX/,.DS_Store` | 올릴 때 제외하는 항목 |
| skills.runnable-extensions | `.py,.js,.mjs,.sh` | 올릴 때 scripts 폴더 경고 기준 |
| skills.read-max-bytes | 262144 | skill_read 한 번에 읽는 양 |
| skills.inline-max-bytes | 262144 | 단계 지시문에 붙이는 합계 |
| skills.script-timeout-seconds | 120 | skill_run 기본 시간 |
| skills.script-timeout-max-seconds | 600 | skill_run 최대 시간 |
| skills.script-output-max-bytes | 65536 | stdout, stderr 각각 |

**실행 컨테이너(skill-sandbox)**: 스킬 스크립트(skill_run)만 돌리는 컨테이너입니다. 바깥 인터넷이 없는 내부 망(`skill-sandbox-net`)에만 붙고 비밀값을 받지 않습니다(BIZ-122). api 만 그 망에 같이 붙습니다.

처음 올릴 때 순서:

1. 서버 `.env` 에 열쇠를 넣는다. 비어 있으면 컨테이너가 기동을 거부하고 `./deploy.sh sandbox` 도 멈춘다.
   ```bash
   echo "SKILL_SANDBOX_API_KEY=$(openssl rand -hex 32)" >> <서버 배포 경로>/.env
   ```
2. `./deploy.sh sandbox` 로 실행 컨테이너를 만든다.
3. `./deploy.sh be` 로 api 를 다시 만든다. 이때 api 가 실행 컨테이너 망에 붙고 열쇠를 읽는다. 스킬 묶음 테이블 마이그레이션(Master, Tenant)도 이때 적용된다.
4. `./deploy.sh fe` 로 화면을 올린다.
5. CLI 연결을 쓰면 `./deploy.sh agents` 로 러너를 올린다. 옛 러너는 단계의 스킬 지정을 Aimbase 로 보내지 못한다.

우진비드 AWS 서버(`/opt/wjbid/aimbase`) 순서 [CR-151]: 나중에 생길 AXOPM AWS 와 구분해 배포 대상 이름은 `wjbid` 로 시작합니다. compose 는 저장소의 `docker-compose.wjbid.yml` 이 정본이고 배포할 때 서버 파일을 바꿉니다. 비밀값은 서버의 `api.env`, `rag.env`, `agent.env`, `sandbox.env` 에 있습니다. AWS 에는 관리 화면이 없어 스킬 묶음은 API(api-guide § 24)로 올립니다.

1. 서버 `sandbox.env` 에 열쇠를 넣는다. api 와 실행 컨테이너가 이 한 줄을 같이 읽고, 실행 컨테이너에는 `api.env` 를 붙이지 않는다. 없으면 `wjbid-sandbox` 와 `wjbid-be` 가 멈춘다.
   ```bash
   echo "SKILL_SANDBOX_API_KEY=$(openssl rand -hex 32)" >> /opt/wjbid/aimbase/sandbox.env && chmod 600 /opt/wjbid/aimbase/sandbox.env
   ```
2. `WJBID_COMMIT=<main 커밋> ./deploy.sh wjbid` 로 실행 컨테이너, api, 러너를 이 순서로 올린다. 하나씩은 `wjbid-sandbox`, `wjbid-be`, `wjbid-agent`. `origin/main` 에 없는 커밋은 거절하고, 그 커밋으로 체크아웃한 별도 worktree(`~/.cache/aimbase-wjbid-build`)에서 빌드한다(배포 구조는 § 2-23). 서비스별 커밋은 서버 `deploy-backup/deployed.log` 에 남는다(브랜치 규칙은 [Aimbase 개발 인계서](../인계/Aimbase_개발_인계서.md) § 5).
3. 스크립트가 이미지를 만들기 전에 그 서비스 컨테이너가 쓰는 이미지를 `pre-<서비스>-<시각>` 태그로 남기고 되돌리는 명령을 출력한다. 그 서비스의 옛 태그는 `PRE_IMAGE_KEEP` 개(기본 1, 바로 앞 이미지)만 남기고 지운다(CR-201, CR-242, § 2-10 되돌리기). 이미지는 도커 디스크 여유를 보고 만든다(§ 2-23 디스크 확인). 바꾸기 전 compose 는 서버 `deploy-backup/` 에 남는다.

스크립트가 쓸 패키지 추가: 운영 망에서 스크립트가 패키지를 내려받을 수 없으므로 이미지에 미리 넣습니다. `skill-sandbox/Dockerfile` 의 `pip install`(Python), `npm install -g`(Node), `apt-get install`(시스템) 줄에 추가하고 `./deploy.sh sandbox` 로 다시 만듭니다. 지금 들어 있는 것은 그 파일이 정본입니다.

| 증상 | 확인 |
|---|---|
| skill_run 이 "실행 컨테이너에 닿지 못했습니다" 로 실패 | `docker compose ps skill-sandbox` 가 healthy 인지, api 를 sandbox 이후에 다시 만들었는지 |
| skill_run 이 "실행 컨테이너가 거부했습니다(401)" 로 실패 | api 와 실행 컨테이너가 같은 `.env` 열쇠를 읽는지. 열쇠를 바꿨으면 둘 다 다시 만든다 |
| skill_run 이 "BIZ-122: 실행 컨테이너 주소나 열쇠가 설정되지 않았습니다" | api 가 `.env` 의 열쇠를 읽지 못했다. `.env` 를 고친 뒤 `./deploy.sh be` |
| 스크립트가 모듈을 못 찾음 | 위 패키지 추가 절차 |
| 스크립트가 시간 초과 | `skills.script-timeout-seconds` 상향, 또는 모델이 timeout_seconds 를 주게 안내서를 고친다 |

**배포 전 체크리스트**:
- [ ] 서버 `.env` 에 `SKILL_SANDBOX_API_KEY` 가 있다
- [ ] sandbox, be, fe(, agents) 순서로 올렸다
- [ ] 공용 스킬 화면에서 묶음 하나를 올리고 상세가 열린다
- [ ] 스킬을 지정한 AGENT_CALL 단계 하나를 돌려 실행 내역의 단계 시작 이벤트에 스킬과 판이 남는다

### 2-9. 운영 서버 비밀값 [CR-155]

운영 서버의 키와 서명값은 서버 환경 파일에만 둡니다. 저장소 파일(compose, .env 견본, 문서)에 원문을 적지 않습니다. 운영 compose(`docker-compose.prod.yml`)는 실행기 키에 기본값이 없어, 서버 `.env` 에 값이 없으면 `docker compose` 가 멈춥니다.

| 값 | 옛 서버 `/home/therecommerce/aimbase` | 우진비드 AWS `/opt/wjbid/aimbase` | 짝이 되는 곳 |
|---|---|---|---|
| 로그인 서명키 `JWT_SECRET` | `.env` | `api.env`, `rag.env` | api 와 rag-pipeline 이 같은 값을 읽는다 |
| 실행기 호출 키 `RUNNER_API_KEY` | `.env` | `agent.env` 의 `AIMBASE_RUNNER_API_KEY` | 그 서버 테넌트의 CLI 연결 `config.runner_api_key` |
| 실행기 키 `SERVER_MCP_API_KEY`(입찰), `AXOPM_SERVER_MCP_API_KEY`, `WORKMAP_SERVER_MCP_API_KEY`, `WES_SERVER_MCP_API_KEY`, `LEXFLOW_SERVER_MCP_API_KEY`, `BP_OFFICE_SERVER_MCP_API_KEY` | `.env` | `agent.env` 의 `AIMBASE_RUNNER_SERVER_MCP_API_KEY` 와 `AGENT_API_KEY`(같은 값) | master `api_keys` 의 그 실행기 테넌트 키 행. 실행기는 이 키 하나로 서버 MCP 에 붙고 스스로 등록한다(CR-156) |

**바꾸는 순서** (키가 새었거나 담당자가 바뀌었을 때):
1. 서버 환경 파일을 `deploy-backup/` 에 복사해 둔다
2. 새 값을 서버에서 만든다. 화면과 기록에 찍지 않는다. 서명키와 실행기 호출 키는 `openssl rand -hex 32`, 시스템 API 키는 `plat-` 뒤에 16진수 32자리
3. 시스템 API 키는 옛 행과 같은 테넌트, 범위로 새 행을 넣는다. 옛 행은 아직 끄지 않는다
4. 실행기 호출 키를 바꾸면 그 서버 테넌트의 CLI 연결 `config.runner_api_key` 를 모두 같은 값으로 바꾼다
5. api, rag-pipeline, 실행기를 다시 만든다(`docker compose up -d --force-recreate <서비스>`). 서명키를 바꾸면 관리자 화면과 위젯 로그인이 한 번 풀린다
6. 실행기가 다시 등록되고 CLI 작업이 앱 도구 서버에 붙는 것을 본 뒤 옛 키 행을 끈다(`is_active=false`)

소비앱과 실행기가 API 키 하나를 같이 쓰면 한쪽만 바꿀 수 없습니다. 실행기 키는 실행기 전용으로 발급합니다.

실행기 키는 그 실행기 테넌트의 키여야 합니다. 다른 테넌트 키를 쓰면 실행기가 그 테넌트에 등록되고, CLI 가 부르는 Aimbase 도구도 그 테넌트 자료를 봅니다. 실행기는 api 보다 먼저 떠도 1분 안에 다시 등록합니다(CR-156). 등록이 안 되면 실행기 기록의 `Aimbase registration failed` 줄에서 응답 코드를 봅니다. 403 이면 키가 꺼졌거나 그 서버 master 에 없는 것입니다.

**테넌트 실행기를 새로 붙일 때** (CR-158):
1. 그 테넌트에 실행기 전용 시스템 API 키를 발급한다(`POST /api/v1/platform/api-keys`). 소비앱 키와 나눈다. 값은 서버 `.env` 의 `<테넌트>_SERVER_MCP_API_KEY` 에만 둔다
2. 운영 compose 에 `aimbase-agent-<테넌트>` 서비스를 더한다. 이름(`AGENT_NAME`), 테넌트(`AGENT_TENANT_ID`), 포트만 바꾸고, `.env.prod.template` 에 키 이름을, `deploy.sh` 의 `AGENT_SERVICES` 에 서비스 이름을 더한다
3. master `global_config` 의 `llm.anthropic-cli.enabled-tenants` 에 그 테넌트를 더한다(`*` 이면 그대로). CLI 연결 시험과 연결을 고르지 않은 채팅이 이 목록을 본다
4. 그 테넌트에 CLI 연결을 만든다(`adapter=anthropic-cli`, `config.agent_name` 은 실행기 이름, `config.runner_api_key` 는 `RUNNER_API_KEY` 와 같은 값)
5. 그 서비스만 올린다(`docker compose build <서비스>` 뒤 `docker compose up -d --no-deps <서비스>`). `./deploy.sh agents` 는 다른 실행기와 api 까지 다시 만든다

**실행기에 Codex CLI 계정을 붙일 때** (CR-210):
1. 실행기 이미지에 Codex CLI 가 들어 있는지 본다(`docker exec <실행기 컨테이너> codex --version`). 판은 이미지의 `CODEX_VERSION` 으로 고정이다
2. 실행기 서비스에 Codex 계정 볼륨(`/home/appuser/.codex-accounts`)이 달려 있어야 로그인이 재기동 뒤에도 남는다
3. 사람이 한 번 로그인한다: `docker exec -it <실행기 컨테이너> env CODEX_HOME=/home/appuser/.codex-accounts/<계정> codex login --device-auth` 를 치고, 나온 주소를 브라우저로 열어 ChatGPT 계정으로 들어간 뒤 코드를 넣는다
4. 그 테넌트에 Codex CLI 연결을 만든다(`adapter=codex-cli`, `config.agent_name` 은 실행기 이름, `config.config_dir` 은 3 의 계정 폴더, `config.runner_api_key` 는 Claude CLI 연결과 같은 값). API 키는 넣지 않는다
5. 워크플로우 단계의 `connection_id` 를 그 연결로 바꾼다. 재기동은 필요 없다

- Codex 는 실행기 안에서 읽기 전용으로 돌고 셸, 웹 검색, 파일 쓰기가 꺼져 있다. 도구는 연결의 `exposed_tools` 안의 서버 MCP 도구만 쓴다. 워크플로우 `LLM_CALL` 단계는 도구 없이 돈다(CR-212)
- 실행기 설정: `AIMBASE_RUNNER_CODEX_BINARY`(기본 `codex`), `AIMBASE_RUNNER_CODEX_MAX_PROCESSES`(동시 Codex 프로세스 상한, 기본 0 은 상한 없음), `AIMBASE_RUNNER_CODEX_DISABLED_FEATURES`(끌 기능 목록, 비우면 기본 목록). 턴 시한은 Claude 와 같은 `AIMBASE_RUNNER_TURN_TIMEOUT_SECONDS` 다
- 구독 사용 한도에 걸리면 실행 결과가 failed, `error.kind = USAGE_LIMIT` 이고 실행기 기록에 Codex 원문이 남는다. 한도가 풀리는 시각은 `error.resetsAt`(UTC)에 실린다. 실행기가 Codex 문구의 시각을 실행기 시간대로 읽은 것이고, 지금 59 와 우진비드 실행기는 모두 UTC 다. 문구에 시각이 없으면 칸이 없다 [CR-219]. 로그인이 풀렸으면 3 을 다시 한다

### 2-10. 운영 3PL 서버의 회사용 Aimbase [CR-162]

운영 3PL 서버 chaws(3.39.94.112)의 `/home/ubuntu/aimbase` 에 회사용 Aimbase 가 있습니다. 같은 서버에 운영 3PL 컨테이너가 돌아, DB 와 Redis 는 운영 3PL 것(`bp-postgres`, `bp-redis`)과 나누고 모든 컨테이너에 메모리 한도를 둡니다. compose 정본은 저장소 `docker-compose.chaws.yml` 이고 서버에서 고치지 않습니다. 스킬 실행 컨테이너는 쓰는 곳이 없어 두지 않습니다. 문서 검색 서버(rag-pipeline)는 CR-240 부터 둡니다(아래 「문서 검색 서버」).

| 컨테이너 | 메모리 한도 | 닿는 곳 |
|---|---|---|
| db (pgvector pg16) | 1GB | compose 망 안에서만. master `aimbase_master` 와 테넌트 DB 가 여기 있다 |
| redis | 256MB(`maxmemory 192mb`, TTL 있는 키부터 비움) | compose 망 안에서만 |
| api | 2GB | 서버 `127.0.0.1:8280`(맥에서 SSH 터널), 외부 망 `aimbase-apps` 의 `http://aimbase-api:8080` |
| rag-pipeline(문서 검색 서버, CR-240) | 4GB(코어 4개) | compose 망 안에서만. api 가 `http://rag-pipeline:8000` 으로 부른다 |
| aimbase-agent(실행기 `cli-runner-bp-wms`, CLI 동시 3개) | 1.5GB | compose 망 안에서만 |
| aimbase-agent-wes-cs(실행기 `cli-runner-bp-wes-cs`, 테넌트 `bp_wes`, CLI 프로세스 실행기 전체 2개) | 1.5GB | compose 망 안에서만. 운영 3PL DB 는 망 `bp-infra_default` 로 `wes_cs_ai` 계정만 읽는다(CR-173) |

**관리 API 부르기**: `ssh -L 8280:127.0.0.1:8280 chaws` 를 열어 두고 맥에서 `http://localhost:8280/api/v1` 을 부릅니다. 보안 그룹은 열지 않고 관리자 화면도 두지 않습니다.

**소비앱 붙이기**: 같은 서버의 소비앱 컨테이너는 외부 망 `aimbase-apps` 에 합류해 `http://aimbase-api:8080` 을 부릅니다. 테넌트마다 소비앱 키를 따로 발급해 서버 `secrets/` 에 둡니다. bp-wms(테넌트 `bp_wms`, 키 `secrets/bp-wms-api-key`)와 bp-wes(테넌트 `bp_wes`, 키 `secrets/bp-wes-api-key`, 아래 「bp-wes CS 실행기」)입니다.

**비밀값**: `db.env`(DB 계정), `api.env`(DB 계정, `JWT_SECRET`), `agent.env`(실행기 호출 키 `AIMBASE_RUNNER_API_KEY`, 실행기 키 `AIMBASE_RUNNER_SERVER_MCP_API_KEY` 와 `AGENT_API_KEY`), `secrets/`(관리자 비밀번호, 소비앱 키). `./deploy.sh chaws-init` 이 처음 한 번 만들고 있는 파일은 덮지 않습니다. 짝이 되는 곳과 바꾸는 순서는 § 2-9 와 같습니다.

**처음 세우기** (맥의 저장소 루트에서. `bootstrap <단계>` 는 `ssh chaws 'cd /home/ubuntu/aimbase && bash build/chaws-bootstrap.sh <단계>'`):
1. `./deploy.sh chaws-init`: 서버 폴더, 비밀값 파일, 망 `aimbase-apps`
2. `CHAWS_COMMIT=<커밋> ./deploy.sh chaws-be`: db, redis, api 를 올리고 `chaws-bootstrap.sh` 를 서버 `build/` 에 둔다
3. `bootstrap admin`: 플랫폼 관리자(비밀번호는 `secrets/admin-password`), master `global_config` 의 CLI 허용 테넌트에 `bp_wms`
4. `bootstrap tenant`: 테넌트 `bp_wms`, 실행기 전용 키(`agent.env` 에 덧붙임), 소비앱 키(`secrets/bp-wms-api-key`)
5. `CHAWS_COMMIT=<커밋> ./deploy.sh chaws-agent`: 실행기. 실행기 기록에 `Agent registered successfully: name=cli-runner-bp-wms` 가 나오면 된 것
6. 계정 1년 토큰(아래)
7. `bootstrap connections`: 1년 토큰을 넣은 계정(실행기의 `claude-accounts` 아래 토큰 파일 `oauth-token.json` 이 있는 폴더)마다 CLI 커넥션(`cli-runner-bp-wms-<계정>`, `config_dir` 만 다름)과 묶음 `cli-runner-bp-wms-rr`(`ROUND_ROBIN`). 목록을 손으로 줄 때는 `ACCOUNTS="work01 work02"`
8. `bootstrap workflow < <워크플로우 JSON>`: 등록하거나 고친다. 단계 `opinion`, `compose` 의 커넥션은 `cli-runner-bp-wms-work01`
   - 연결 안내문(`system_prompt_override`)을 쓰는 기능은 `bootstrap prompt <대상> <묶음> < <안내문 파일>` 로 묶음의 커넥션마다 안내문만 바꾼다(bp-wms 재배치 계획 `prompt wms cli-runner-bp-wms-relocation-plan-rr`). 다른 설정은 그대로 둔다
9. `bootstrap smoke`: bp-wms 가 부르는 길(망 `aimbase-apps`, 소비앱 키)로 워크플로우를 한 번 돌려 상태와 결과를 찍는다

`bootstrap` 은 이미 된 일을 건너뛰어 다시 돌려도 됩니다. 응답 본문에 키가 섞여 있어 오류일 때도 `message` 만 찍습니다.

**계정 1년 토큰** (CR-196, 처음 한 번, 계정마다. 사람이 칩니다): 실행기는 계정 폴더의 1년 토큰(`claude setup-token`)으로만 CLI 를 띄웁니다. `/login` 인증은 8시간마다 갱신해야 해서 계정 하나를 CLI 여럿이 같이 쓰면 갱신이 어긋나 끊깁니다. 토큰이 없는 계정은 요청이 `cli_account_token_missing:<계정 폴더>`, 기한이 지난 계정은 `cli_account_token_expired:<계정 폴더>:expires_at=<시각>` 으로 실패합니다.
```bash
ssh -t chaws 'cd /home/ubuntu/aimbase && bash build/chaws-bootstrap.sh token wms work01'
```
실행기 컨테이너 안에서 `claude setup-token` 이 뜹니다. 찍힌 주소를 맥 브라우저에서 그 계정으로 승인하고 코드를 붙여 넣으면 `sk-ant-oat01-` 로 시작하는 값이 찍힙니다. 이어 묻는 칸에 그 값을 붙여 넣으면(화면에 보이지 않음) 계정 폴더의 `oauth-token.json` 에 넣은 시각, 기한(1년)과 함께 적고, 실행기와 같은 인증으로 짧은 질문 하나를 던져 확인합니다. 값은 그 파일 말고는 남지 않습니다. 실행기는 다시 올리지 않습니다. 다음에 띄우는 CLI 부터 그 토큰을 씁니다.

- 둘째 인자는 대상(`wms`, `wes-cs`, `wes-assist`, `3plgw`)이나 실행기 compose 서비스 이름(59 의 `aimbase-agent-axopm` 등)입니다. 셋째 인자가 계정 폴더 이름입니다
- 로그인 파일(`.credentials.json`)에 CR-194 단계로 넣은 1년 토큰이 있으면 다시 받지 않고 토큰 파일로 옮길지 묻습니다. 로그인 파일은 고치지 않습니다
- 이 단계가 쓰는 `build/cli-token.py` 는 chaws 는 `./deploy.sh chaws-bootstrap`, 59 는 `./deploy.sh be` 가 `chaws-bootstrap.sh` 와 같이 올립니다
- CR-196 실행기로 올리기 전에 그 실행기가 쓰는 계정마다 토큰을 먼저 넣습니다. 새 실행기는 토큰이 없는 계정을 바로 막습니다
- 기한이 다가오면 같은 명령으로 새 값을 넣습니다. 플랫폼 메뉴 「실행기 계정 토큰」(§ 2-22)에서도 넣을 수 있습니다

**계정 늘리기**: 새 계정(예: `work04`)은 `token` 단계로 토큰을 넣고(폴더가 없으면 만듭니다) `bootstrap connections` 를 한 번 돌립니다. 커넥션을 더하고 묶음 구성원을 토큰을 넣은 계정으로 맞춥니다. api 와 실행기는 계정 폴더의 부모를 통째로 붙여 두어 다시 만들지 않습니다. 실행기의 동시 CLI 는 계정 수와 상관없이 3개입니다.
```bash
ssh -t chaws 'cd /home/ubuntu/aimbase && bash build/chaws-bootstrap.sh token wms work04'
```

**고치기**: `./deploy.sh chaws-be` 는 api 만, `./deploy.sh chaws-agent` 는 실행기만 다시 만듭니다(`--no-deps`). 올릴 커밋은 `CHAWS_COMMIT` 으로 주며, `origin/main` 에 병합된 커밋만 허용합니다(브랜치 규칙은 [Aimbase 개발 인계서](../인계/Aimbase_개발_인계서.md) § 5). 맥 작업 폴더에는 다른 창의 덜 된 변경이 섞여 있어, 그 커밋만 받은 별도 worktree(`~/.cache/aimbase-chaws-build`)에서 jar 를 빌드하고(배포 구조는 § 2-23) Dockerfile, compose, 설치 스크립트도 거기서 보냅니다. 무엇이 도는지는 서버 `deploy-backup/deployed.log` 에 서비스별 커밋으로 남습니다. db, redis 와 운영 3PL 컨테이너는 다시 만들지 않습니다. 운영 3PL 의 자동 배포는 자기 서비스만 다시 만들고 꼬리표 없는 이미지만 지워 Aimbase 와 겹치지 않습니다.

**되돌리기**: 배포는 이미지를 만들기 전에 그 서비스 컨테이너가 쓰는 이미지에 `pre-<서비스>-<시각>` 꼬리표를 붙이고 되돌리는 명령을 찍습니다(`docker tag aimbase-api:pre-api-<시각> aimbase-api:latest && docker compose up -d --no-deps --force-recreate api`). 실행기 둘(`aimbase-agent`, `aimbase-agent-3plgw`)은 이미지 이름 `aimbase-aimbase-agent` 를 같이 쓰므로, 한쪽을 이렇게 되돌리면 다른 쪽도 다음에 컨테이너를 다시 만들 때 그 이미지로 뜹니다. 앞 compose 는 `deploy-backup/docker-compose.yml.<시각>` 에 있습니다.

**되돌리기 이미지 정리**(CR-201, CR-242): 서비스마다 바로 앞 이미지 하나(`PRE_IMAGE_KEEP`, 기본 1)만 남깁니다. 새 꼬리표를 붙일 때 그 서비스의 옛 꼬리표를 지워, 이미지를 만드는 동안 옛 사본이 디스크를 차지하지 않습니다. 지금 컨테이너가 정상(healthy, healthcheck 가 없으면 running)이 아니면 앞 배포가 실패한 채로 보고 새 꼬리표를 붙이지 않고 옛 것을 그대로 둡니다. 같은 이미지 이름을 latest 로 쓰는 다른 서비스가 있으면 그 서비스 이름으로도 꼬리표를 붙여 둡니다. containerd 이미지 저장소는 꼬리표가 모두 떨어진 이미지를 목록에서 바로 지워, 그대로 두면 그 서비스의 되돌릴 이미지가 없어집니다. CR-201 형식(`pre-<시각>`) 꼬리표는 옛 사본으로 함께 셉니다. 컨테이너(멈춘 것 포함)가 쓰는 이미지, `pre-cr146-20261012` 처럼 형식이 다른 꼬리표, 다른 이미지, 볼륨은 건드리지 않습니다. 할 일만 보려면 맥 레포 폴더에서 `ssh <서버> 'bash -s -- --dry-run 1 <서버 폴더> <서비스> <compose 의 image> <시각>' < scripts/keep-pre-image.sh` 를 칩니다.

**로그 상한**(CR-242): compose 의 컨테이너 10개 모두 로그를 json-file 한 파일 50MB, 3개까지 둡니다(같은 서버 운영 3PL 인프라 CR-INFRA-014 와 같은 값). 컨테이너마다 150MB 를 넘는 오래된 줄은 지워지므로 오래된 기록은 `docker compose logs` 로 볼 수 없습니다. compose 만 바꾼 때는 `CHAWS_COMMIT=<main 커밋> ./deploy.sh chaws-compose` 로 설정이 바뀐 컨테이너만 다시 만듭니다(db, redis 포함, 이미지는 만들지 않음). rag-pipeline 도 같이 다시 만들어지면 api 가 모델을 싣는 검색 서버에 처음에는 붙지 못하지만, 검색 서버가 healthy 가 된 뒤 60초 안에 스스로 다시 붙습니다(api 기록 「Reconnected to RAG Pipeline MCP Server」, CR-243).

**점검**: 한도 대비 쓰는 양은 `docker stats --no-stream $(docker compose ps -q)`. 실행기가 안 붙으면 § 2-9 의 `Aimbase registration failed` 줄을 봅니다. CLI 가 `Not logged in` 으로 실패하면 그 커넥션의 계정 폴더에 로그인이 없는 것입니다.

#### bp-wes CS 실행기 [CR-173]

bp-wes 의 CS 초안과 CS 상세 AI 대화(위젯)는 실행기 `aimbase-agent-wes-cs` 로 갑니다. 59 의 같은 이름 실행기와 같게 개인정보 칸을 뺀 읽기 계정 `wes_cs_ai` 만 쥐고, 계정 폴더와 작업 폴더를 `claude-accounts-wes-cs`, `workspace-wes-cs` 로 나눕니다. `aimbase-agent` 의 폴더에는 지난 대화와 산출물에 `claude_ro` 접속값과 조회 결과가 남아 있기 때문입니다. 이미지 이름도 `aimbase-aimbase-agent-wes-cs` 로 따로 두어 한쪽을 올려도 다른 쪽이 바뀌지 않습니다. `./deploy.sh chaws` 묶음에는 들지 않습니다.

| 비밀값 파일 | 내용 | 만드는 것 |
|---|---|---|
| `agent-wes-cs.env` | 실행기 호출 키, `bp_wes` 실행기 전용 키(`AIMBASE_RUNNER_SERVER_MCP_API_KEY`, `AGENT_API_KEY`) | `bootstrap tenant wes-cs` |
| `agent-wes-cs-db.env` | `PGPASSWORD`(운영 3PL DB 의 `wes_cs_ai`) | 사람. 계정은 bp-wes 의 `docs/자산/CR-WES-332_wes_cs_ai_계정.sql` 로 만든다 |
| `secrets/bp-wes-api-key` | bp-wes 가 부르는 소비앱 키. bp-wes 의 `AIMBASE_API_KEY` 로 준다 | `bootstrap tenant wes-cs` |

**세우기** (`bootstrap <단계> wes-cs` 는 `ssh chaws 'cd /home/ubuntu/aimbase && bash build/chaws-bootstrap.sh <단계> wes-cs'`):
1. `./deploy.sh chaws-init`: `claude-accounts-wes-cs/work01`, `work02`, `workspace-wes-cs` 를 만든다. 있는 파일과 폴더는 그대로 둔다
2. `CHAWS_COMMIT=<커밋> ./deploy.sh chaws-bootstrap`: 설치 스크립트만 서버 `build/` 에 둔다. api 를 다시 만들지 않는다
3. `bootstrap admin wes-cs`: CLI 허용 테넌트에 `bp_wes` 를 더한다(`bp_wms,bp_wes`). api 는 이 값을 5분까지 묵혀 읽는다
4. `bootstrap tenant wes-cs`: 테넌트 `bp_wes` 와 DB, `agent-wes-cs.env`, `secrets/bp-wes-api-key`
5. `agent-wes-cs-db.env` 에 `PGPASSWORD=<wes_cs_ai 비밀번호>` 를 둔다. 없으면 실행기는 뜨지만 CS 조회가 DB 에 붙지 못한다
6. `CHAWS_COMMIT=<커밋> ./deploy.sh chaws-agent-wes-cs`: 실행기 기록에 `Agent registered successfully: name=cli-runner-bp-wes-cs` 가 나오면 된 것
7. 계정 1년 토큰 `work01`, `work02`(위와 같은 방법, 대상만 `wes-cs`)
8. `bootstrap connections wes-cs`: 계정마다 `cli-runner-bp-wes-cs-<계정>`, 묶음 `cli-runner-bp-wes-cs-rr`, 위젯 연결 `cli-runner-bp-wes-cs-001`(계정 `WIDGET_ACCOUNT`, 기본 `work01`). 설정은 59 와 같게 `tool_mode=NATIVE`, 도구 `bash`, `get_current_time`

**작업 폴더 경로 [CR-187]**: api 와 CS 실행기가 `workspace-wes-cs` 를 같은 컨테이너 경로 `/data/workspace-wes-cs` 로 붙이고, api 환경설정 `AIMBASE_WORKSPACE_RUNNER_BASES=cli-runner-bp-wes-cs=/data/workspace-wes-cs` 로 연결 설정 `agent_name` 이 `cli-runner-bp-wes-cs` 인 대화의 작업 폴더를 그 아래 `chat/{테넌트}/{세션}` 에 잡습니다(CR-217 전에 시작한 대화는 `chat/{세션}` 그대로). 경로가 다르면 실행기 기록에 `workingDirectory ... is not a directory, using default cwd` 가 남고, 실행기가 만든 파일이 대화 파일 카드로 올라오지 않습니다. 실행기를 더 나눌 때도 같게 하고 `실행기 이름=폴더` 를 쉼표로 더합니다. 그 폴더는 허용 폴더에 저절로 들어갑니다. 59 와 chaws 의 compose 에 들어 있습니다. 실행기 연결 대화에는 서버가 질문마다 프롬프트 틀 `widget.artifact-out`(파일은 `./out/` 에)을 붙이므로, 연결 시스템 프롬프트에 같은 규약을 따로 적지 않아도 됩니다(§ 2-21 프롬프트 틀).
9. `bootstrap smoke wes-cs`: 실행기의 DB 계정이 `wes_cs_ai` 인지 보고, bp-wes 가 부르는 길(망 `aimbase-apps`, 소비앱 키, 묶음, `stream=false`)로 CLI 에게 `select current_user` 를 시켜 응답을 찍는다

```bash
ssh -t chaws 'cd /home/ubuntu/aimbase && bash build/chaws-bootstrap.sh token wes-cs work01'
```

**프로세스 상한** (CR-173 14절): CS 실행기는 Claude 프로세스를 실행기 전체에서 2개까지만 띄웁니다(`AIMBASE_RUNNER_MAX_PROCESSES: "2"`, compose 에 있음). 하나가 170MB 에서 300MB 라 java 와 합쳐 메모리 한도 1.5GB 안에 둡니다. 그보다 많은 요청이 한꺼번에 오면 온 순서대로 줄을 서고, 기다리는 동안 답을 마치고 쉬고 있는 프로세스를 오래 쉰 것부터 닫아 자리를 냅니다. 300초(`AIMBASE_RUNNER_PROCESS_QUEUE_TIMEOUT_SECONDS`, api 가 실행기를 기다리는 시간과 같다) 안에 자리가 나지 않으면 그 요청은 실패로 돌아갑니다. `AIMBASE_RUNNER_MAX_WORKERS` 는 요청 하나 안의 상한이라 실행기 전체 수를 막지 못합니다. 다른 실행기는 상한을 두지 않습니다(값 0).

| 순번 | 실행기 기록 | 뜻 |
|---|---|---|
| 1 | `CR-173: process limit 2 per runner, queue timeout PT5M` | 기동 때 상한이 걸렸다 |
| 2 | `waiting for a process slot (max=2, held=2, queued=N)` | 요청이 줄을 섰다 |
| 3 | `idle worker closed to free a process slot` | 쉬고 있던 프로세스를 닫아 자리를 냈다 |
| 4 | `process slot wait timeout` | 300초 안에 자리가 나지 않아 실패했다. 몰림이 잦으면 상한이 아니라 계정이나 실행기를 늘린다 |

59 의 같은 실행기만 다시 올릴 때는 `./deploy.sh agent-wes-cs` 를 씁니다. api 와 다른 실행기는 다시 만들지 않습니다.

**bp-wes 일반 화면 실행기 [CR-194]**: BO2 의 메뉴 화면과 건 화면 AI 대화(위젯)는 실행기 `aimbase-agent-wes-assist`(이름 `cli-runner-bp-wes-assist`)로 갑니다. CS 실행기와 같은 틀이고 조회 계정만 `wes_assist_ai` 입니다(개인정보 칸과 바깥 사람이 쓴 글 칸을 뺀 계정, bp-wes 가 만든다). 접속 계정이 달라 계정 폴더와 작업 폴더를 `claude-accounts-wes-assist`, `workspace-wes-assist` 로 나눕니다. 연결은 CS 와 같이 토큰을 넣은 계정마다 `cli-runner-bp-wes-assist-<계정>` 과 묶음 `cli-runner-bp-wes-assist-rr`(`ROUND_ROBIN`)이고(`tool_mode=NATIVE`, 도구 `bash`, `get_current_time`, 기본 모델 Sonnet 5.5, 대화창 모델 목록 Sonnet 5.5, Haiku 5.5. 실행기 CLI 2.1.197 은 Opus 5.5, Fable 5.2 를 거절한다), 시스템 지시 대체값을 두지 않습니다. 두면 위젯이 보내는 화면 맥락이 모델에 닿지 않습니다. bp-wes 는 묶음 번호를 위젯 속성 `connection-group-id` 로 줍니다. 한 계정의 사용 한도가 차면 다음 계정이 답합니다(API 가이드 § 38-4). 처음 세운 계정 하나짜리 연결 `cli-runner-bp-wes-assist-001` 은 bp-wes 가 묶음 번호로 바꾼 뒤 지웁니다.

| 순번 | 59 | 운영 chaws |
|---|---|---|
| 1 | `.env.runner-wes-assist` 에 `PGPASSWORD=<wes_assist_ai 비밀번호>` | `./deploy.sh chaws-init`(폴더), `bootstrap tenant wes-assist`(`agent-wes-assist.env`), `agent-wes-assist-db.env` 에 `PGPASSWORD` |
| 2 | `./deploy.sh agent-wes-assist`: 폴더를 실행 계정 소유로 만들고 실행기만 올린다 | `CHAWS_COMMIT=<커밋> ./deploy.sh chaws-agent-wes-assist` |
| 3 | `./deploy.sh be`: api 가 `workspace-wes-assist` 를 붙이고 `AIMBASE_WORKSPACE_RUNNER_BASES` 에 이 실행기가 더해진다 | `CHAWS_COMMIT=<커밋> ./deploy.sh chaws-be`(같은 이유) |
| 4 | 계정 1년 토큰 `work01`, `work02`, `work03`(사람이 한다. 아래 명령에서 계정 폴더만 바꾼다) | `bootstrap token wes-assist <계정>` |
| 5 | `bash build/chaws-bootstrap.sh connections wes-assist`(서버 폴더에서) | `bootstrap connections wes-assist` |

```bash
ssh -t therecommerce@59.8.160.12 'cd /home/therecommerce/aimbase && bash build/chaws-bootstrap.sh token wes-assist work01'
```

이 실행기의 계정 폴더(`claude-accounts-wes-assist`)는 다른 실행기와 따로라 토큰도 이 실행기로 따로 넣습니다. CS 실행기(`claude-accounts-wes-cs`)도 같습니다. 그 밖의 실행기는 `claude-accounts` 를 같이 붙여 쓰므로 한 실행기에서 넣은 토큰이 모두에 들어갑니다. 실행기만 다시 올릴 때는 `./deploy.sh agent-wes-assist` 를 씁니다.

**bp-office 실행기 [CR-231]**: bp-office 업무 AI(접수 건 분류, 과제 실행, 결정 토론, 계약서 교차 검토 등)는 테넌트 `bp_office` 의 실행기 `aimbase-agent-bp-office`(이름 `cli-runner-bp-office`)로 갑니다. Claude CLI 와 Codex CLI 를 함께 띄웁니다. bp-office DB(bp-postgres 의 `bp_office`)는 bp-office 가 작업마다 실어 보내는 역할별 읽기 계정으로 읽으므로 실행기에는 DB 접속값이 없고 망 `bp-infra_default` 에만 붙습니다(`postgres:5432`). 역할별 읽기 계정 비밀번호가 대화에 실리므로 Claude 계정, Codex 계정, 작업 폴더를 `claude-accounts-bp-office`, `codex-accounts-bp-office`, `workspace-bp-office` 로 다른 실행기와 나눕니다. 연결 설정 값은 59 와 같습니다.

| 순번 | 연결과 묶음 | 내용 |
|---|---|---|
| 1 | `cli-runner-bp-office-rr` | `ROUND_ROBIN`. 토큰을 넣은 계정마다 `cli-runner-bp-office-<계정>`(`claude-sonnet-5-5`, `tool_mode=NATIVE`, 노출 도구 칸 없음). 워크플로우 16곳 |
| 2 | `cli-runner-bp-office-001` | 계정 하나(`WIDGET_ACCOUNT`, 기본 `work01`)짜리 Claude 연결. 워크플로우 3곳이 연결 번호로 바로 쓴다 |
| 3 | `cli-runner-bp-office-codex` | `PRIORITY`. 구성원 `cli-runner-bp-office-codex-001` 하나(`codex-cli`, `gpt-6-astra`, `tool_mode=AIMBASE`, 계정 폴더 `/home/appuser/.codex-accounts/bp-office`). GPT 워크플로우 4곳. 묶음은 종류가 다른 연결을 받지 않아 Codex 가 막혀도 Claude 로 넘어가지 않는다 |

| 비밀값 파일 | 내용 | 만드는 것 |
|---|---|---|
| `agent-bp-office.env` | 실행기 호출 키, `bp_office` 실행기 전용 키(`AIMBASE_RUNNER_SERVER_MCP_API_KEY`, `AGENT_API_KEY`) | `bootstrap tenant bp-office` |
| `secrets/bp-office-api-key` | bp-office 가 부르는 소비앱 키. bp-office 환경 파일(`/home/ubuntu/projects/bp-fulfillment-infra/bp-infra/env/bp-office.env`)의 `OFFICE_AIMBASE_API_KEY` 로 옮긴다. 테넌트는 `OFFICE_AIMBASE_TENANT_ID=bp_office` | `bootstrap tenant bp-office` |

**세우기** (`bootstrap <단계> bp-office` 는 `ssh chaws 'cd /home/ubuntu/aimbase && bash build/chaws-bootstrap.sh <단계> bp-office'`):
1. `CHAWS_COMMIT=<커밋> ./deploy.sh chaws-init`: 폴더 셋(Claude 계정 `work01` 부터 `work03`, Codex 계정 `bp-office`)을 만든다
2. `CHAWS_COMMIT=<커밋> ./deploy.sh chaws-be`: api 가 `workspace-bp-office` 를 붙이고 `AIMBASE_WORKSPACE_RUNNER_BASES` 에 이 실행기가 더해진다. Codex 연결은 CR-210 이 들어간 api 여야 돈다
3. `bootstrap admin bp-office`, `bootstrap tenant bp-office`
4. `CHAWS_COMMIT=<커밋> ./deploy.sh chaws-agent-bp-office`: 실행기 기록에 `Agent registered successfully: name=cli-runner-bp-office` 가 나오면 된 것
5. 사람: Claude 계정 1년 토큰 `bootstrap token bp-office <계정>`, Codex 로그인 `bootstrap codex-login bp-office`(둘 다 `ssh -t`. Codex 는 찍힌 주소와 코드를 브라우저에 넣고 ChatGPT 구독 계정으로 로그인한다)
6. `bootstrap connections bp-office`: 1 의 표. Codex 로그인 파일이 없으면 Codex 연결은 건너뛰고 안내를 찍는다. 로그인 뒤 다시 돌린다
7. AI 역할 회의와 새 회사 등록 준비 [CR-251]. 모두 다시 불러도 된다
   - `bootstrap conference bp-office`: 조회 위임 연결 `bp-office-conference-api`, 토큰이 있는 계정마다 `bp-office-conference-<계정>`, 묶음 `bp-office-conference-rr`. 계정에 토큰을 더한 뒤에는 `connections` 와 이 단계를 다시 돌린다
   - `bootstrap voice bp-office < <JSON 파일>`: 맥 받아쓰기와 음성 합성 연결 `stt-local-mac-001`, `tts-local-mac-001`. 표준 입력은 `{"stt": {"base_url", "api_key", "tls_cert_sha256"}, "tts": {같은 항목}}` 이고, 주소는 TLS 포트(받아쓰기 8292, 음성 합성 8392)다. 키를 명령 인자나 화면에 남기지 않는다
   - `bootstrap prepare bp-office`: 새 회사 등록에 쓰는 준비 키를 `secrets/bp-office-prepare-key` 에 만들고(bp-office 환경 파일의 `OFFICE_AIMBASE_PREPARE_KEY` 로 옮긴다), `cli-runner-bp-office` 를 공용 실행기로 지정하고, CLI 를 쓸 수 있는 회사를 `*` 로 바꾼다
   - `bootstrap workflow bp-office < <정의 JSON>`: 작업 정의 하나를 넣거나 고친다
8. `bootstrap smoke bp-office`: 실행기에서 `postgres:5432` 가 닿는지(비밀번호 없이 포트만), 소비앱 키로 워크플로우와 지식 소스 목록이 200 인지, 두 묶음이 대화에 답하는지

**API 키만 있는 설치 [CR-237]**: Claude 구독 계정 로그인 없이 Claude API 키만 있는 설치(bp-office 설치 묶음 등)는 5 의 1년 토큰 대신 API 키를 실행기 계정 폴더에 넣는다. 실행기는 계정 폴더의 `api-key.json` 을 읽어 CLI 를 그 키로 띄우므로 연결, 묶음, 도구 방식, 서버 도구 통로, 회사 시스템 읽기가 1년 토큰 계정과 같다. 한 계정 폴더에 `oauth-token.json` 과 `api-key.json` 을 함께 두면 실행기가 `cli_account_auth_conflict` 로 거절한다. Anthropic 이 그 키를 거절하면 대화는 503 과 `cli_account_key_rejected:<계정 폴더>: Invalid API key` 로 끝나고, 연결 묶음이면 그 연결을 5분 빼고 다음으로 넘어간다. 키를 새로 넣으면 풀린다. `anthropic` 연결의 키를 거절하면 `llm_api_key_rejected:anthropic: Invalid API key` 다 [CR-254].

1. 설치 설정 파일의 `CLAUDE_API_KEY` 를 환경으로 읽어 `bootstrap api-key bp-office` 를 친다(예: `set -a; . <설치 설정 파일>; set +a; bash build/chaws-bootstrap.sh api-key bp-office`). 값을 명령 인자에 쓰지 않는다. 계정 폴더 이름은 `API_KEY_ACCOUNT`(기본 `api`)
2. `bootstrap connections bp-office`: 계정 `api` 로 `cli-runner-bp-office-api`, `-001`, 묶음 `-rr` 이 생긴다. 1년 토큰 계정도 있으면 모두 묶음에 들고 번갈아 쓴다. 한쪽만 쓰려면 `ACCOUNTS` 로 준다
3. 키를 바꿀 때는 새 값으로 1 을 다시 친다. 떠 있는 CLI 는 다음에 새로 띄울 때 새 키를 쓴다

GPT 작업(묶음 `-codex`)은 Codex 로그인이 있어야 돈다. Claude API 키만으로는 돌지 않는다. 관리 화면의 1년 토큰 칸은 API 키 계정 폴더를 「토큰 없음」 으로 보이고 만료 알림을 보내지 않는다.

빈 Aimbase 에서 처음 세우는 순서: api 기동, `admin`, `tenant`, 실행기 기동, `api-key`, (있으면 `token`, `codex-login`), `connections`, `smoke`. 다시 불러도 이미 된 일은 건너뛴다.

**프로세스 상한**: Claude 프로세스 6(`AIMBASE_RUNNER_MAX_PROCESSES`. AI 역할 회의 하나가 최대 4개를 쓰고 2개를 AI 작업과 대화에 남긴다), Codex 프로세스 2(`AIMBASE_RUNNER_CODEX_MAX_PROCESSES`), 메모리 한도 3GB. 이 실행기만 다시 올릴 때는 `CHAWS_COMMIT=<커밋> ./deploy.sh chaws-agent-bp-office` 를 씁니다.

**위젯 공개 주소**: 운영 BO2 CS 상세의 AI 대화는 브라우저가 `https://ai.banpoom.co.kr` 로 직접 붙습니다(`aimbase.banpoom.co.kr` 은 개발기 관리 화면 주소). 서버 nginx 사이트 설정은 `/etc/nginx/sites-available/ai.banpoom.co.kr.conf`, 인증서는 Let's Encrypt(webroot) 이고 기존 certbot 타이머가 갱신합니다. 위젯이 쓰는 두 경로만 통과시키고 나머지는 모두 막습니다.

| 순번 | 통과 경로 | 쓰는 것 |
|---|---|---|
| 1 | `/widget/` | 위젯 파일(진입 파일, ESM, 청크) |
| 2 | `/api/v1/chat/` | 대화(`completions`, 응답 스트림), 멈춤(`{세션}/abort`), 첨부(`attachments`), 누르고 말하기(`stt`), 산출물(`artifacts`) |

`/api/v1/chat/` 아래에는 대화 창구 일곱 개(대화, 멈춤, 첨부 올리기와 지우기, 누르고 말하기, 산출물 목록과 내려받기)만 있고 관리 창구는 없습니다. 관리 API(`/api/v1/platform/`, `/api/v1/admin/`), 관리자 로그인(`/api/v1/auth/`), 토큰 발급(`/api/v1/sessions/issue-widget-token`, bp-wes 가 망 `aimbase-apps` 안에서 부른다), 실행기 등록과 서버 도구(`/api/v1/agents/`, `/mcp/`), 연결과 워크플로우, `/actuator/` 는 밖에서 닿지 않습니다. 대화는 응답 스트림이라 nginx 에서 버퍼링을 끄고, 대화 대기 300초(`SseEmitter`)보다 읽기 제한을 길게 둡니다. 교차 출처 머리글은 api 가 붙이므로 nginx 에서 더하지 않습니다(두 번 붙으면 브라우저가 막는다). 허용 주소는 `bootstrap widget wes-cs` 로 `widget.allowed-origins` 에 `https://admin.banpoom.co.kr` 를 더합니다(5분까지 묵혀 읽는다).

```nginx
location /widget/      { proxy_pass http://127.0.0.1:8280; }
location /api/v1/chat/ {
    proxy_pass http://127.0.0.1:8280;
    proxy_http_version 1.1;
    proxy_set_header Connection "";
    proxy_buffering off;
    proxy_cache off;
    gzip off;
    proxy_read_timeout 330s;
    client_max_body_size 100m;
}
location / { return 404; }
```
nginx 가 컨테이너면 `127.0.0.1:8280` 대신 망 `aimbase-apps` 에 합류해 `http://aimbase-api:8080` 을 씁니다. `client_max_body_size` 는 api 의 업로드 상한(100MB)과 같습니다.

#### 문서 검색 서버 [CR-240]

bp-office 가 법무 지식 자료를 넣고 찾을 수 있게 운영 chaws 에 문서 검색 서버 `rag-pipeline` 을 두고 api 의 연결(`RAG_MCP_ENABLED`)을 켭니다(bp-office CR-074 요청). 창구는 지식 소스 만들기, 글 넣기(`ingest-text`), 찾기(`search`), 글 삭제이고 임베딩은 bge-m3(CPU)입니다.

- **올리기**: `CHAWS_COMMIT=origin/main ./deploy.sh chaws-rag-pipeline` 뒤에 `CHAWS_COMMIT=origin/main ./deploy.sh chaws-be`. api 는 사이드카에 붙지 못하면 60초마다 다시 붙어 보므로(CR-243) 순서가 바뀌어도 사이드카가 healthy 가 된 뒤 스스로 붙습니다. CR-248 을 처음 올릴 때는 `chaws-be` 가 먼저입니다. 새 사이드카가 바쁠 때 주는 답을 옛 api 는 글 넣기 실패로 읽습니다. 처음에는 모델 2.3GB 를 받은 뒤 창구를 열어 healthy 까지 몇 분 걸립니다(900초까지 기다림). 모델은 볼륨 `rag-models` 에 남아 다음부터는 바로 뜹니다. 이미지(12GB)를 다시 만들 때의 도커 디스크 확인은 배포 스크립트가 합니다. 빌드 뒤 예상 사용률이 85% 를 넘으면 빌드 캐시를 지우고 다시 보고, 그래도 넘으면 만들지 않습니다(CR-242, § 2-8). 2026-12-13 에 빌드 캐시 40GB 와 배포 백업 이미지가 쌓여 디스크가 꽉 차 운영 DB 가 잠시 멈춘 뒤 들어간 확인입니다(CR-240 문서 1절 10).
- **자원**: 코어 4개(`cpus`), 운영 3PL 보다 낮은 CPU 우선순위(`cpu_shares 256`), 메모리 6GB(운영 실측 최대 4.0GB, 글 넣기와 찾기의 재순위 모델 포함), torch 스레드 4. 글을 넣는 동안 4코어가 꽉 돕니다.
- **비밀값**: `rag.env`(DB_USER, DB_PASSWORD). 배포가 db.env 에서 처음 한 번 만들고 있으면 그대로 둡니다.
- **AI 실행에 붙지 않음**: 사이드카 도구 40여 개는 내장 도구와 같은 허용 목록 `mcp.cli-exposed-tools` 를 따릅니다. 목록에 없는 검색·적재 도구는 CLI·API 경로의 AI 실행에 실리지 않고 워크플로우 TOOL_CALL 에서만 쓸 수 있습니다. 쓰려면 플랫폼 설정의 그 목록에 이름을 더합니다.
- **글 하나의 크기**: 운영(코어 4개)에서 3천 자(6조각)가 기동 뒤 첫 호출 25초(모델 올리기 포함), 3만 자(60조각)가 39~48초입니다. 조각(512자) 하나에 0.65초쯤이라 30만 자는 api 의 사이드카 대기 180초(`RAG_MCP_REQUEST_TIMEOUT_SECONDS`)를 넘겨 실패합니다. 소비앱은 글을 2만 자 안팎으로 나눠 한 번에 하나씩 보내고 대기 시간을 200초 이상으로 둡니다. 실측 상세는 CR-240 문서 5절에 있습니다.
- **글 넣기 차례** [CR-248]: 사이드카는 글을 한 번에 한 건만 넣습니다(`INGEST_MAX_CONCURRENCY` 1). 앞 건을 20초(`INGEST_WAIT_SECONDS`)까지 기다리고 차례가 오지 않으면 바쁨으로 답하며, api 는 이를 503 과 `Retry-After` 15초(`INGEST_RETRY_AFTER_SECONDS`)로 소비앱에 돌려보냅니다. 같은 문서가 돌고 있으면 기다리지 않고 바쁨입니다. 503 이 이어지는 것은 글이 많이 들어온다는 뜻이고 장애가 아닙니다. 검색은 차례와 상관없이 돕니다. 동시 수를 올리면 메모리가 함께 늘어 6GB 를 넘길 수 있습니다. 지식소스 동기화는 바쁨이면 한 건에 30분(`RAG_INGEST_BUSY_WAIT_MAX_SECONDS`)까지 기다렸다 다시 넣습니다
- **쉬는 연결** [CR-248]: 사이드카는 75초(`MCP_KEEP_ALIVE_SECONDS`) 쉰 연결을 닫습니다. api 가 쉬는 연결을 닫는 30초보다 길어야 합니다. 짧으면 api 가 막 닫힌 연결로 요청을 보내 기록에 「header parser received no bytes」 와 「reconnected (new session)」 이 남고, 그때 돌던 다른 호출이 503 으로 끝납니다.
- **점검**: `docker compose logs rag-pipeline`, api 기록의 `Connected to RAG Pipeline MCP Server`(기동 때) 또는 `Reconnected to RAG Pipeline MCP Server`(다시 붙음)와 `Registered N MCP tool(s)`. 찾기나 글 넣기가 503 「RAG sidecar is connecting. Retry shortly.」 이면 api 가 아직 사이드카에 붙지 못한 것입니다. 이때 api 는 다른 임베딩(OpenAI)으로 대신 찾거나 넣지 않으므로 잠시 뒤 다시 시도하면 됩니다. rag-pipeline 이 healthy 인지 보고, api 는 60초마다 핑을 보내 30초 안에 답이 없을 때만 다시 연결하고, 끊긴 동안 요청이 오면 거절하면서 바로 다시 연결합니다(CR-248). healthy 뒤 60초가 지나도 api 기록에 `still unavailable` 이 이어지면 주소(`RAG_MCP_URL`)와 망을 봅니다. api 를 다시 만들 필요는 없습니다(CR-243).

**같은 대화의 새 질문** (CR-260): CLI 연결은 앞 답을 멈추고, 끝나면 새 질문을 보냅니다. 기다리는 상한은 `platform.chat.takeover-wait-ms`(환경변수 `PLATFORM_CHAT_TAKEOVER_WAIT_MS`, 기본 15000)입니다. 상한을 넘으면 실행기에서 순서를 기다리고 api 기록에 `CR-260: 앞 답이 15000ms 안에 끝나지 않아` 가 남습니다. 자주 보이면 실행기의 응답 상태를 확인하세요.

### 2-11. 음성 합성 맥 엔진 운영 [CR-165]

목소리 목록에 있는 목소리(`voice`)로 온 음성 합성 요청은 맥에 상주하는 음성 엔진(Qwen3-TTS 복제 목소리, MLX)이 만듭니다. 맥이 잠들거나 엔진이 실패하면 같은 글을 OpenAI 로 전환합니다. 목록 밖 목소리는 엔진과 상관없이 OpenAI 로만 갑니다.

**맥 엔진 설치** (저장소 `tts-mac-sidecar/`):

1. `tts-mac-sidecar/.env` 에 `TTS_API_KEY=<키>` 한 줄을 둔다. 키가 비면 엔진이 기동하지 않는다
2. `tts-mac-sidecar/deploy/install-mac.sh` 를 돌려 실행본을 `~/Server/tts-mac-sidecar` 에 둔다. 처음 설치하는 맥은 이어서 § 2-27 「맥이 켜질 때 자동으로 시작」 대로 등록한다. 소스나 목소리를 고치면 `install-mac.sh` 만 다시 돌린다. 떠 있는 서버가 종료되고 새 파일로 다시 켜진다
3. 처음 기동 때 모델(약 4GB)을 받는다. `curl http://127.0.0.1:8391/health` 의 `loaded` 가 `true` 면 준비가 끝났다
4. 개발기, 운영 서버가 부르려면 공유기 포트 전달 8392(암호화 포트)를 맥으로 둔다(받아쓰기 엔진은 8292). 인증서 지문과 접속을 허용할 주소는 § 2-27 「맥 구간 암호화」 를 따른다. 허용한 서버에서 `nc -z -w 5 <공인 주소> 8392` 가 성공하면 된 것이다. 8292 는 열리는데 8392 만 응답 없이 끝나면 공유기 규칙이 적용되지 않은 것이다. 평문 포트 8391, 8291 은 전달하지 않는다

엔진은 한 번에 하나씩, 1초에 약 8자를 만든다. 그래픽 메모리를 최대 약 11.5GB 쓴다. 로그는 `~/Server/tts-mac-sidecar/logs/sidecar.log` 이고 글 본문은 남기지 않는다.

**테넌트 연결** (`type=tts_local`):

```json
{
  "id": "tts-local-mac",
  "name": "맥 음성 엔진",
  "adapter": "http",
  "type": "tts_local",
  "config": { "base_url": "http://<맥 주소>:8391", "apiKey_env": "AIMBASE_TTS_LOCAL_KEY", "timeout_seconds": 600 }
}
```

- 키는 서버 `.env` 의 변수(위 예는 `AIMBASE_TTS_LOCAL_KEY`)에 두고 api 컨테이너를 다시 만든다(§ 3-1 「키를 서버 환경변수에 두는 LLM 연결」과 같다)
- `timeout_seconds` 는 앞 요청을 기다리는 시간까지 포함한다. 기본 600
- 연결이 없거나 꺼져 있으면(`disabled`) 맥 엔진을 부르지 않고 OpenAI 로 전환한다

**플랫폼 설정** (`global_config`, 마스터 V72 가 넣는다. 이미 있으면 덮지 않는다):

| Key | 기본값 | 의미 |
|-----|--------|------|
| `tts.provider` | `local` | `openai` 로 바꾸면 맥 엔진을 부르지 않는다. 맥을 오래 끌 때 쓴다 |
| `tts.fallback-to-openai` | `true` | `false` 면 맥 엔진이 실패할 때 503. OpenAI 비용을 막아야 할 때 쓴다 |
| `tts.voices` | 목소리 하나(`ko-female-01`) | 목소리 목록 JSON 배열. `id`, `name`, `description`, `openai_voice`, `default` |
| `tts.speed-min`, `tts.speed-max` | 0.5, 2.0 | 목록 목소리 speed 범위. 밖이면 400 |
| `tts.stream-stall-seconds` | 10 | 소리를 만드는 대로 보내는 도중 다음 소리를 기다리는 초. 넘으면 연결을 끊는다(CR-259) |

```bash
psql -U platform -h localhost -p 5432 -d aimbase_master -c "
SELECT config_key, config_value FROM global_config WHERE config_key LIKE 'tts.%';"
```

설정은 5분 캐시 뒤 반영된다. 관리 화면의 설정 목록에는 나오지 않으므로 psql 로 고친다.

**소리를 만드는 대로 보내기** [CR-259]. 엔진의 `POST /synthesize/stream` 을 API `speech/tts/stream`, `chat/tts/stream` 이 씁니다(API 가이드 § 27-3, § 35-2).

1. 맥 음성 엔진을 먼저 교체하고 api 를 반영합니다. 순서가 바뀌면 엔진에 새 주소가 없어(404) 만드는 대로 받는 요청이 모두 OpenAI 로 전환됩니다.
2. 교체하는 동안 엔진이 잠시 멈춥니다. 그 맥을 쓰는 모든 서버의 음성 합성에 영향이 있고, 그동안의 요청은 OpenAI 전환 규칙을 따릅니다.
3. 반영을 확인한 뒤 `widget.tts.stream-enabled` 를 켭니다(§ 2-20). 문제가 있으면 끄는 것으로 되돌립니다.

**발음 사전** [CR-261]. 목소리가 약어를 잘못 읽으면(「3PL」 을 [삼피엘]) 테넌트 관리자가 관리 화면 「발음 사전」 에서 표기와 발음을 등록합니다.

- 회사마다 따로이고 처음에는 비어 있습니다. 등록, 편집, 삭제는 다음 음성부터 적용됩니다
- 목소리 목록에 있는 목소리에만 적용됩니다. 맥 엔진이 실패해 OpenAI 로 전환된 때도 적용됩니다
- 등록했는데 그대로 읽으면 표기 앞뒤에 다른 영문이나 숫자가 붙었는지 봅니다. api 로그에 `발음 사전을 읽지 못해` 가 있으면 테넌트 DB 의 V104 적용 여부를 봅니다

**목소리 바꾸기, 늘리기**:

- 이름과 설명만 바꿀 때는 `tts.voices` 의 `name`, `description` 을 고친다. 소비앱 선택 화면에 그대로 보인다
- 목소리를 늘릴 때는 `tts-mac-sidecar/voices/<id>/` 에 `ref.wav`(견본 소리 10 ~ 15초)와 `voice.json`(견본 글, 씨앗, 생성값)을 두고 설치 스크립트를 다시 돌린 뒤 `tts.voices` 에 한 줄을 추가한다. 폴더 모양은 CR-166 음성 생성기(`tts-sidecar/voices/`)와 같아 그대로 옮길 수 있다
- `openai_voice` 는 맥 엔진이 실패했을 때 쓸 OpenAI 목소리다. 목록 API 로 내보내지 않는다

**장애 대응**:

- **응답 머리글 `X-Aimbase-TTS-Engine: openai` 가 계속 온다**: 맥 엔진에 닿지 못하고 있다. api 로그의 `맥 음성 엔진 실패(...)` 줄에서 이유를 본다. `PROVIDER_UNAVAILABLE` 은 연결이나 키가 없는 것, `TIMEOUT` 은 앞 요청이 길거나 맥이 잠든 것, 또는 공유기 규칙이 없어 연결에 응답이 없는 것(연결 15초를 기다린 뒤 전환하므로 요청마다 15초 늦어진다), `UPSTREAM_ERROR` 는 엔진이 오류를 돌려준 것이다(404 는 엔진에 없는 목소리 id)
- **엔진이 기동하지 않는다**: `sidecar.log` 에 `TTS_API_KEY 가 비어 있다` 가 있으면 `.env` 를 본다. 등록 상태는 `launchctl print system/com.aimbase.tts`(로그인할 때 켜지는 등록으로 되돌린 맥은 `launchctl print gui/$(id -u)/com.aimbase.tts`)
- **OpenAI 로 전환됐는데 503**: 테넌트에 쓸 수 있는 OpenAI 연결이 없다(§ 3-1)

### 2-12. 같은 목소리 음성 생성기 운영 [CR-166]

`POST /api/v1/speech/tts-jobs`(API 가이드 § 27-2)로 맡긴 작업은 api 옆 컨테이너 `tts-sidecar`(Qwen3-TTS 1.7B Base, PyTorch CPU fp32)가 만듭니다. § 2-11 의 맥 엔진과는 따로 돕니다.

**필요할 때만 싣기** [CR-167]: 생성기는 떠 있어도 모델을 싣지 않고 창구 프로세스만 둡니다. 첫 문장이 오면 모델 프로세스를 띄워 싣고, 마지막 문장이 끝나고 `TTS_IDLE_UNLOAD_SECONDS` 가 지나면 그 프로세스를 끝내 메모리를 서버에 돌려줍니다. 쉬던 생성기의 첫 문장은 싣는 시간만큼 더 걸립니다. 지금 상태는 api 컨테이너에서 `curl http://tts-sidecar:8310/health` 의 `model`(`unloaded`, `loading`, `ready`)로 봅니다.

**설치, 갱신** (저장소 `tts-sidecar/`):

1. `./deploy.sh tts` 를 돌린다. 생성기 소스와 `voices/` 를 서버에 올리고 이미지를 만들어 `tts-sidecar` 만 다시 기동한다
2. 처음 기동 때 모델(4.3GB)을 이름 있는 볼륨 `tts-models` 에 받는다. 이미지를 다시 만들어도 다시 받지 않는다. 이미지와 모델을 합쳐 디스크 약 6GB 가 든다
3. `docker compose ps tts-sidecar` 가 `healthy` 면 준비가 끝났다. 모델 파일을 받는 동안(최대 15분)은 맡기기가 503 `tts_generator_unavailable` 이다. 모델 자체는 첫 문장이 올 때 싣는다
4. api 는 `AIMBASE_TTS_SIDECAR_URL`(기본 `http://tts-sidecar:8310`)로 부른다. 호스트 포트는 열지 않는다

**자원**: 코어 8개 상한(`cpus: 8`), CPU 몫(`cpu_shares`)은 다른 컨테이너의 1/4, 메모리 16GB 상한. 한 번에 한 문장만 만든다. 코어가 모자랄 때는 api, 실행기가 먼저 CPU 를 받는다. 운영 chaws 는 코어 2개, 스레드 2개, 메모리 10GB 상한이다. 운영 chaws `bp_wms` 의 분당 요청 한도(`subscriptions.api_rpm_limit`)는 600 이다. 한도는 테넌트 전체에 걸린다. 실행기 연결 신호(등록, 상태 알림)는 한도에 세지 않아, 소비앱 음성 조회가 한도를 다 써도 실행기는 끊김으로 바뀌지 않는다(BIZ-141, CR-168). 연결 신호는 따로 테넌트마다 분당 60번까지 받는다. 실행기를 한 테넌트에 아주 많이 붙여 이 상한에 닿으면 master `global_config` 의 `ratelimit.agent-signal-max-per-minute` 를 올린다. 바꾼 값은 5분 안에 반영된다. 그 테넌트의 다른 업무 요청은 429 로 거절된다. 분당 요청 한도는 구독 변경 API 의 `apiRpmLimit` 으로 바꾼다(§ 2-2, CR-169). 스레드 수가 다르면 소리 길이는 같고 파일은 미세하게 달라진다(BIZ-134).

**설정** (`application.yml`, 환경변수로 바꾼다):

| Key | 환경변수 | 기본값 | 의미 |
|-----|----------|--------|------|
| `aimbase.tts.sidecar-url` | `AIMBASE_TTS_SIDECAR_URL` | `http://tts-sidecar:8310` | 생성기 주소 |
| `aimbase.tts.request-timeout-seconds` | `AIMBASE_TTS_REQUEST_TIMEOUT_SECONDS` | 600 | 문장 하나를 기다리는 시간. 넘으면 그 작업은 `tts_generator_timeout` |
| `aimbase.tts.max-text-length` | `AIMBASE_TTS_MAX_TEXT_LENGTH` | 200 | 글 상한(문자 수) |
| `aimbase.tts.max-pending-per-tenant` | `AIMBASE_TTS_MAX_PENDING_PER_TENANT` | 500 | 테넌트마다 대기, 진행 중 작업 상한. 넘으면 429 |
| `aimbase.tts.min-reusable-duration-sec` | `AIMBASE_TTS_MIN_REUSABLE_DURATION_SEC` | 0.25 | 이보다 짧게 끝난 작업은 같은 글을 다시 맡겨도 돌려주지 않고 새로 만든다 |
| `aimbase.tts.max-take` | `AIMBASE_TTS_MAX_TAKE` | 10 | 같은 글 다시 만들기 차례(`take`)의 상한. 넘으면 400 `take_out_of_range`. 차례마다 생성기 씨앗이 시도 횟수만큼 옮겨진다(CR-176) |
| `aimbase.tts.retention-days` | `AIMBASE_TTS_RETENTION_DAYS` | 7 | 끝난 작업 보관 일수. 그 테넌트에 새 작업이 올 때 지난 것을 지운다 |

**생성기 설정** (compose 의 `tts-sidecar` 환경변수. 1 이상의 정수가 아니면 기동하지 않는다):

| 환경변수 | 기본값 | 의미 |
|----------|--------|------|
| `TTS_IDLE_UNLOAD_SECONDS` | 300 | 마지막 문장이 끝나고 모델을 내리기까지 |
| `TTS_LOAD_RETRY_SECONDS` | 600 | 모델 프로세스가 죽은 뒤 다시 싣기까지 쉬는 시간 |
| `TTS_THREADS` | 8 | 연산 스레드 |

**음색 늘리기, 바꾸기**: `tts-sidecar/voices/<이름>/` 에 `ref.wav`(견본 소리)와 `voice.json`(견본 글, 언어, 씨앗, 시도 횟수, 무음 기준 `silent_peak_db`, 생성 상한, 생성값, 뒤처리)을 두고 `./deploy.sh tts` 를 돌린다. 무음 기준은 뒤처리 전 최대 음량(dB)이고 뒤처리 `silenceremove` 기준보다 높게 둔다. 낮으면 뒤처리에서 전부 잘릴 소리가 합격해 빈 파일이 남는다. 폴더 이름이 음색 이름이다. 생성값이나 씨앗을 바꾸면 같은 글도 소리가 달라지므로, 이미 만든 소리와 맞춰야 하면 새 이름으로 등록한다. 차례(`take`)마다 씨앗을 시도 횟수만큼 옮기므로 시도 횟수를 바꾸면 차례 1 이상의 소리도 달라진다(CR-176).

**장애 대응**:

- **맡기기가 503 `tts_generator_unavailable`**: `docker compose logs --tail 50 tts-sidecar`. 모델을 받는 중이면 기다린다. `voice ... not found`, `no voice under` 는 `voices/` 폴더가 빠진 것
- **작업이 FAILED `generation_failed:hit_token_limit`**: 소리가 끝맺지 못하고 생성 상한까지 늘어진 것. 씨앗을 바꿔 3번까지 다시 만든 뒤에도 그렇다. 글을 짧게 나눠 맡긴다
- **작업이 오래 PENDING**: 앞 작업이 차례를 잡고 있다. api 로그의 `tts-job` 줄로 진행을 본다. api 를 다시 기동하면 남은 작업은 조회가 올 때 다시 차례에 들어간다
- **생성 중 다른 서비스가 느리다**: `cpus`, `cpu_shares` 를 낮춘다(`docker-compose.prod.yml` 의 `tts-sidecar`)
- **맡기기가 503 이고 `/health` 가 `backoff`**: 모델 프로세스가 죽어 쉬는 중이다. `error` 가 `model process exited: -9` 면 메모리 상한에 걸려 끝난 것이다. `retry_after` 초가 지나면 다음 문장에 다시 싣는다. 쉬는 동안 맡긴 작업은 FAILED `tts_generator_unavailable` 이 되고 bp-wms 가 다음에 다시 맡긴다. 되풀이되면 `mem_limit` 을 본다
- **일이 없는데 메모리를 계속 쓴다**: `/health` 의 `model` 이 `ready` 면 아직 쉬는 시간이 지나지 않았거나 작업이 남은 것이다. api 로그의 `tts-job` 줄로 남은 작업을 본다

---

### 2-13. bp-3plgw 품고 수리 실행기 [CR-174]

3PL 게이트웨이(bp-3plgw)가 품고 API, 화면 변경을 감지하면 Aimbase 워크플로우 `poomgo-change-repair`(테넌트 `bp_3plgw`)를 부릅니다. 전용 실행기 `aimbase-agent-3plgw`(실행기 이름 `cli-runner-bp-3plgw`, 일꾼 1, 포트 8304, MCP 8305)가 코드 레포를 받아 계약 판 제안 또는 수정 PR 을 만들고, 3PLGW 에 제안을 넣어 BO2 승인을 기다린 뒤 계약 활성화 또는 PR 머지로 끝냅니다. 웹훅 입력과 회신 모양은 `docs/협업/계약_CR-174_품고_변경_수리_요청_웹훅.md` 가 정본입니다.

**다른 실행기와 다른 점**: GitHub 토큰이 이 컨테이너에만 있고, 작업장(`workspace-3plgw`)은 따로 두고 계정 폴더는 다른 실행기와 같은 `claude-accounts` 를 씁니다(토큰 갱신이 한 곳이어야 합니다). 운영 DB 자격은 주지 않습니다(PG 환경변수 없음, DB 도구 미노출). 도구 모드는 HYBRID 입니다. 같은 변경 지문에 수리는 한 번이고 Aimbase 는 실패한 run 을 스스로 다시 돌리지 않습니다.

**비밀값**:

| 자리 | 변수 | 뜻 |
|---|---|---|
| 실행기 env(59 `.env.runner-3plgw`, chaws `agent-3plgw.env`) | `GH_TOKEN` | GitHub fine-grained 토큰. 3plgw 레포 contents, pull_requests 쓰기. git 은 이미지의 `gh auth git-credential` 이 이 토큰을 낸다 |
| 실행기 env | `TPLGW_INTERNAL_KEY` | 3PLGW 내부 API 키. 실행기의 CLI 가 계약과 표본을 curl 로 받을 때 머리글 `X-Internal-Service-Key` 에 넣는다 |
| 실행기 env | `AIMBASE_RUNNER_SERVER_MCP_API_KEY`, `AGENT_API_KEY` | `bp_3plgw` 실행기 전용 키(59 는 `.env` 의 `BP_3PLGW_SERVER_MCP_API_KEY`) |
| api env(59 `.env`, chaws `api.env`) | `TPLGW_INTERNAL_KEY`, `GITHUB_TOKEN_3PLGW` | HTTP 연결 `bp-3plgw`, `github-bp-3plgw` 의 `auth.value_env` 가 api 프로세스 env 에서 읽는다. 제안 등록, 계약 활성화, 회신, PR 머지에 쓴다 |

**GitHub 토큰 만들기** (사용자가 한 번): github.com 의 Settings > Developer settings > Personal access tokens > Fine-grained tokens > Generate new token. Resource owner `therecommerce-develop`, Repository access 는 Only select repositories 로 `3plgw` 하나, Repository permissions 는 Contents 「Read and write」, Pull requests 「Read and write」, Metadata 「Read-only」(자동). 만료는 조직 정책대로 두고 만료 전에 같은 자리에 새 값을 넣는다. 한 값을 실행기 env `GH_TOKEN` 과 api env `GITHUB_TOKEN_3PLGW` 에 같이 넣는다(실행기는 clone, push, PR 만들기에, api 는 PR 머지에 쓴다). 조직이 fine-grained 토큰 승인을 요구하면 조직 관리자 승인 뒤에 쓸 수 있다.

**세우기** (`bootstrap <단계> 3plgw` 는 서버 폴더에서 `bash build/chaws-bootstrap.sh <단계> 3plgw`. chaws 는 § 2-10 과 같고, 59 는 `./deploy.sh be` 가 `build/` 에 같이 올린다. 스크립트는 `api.env` 가 있으면 chaws 배치, 없으면 59 배치(`.env`, `.env.runner-3plgw`, 호스트 PostgreSQL)로 본다):
1. 위 비밀값을 env 파일에 넣는다. api 가 `TPLGW_INTERNAL_KEY`, `GITHUB_TOKEN_3PLGW` 를 새로 읽어야 하면 api 를 다시 올린다
2. `admin 3plgw`: CLI 허용 테넌트에 `bp_3plgw` 를 더한다
3. `tenant 3plgw`: 테넌트 `bp_3plgw`, 실행기 전용 키, 소비앱 키(`secrets/bp-3plgw-api-key`, 3PLGW 에 전한다). env 에 빠진 비밀값을 경고로 찍는다
4. 실행기 기동. 59 는 처음에 `./deploy.sh agents`(모든 실행기), 토큰이나 env 만 바꿨으면 `./deploy.sh agent-3plgw`(이 실행기만, api 와 다른 실행기는 그대로), chaws 는 `CHAWS_COMMIT=<커밋> ./deploy.sh chaws-agent-3plgw`. 기록에 `Agent registered successfully: name=cli-runner-bp-3plgw` 가 나오면 된 것
5. 계정 1년 토큰: 공용 `claude-accounts/<계정>/` 에 토큰을 넣은 work01, work02, work03 을 그대로 쓴다. 없으면 § 2-10 과 같은 방법(대상 `3plgw`)으로 넣는다
6. `connections 3plgw`: 계정마다 CLI 연결 `cli-runner-bp-3plgw-<계정>`(HYBRID)과 묶음 `cli-runner-bp-3plgw-rr`
7. `TPLGW_BASE_URL=<3PLGW 주소> bootstrap http 3plgw`: HTTP 연결 `bp-3plgw`(59 도 운영도 `http://bp-3plgw:8187`. 59 는 3plgw compose 가 aimbase_default 망에 별칭 bp-3plgw 로 동승)와 `github-bp-3plgw`
8. `workflow 3plgw`: `scripts/poomgo-change-repair.workflow.json` 을 등록하거나 고친다(chaws 는 `build/` 에 같이 올라간다)
9. `smoke 3plgw`: 워크플로우, 연결, 묶음, 실행기 건강, git, gh, 토큰 로그인, 내부 키 유무를 찍는다

**프로세스 상한** (운영 chaws, 2026-11-11): 수리 요청이 한꺼번에 오면 요청 수만큼 Claude 프로세스(각 약 320MB)가 떠 컨테이너 메모리 상한을 초과해 실행기가 다시 시작됩니다(11-11 04:52, 13건 동시 인입에 2회). 운영 compose 는 `AIMBASE_RUNNER_MAX_PROCESSES` 4, `AIMBASE_RUNNER_PROCESS_QUEUE_TIMEOUT_SECONDS` 600(api 의 실행기 대기 `ANTHROPIC_CLI_HTTP_TIMEOUT_SECONDS` 660 안), `mem_limit` 3g 로 둡니다. 상한을 초과하는 요청은 줄을 서고, 600초 안에 자리가 나지 않으면 그 건만 실패하므로 다시 보내면 됩니다. 수리 1건은 약 150초입니다. 59 는 두 상한이 없습니다(호스트 메모리를 그대로 씁니다).

**설정값** (코드에 없다): 승인 시한은 워크플로우 정의 HUMAN_INPUT `timeoutMs`(72시간), 수리 단계 시한은 AGENT_CALL `timeout_ms`(30분), 모델과 도구 모드는 연결 config, PR 라벨은 입력 `pr_labels`(없으면 `deploy-59`). 회신 재시도와 시한 감시는 api 설정이다.

| 설정 | 환경변수 | 기본값 | 의미 |
|---|---|---|---|
| `aimbase.workflow.callback.retry-max-attempts` | `AIMBASE_WORKFLOW_CALLBACK_RETRY_MAX_ATTEMPTS` | 3 | 회신이 2xx 가 아닐 때 다시 보내는 횟수 |
| `aimbase.workflow.callback.retry-delay-ms` | `AIMBASE_WORKFLOW_CALLBACK_RETRY_DELAY_MS` | 5000 | 다시 보내기 간격 |
| `aimbase.workflow.approval-timeout.sweep-ms` | `AIMBASE_WORKFLOW_APPROVAL_TIMEOUT_SWEEP_MS` | 60000 | 승인 시한 감시 주기 |
| `aimbase.workflow.approval-timeout.initial-delay-ms` | `AIMBASE_WORKFLOW_APPROVAL_TIMEOUT_INITIAL_DELAY_MS` | 30000 | 기동 뒤 첫 감시까지 |
| `aimbase.workflow.run-liveness.heartbeat-ms` | `AIMBASE_WORKFLOW_RUN_LIVENESS_HEARTBEAT_MS` | 60000 | 진행 중 실행의 살아 있음 기록 주기이자 끊긴 실행 감시 주기 (CR-235) |
| `aimbase.workflow.run-liveness.stale-ms` | `AIMBASE_WORKFLOW_RUN_LIVENESS_STALE_MS` | 300000 | 이 시간 넘게 기록이 없으면 실패로 닫는다. heartbeat-ms 의 3배 이상이어야 기동한다 (CR-235) |

**장애 대응**:

- **run 이 `failed`, 회신 `error.reason` 이 `cli_account_limited:` 로 시작**: 세 계정이 다 한도다. 리셋 뒤 3PLGW 가 `change_id-r{n}` 으로 다시 부른다
- **submit 단계 실패(4xx)**: 3PLGW 가 제안을 거부한 것(422 검증 실패, 409 변경 상태 불일치). 회신 `error` 에 단계 실패 메시지가 실린다. 3PLGW 쪽 변경 상태를 본다
- **실행기 기록에 `gh: not logged in`, `could not read Username`**: `GH_TOKEN` 이 비었거나 권한이 모자란다. `docker compose exec aimbase-agent-3plgw gh auth status`
- **계약, 표본 curl 이 401**: 실행기 env `TPLGW_INTERNAL_KEY` 가 3PLGW 의 내부 키와 다르다
- **회신이 안 온다**: 실행 이벤트에 `CALLBACK_FAILED` 가 있으면 3PLGW 가 2xx 를 주지 않은 것. 3PLGW 는 `GET /api/v1/workflows/runs/{run_id}` 로 당겨 본다
- **승인 대기가 시한을 지나도 안 끝난다**: api 가 돌고 있는지, `approval-timeout.sweep-ms` 를 본다. 감시기는 기동 30초 뒤부터 1분마다 돈다
- **승인 단계에서 run 이 바로 `failed`, api 기록에 `pending_approvals_action_log_id_fkey`**: 테넌트 DB 에 V76 이 안 돌았다. 59 는 api 기동 때 돌고, 로컬은 `POST /api/v1/platform/tenants/migrate` 로 돌린다

### 2-14. 채팅 위젯 대화 기본기 운영 [CR-175]

위젯의 모델 선택, 깊게 생각하기, 응답 평가, 후속 질문을 운영자가 정하는 곳입니다. API 는 API 가이드 § 28.

**모델 선택 (연결마다).** 테넌트 관리 「연결 관리」 편집의 「허용 모델」에 모델 id 와 이름을 넣습니다. 적은 순서가 위젯 목록 순서이고, 연결의 기본 모델이 처음 고른 모델입니다(목록에 없으면 첫 번째). 비워 두면 위젯은 기본 모델 하나로 답하고 모델 선택 칸을 숨깁니다. config 로는 `"models": [{"id": "claude-opus-4-5", "label": "Opus 4.5"}, ...]` 입니다.

- Claude CLI 연결에는 그 실행기의 CLI 판이 받는 모델만 넣습니다. 2026-11-11 개발기 실행기(CLI 2.1.197)는 `claude-sonnet-5-5`, `claude-haiku-5-5`, `claude-sonnet-4-5`, `claude-opus-4-5` 를 받고 `claude-opus-5-5`, `claude-fable-5-1` 은 거부했습니다. 넣기 전에 그 실행기로 한 번 물어 봅니다.
- CLI 연결에서 모델을 바꾸면 실행기가 그 대화의 작업자를 새 모델로 다시 띄우고 앞 질문과 답을 넘깁니다. 바꾼 뒤 첫 답은 몇 초 더 걸립니다.
- 위젯이 이미 떠 있으면 허용 모델을 바꿔도 위젯을 다시 열어야 새 목록이 보입니다.

**깊게 생각하기.** 연결이 요청마다 생각을 켜고 끌 수 있을 때(Anthropic API, Claude CLI)만 위젯에 단추가 보입니다. 처음 상태는 연결 config 의 생각 설정, 없으면 어댑터 기본입니다(Claude CLI 는 켜짐). 생각 예산은 연결의 기존 생각 설정을 따릅니다.

**런타임 설정.** 사이드바 Super Admin 묶음 「런타임 설정」에서 재기동 없이 바꿉니다.

| 키 | 처음 값 | 뜻 |
|---|---|---|
| `llm.default-model` | `anthropic/claude-sonnet-5-5` | 연결도 모델도 정해지지 않았을 때 쓰는 모델 |
| `llm.fallback-models` | `anthropic/claude-haiku-4-5-20251001` | 연결 없이 부른 API 방식 호출이 실패했을 때 차례로 부를 예비 모델. 쉼표로 나눕니다. 비우면 기본 모델만 한 번 더 부릅니다 |
| `widget.feedback-reasons` | 틀린 정보, 조회를 안 함, 너무 김, 질문과 다름, 기타 | 아쉬워요 이유. `[{"code": ..., "label": ..., "labels": {"en": ...}}]`. 저장은 code 만 하므로 쓰던 code 는 지우지 말고 이름만 고칩니다. `labels` 는 화면 언어별 이름이고(CR-177), 없는 언어는 `label` 로 보입니다 |
| `widget.feedback-comment-max-chars` | 500 | 한 줄 의견 최대 글자 수 |
| `widget.follow-ups-enabled` | true | 후속 질문과 대화 제목 만들기 |
| `widget.follow-ups-count` | 3 | 후속 질문 개수 |
| `widget.follow-ups-model` | (비움) | 후속 질문과 제목을 만들 모델. 비면 연결 기본 모델 |
| `widget.follow-ups-timeout-ms` | 8000 | 후속 질문 호출 시간 한도 |

**모델이 종료될 때.** 바꿀 곳은 연결마다의 모델, `llm.default-model`, `llm.fallback-models`, 실행기 `application.yml` 의 `aimbase.runner.default-model`(실행기를 직접 부를 때만 쓰임)입니다. 위젯 모델 선택 목록과 워크플로우에 직접 적은 모델도 함께 봅니다.

**API 키 방식 Claude 연결의 요청값.** 4.6 뒤의 모델(claude-sonnet-5-5 등)은 온도와 생각 예산, 도구 강제를 받지 않습니다. 서버가 온도는 빼고, 생각하기는 적응 방식으로, 도구 강제는 지시문으로 바꿔 보냅니다.

**프롬프트 틀.** 후속 질문과 제목의 지시문은 테넌트 「프롬프트 템플릿」의 `widget.follow-ups` 입니다. 입력 칸은 `{{question}}`, `{{answer}}`, `{{count}}`, `{{need_title}}` 이고, 답은 `{"follow_ups": [...], "title": "..."}` JSON 이어야 합니다. Claude CLI 연결은 요청마다 도구를 끌 수 없어 이 틀의 지시로만 도구를 막습니다.

**응답 평가 화면.** 테넌트 관리 왼쪽 메뉴 「응답 평가」. 기간, 평가, 모델로 거르고, 행을 누르면 그 대화의 세션 상세로 갑니다. 다시 생성이나 질문 수정으로 지운 답의 평가도 「삭제된 응답」 표시로 남습니다.

**되감기.** 다시 생성과 질문 수정은 그 뒤 메시지를 지우지 않고 지운 표시(`delete_reason = REWIND`)만 남깁니다. 대화 압축 경계보다 앞 질문은 되감을 수 없습니다(409 `rewind_before_compaction`).

| 증상 | 원인 | 조치 |
|---|---|---|
| 위젯에 모델 선택 칸이 없다 | 연결의 허용 모델이 비었거나 하나 | 「허용 모델」에 둘 이상 넣고 위젯을 다시 연다 |
| 모델을 고르면 400 `model_not_allowed` | 위젯이 받은 목록과 연결 설정이 다르다(편집 뒤 위젯을 다시 열지 않음) | 위젯을 다시 연다 |
| CLI 연결에서 한 모델만 답하지 못한다 | 실행기 CLI 판이 그 모델을 받지 않음 | 실행기로 물어 확인하고 목록에서 뺀다 |
| 후속 질문 칩이 안 나온다 | `widget.follow-ups-enabled` 꺼짐, 또는 시간 한도를 넘김 | 설정을 확인하고, 실행기 연결이면 `widget.follow-ups-timeout-ms` 를 늘린다 |
| CLI 연결에서 모델을 바꾼 뒤 앞 질문에 답한다 | 실행기가 2026-11-11 수정 전 판 | `./deploy.sh agents` 로 실행기를 다시 올린다 |

### 2-15. 위젯 옆 창 문서 미리보기 운영 [CR-180]

위젯 사용자가 AI 가 만든 파일(pptx, docx, pdf, xlsx, csv, HTML, SVG, 그림, 마크다운, 글)을 위젯 옆 창에서 보고, 응답 안 HTML 코드를 실행하는 기능입니다. API 는 API 가이드 § 29.

**변환기.** pptx, docx 는 api 컨테이너 안 LibreOffice 가 PDF 로 바꾸고, 쪽마다 그림을 만듭니다. api 이미지에 LibreOffice 와 한글 글꼴이 들어 있어 따로 설치할 것은 없습니다. 실행 파일 위치는 환경변수 `AIMBASE_PREVIEW_SOFFICE_PATH`(처음 값 `soffice`, PATH 에서 찾음)입니다. 변환 결과는 세션 작업 폴더 `.preview/` 아래에 두고, 산출물 정리가 같은 보관 기한으로 지웁니다.

**런타임 설정.** 사이드바 Super Admin 묶음 「런타임 설정」의 `widget` 분류에서 재기동 없이 바꿉니다.

| 키 | 처음 값 | 뜻 |
|---|---|---|
| `widget.preview-max-file-mb` | 30 | 이보다 큰 파일은 미리보기 없이 받기만 |
| `widget.preview-max-pages` | 300 | 이보다 쪽이 많으면 미리보기 없이 받기만 |
| `widget.preview-page-width-px` | 1600 | 쪽 그림 가로 픽셀. 바꾸면 다음에 열 때 새로 그린다 |
| `widget.preview-convert-timeout-seconds` | 90 | 변환 한 번의 시간 한도. 동시 변환 자리를 기다리는 시간도 이 안이다 |
| `widget.preview-convert-concurrency` | 2 | 동시에 도는 변환 수. api 메모리에 맞춰 정한다 |
| `widget.preview-sheet-max-rows` | 500 | 표 미리보기 시트당 최대 행 |
| `widget.preview-sheet-max-cols` | 50 | 표 미리보기 시트당 최대 열 |
| `widget.preview-html-script-sources` | `["https://cdnjs.cloudflare.com","https://cdn.jsdelivr.net"]` | HTML 실행 틀이 스크립트, 스타일, 글꼴, 그림을 불러올 수 있는 출처. https 출처만 받는다 |

| 증상 | 원인 | 조치 |
|---|---|---|
| 「미리보기를 만드는 사람이 많습니다」 | 동시 변환 자리를 시간 한도 안에 얻지 못함(503 `preview_busy`) | `widget.preview-convert-concurrency` 를 올리거나 잠시 뒤 다시 연다 |
| 「미리보기를 만들지 못했습니다」 | 파일이 깨졌거나 변환이 시간 한도를 넘김(422 `preview_failed:convert`, `preview_failed:timeout`) | 받아서 열어 보고, 큰 파일이면 `widget.preview-convert-timeout-seconds` 를 늘린다 |
| 한글이 네모로 보인다 | api 이미지에 한글 글꼴이 없음(CR-180 전 이미지) | `./deploy.sh` 로 api 를 다시 올린다 |
| HTML 실행에서 바깥 라이브러리를 못 불러온다 | 그 출처가 `widget.preview-html-script-sources` 에 없음 | 출처를 더한다. 붙이는 앱의 보안 정책(CSP)도 허용해야 한다 |

### 2-16. 위젯 그림 만들기 운영 [CR-184]

위젯 + 메뉴 「그림 만들기」 로 그림을 만들고, 그림 아래 「그림 고치기」 로 이어 고치는 기능입니다. 그림은 OpenAI 그림 모델이 만듭니다. API 는 API 가이드 § 30.

**그림 연결 만들기.** 테넌트 관리 「연결 관리」 에서 어댑터 OpenAI 연결을 만들거나 편집해 API Key 와 「그림 모델」(예: `gpt-image-1`)을 적습니다. 그림 모델을 적으면 「그림 품질」(자동, 낮음, 보통, 높음. 처음 값 보통)이 보입니다. 그림 한 장 값은 품질에 따라 달라집니다. config 로는 `image_model`, `image_quality` 입니다.

**대화 연결에 잇기.** 위젯이 쓰는 대화 연결(어댑터 무관)을 편집해 「그림 연결」 에서 그림 모델이 있는 OpenAI 연결을 선택합니다. config 로는 `image_connection_id` 입니다. OpenAI 대화 연결이면 자기 자신을 그림 연결로 선택해도 됩니다. 위젯을 다시 열면 + 메뉴에 「그림 만들기」 가 보입니다.

**런타임 설정.** 사이드바 Super Admin 묶음 「런타임 설정」 에서 재기동 없이 바꿉니다.

| 키 | 처음 값 | 뜻 |
|---|---|---|
| `widget.image.timeout-ms` | 120000 | 그림 한 장을 기다리는 시간 한도 |
| `widget.image.max-prompt-chars` | 4000 | 그림 설명 최대 글자 수 |
| `widget.image.max-source-images` | 4 | 바탕 그림 최대 장 수(고칠 그림 포함) |

**저장.** 그림은 테넌트 파일 저장소 `generated-images/` 에 두고 테넌트 DB `chat_generated_images` 에 한 줄 남깁니다. 다시 생성, 질문 수정으로 되감긴 턴과 지운 대화의 그림은 지운 표시만 붙고 더는 받을 수 없습니다. 그림 한 장마다 사용량 기록에 그림 모델과 토큰이 남습니다.

**공급처 주소.** 환경변수 `AIMBASE_IMAGE_OPENAI_BASE_URL`(기본 `https://api.openai.com/v1`). 로컬 시험에서 가짜 공급처로 보낼 때만 바꿉니다.

| 증상 | 원인 | 조치 |
|---|---|---|
| + 메뉴에 「그림 만들기」 가 없다 | 대화 연결에 그림 연결이 없거나, 그림 연결이 OpenAI 가 아니거나, 그림 모델이나 API Key 가 비었다 | 두 연결의 편집을 확인하고 위젯을 다시 연다 |
| 「그림 서비스 사용 한도를 넘었습니다」 | OpenAI 키 거부(401, 403) 또는 요청 한도, 크레딧 없음(429) | 그 OpenAI 조직의 키와 결제를 확인한다 |
| 「그림을 만드는 데 시간이 너무 걸려 멈췄습니다」 | `widget.image.timeout-ms` 초과 | 그림 품질을 낮추거나 시간 한도를 늘린다 |
| 「요청한 내용으로는 그림을 만들 수 없습니다」 | OpenAI 내용 거절 | 설명을 바꿔 다시 보낸다 |

### 2-17. 위젯 파일 만들기, 저장, 내보내기, 공유 링크 운영 [CR-182]

위젯 사용자가 AI 에게 워드, PDF, 엑셀, PPT, CSV 파일을 만들게 하고, 응답 하나를 「저장」(PDF, 워드), 대화 전체를 더 보기 「대화 내보내기」(PDF, 워드, 마크다운)로 받고, 대화나 만든 파일을 「공유 링크 만들기」 로 나누는 기능입니다. API 는 API 가이드 § 31.

**파일 만들기.** 연결 종류(API, CLI)와 관계없이 서버 도구 `create_file` 이 파일을 그려 세션 작업 폴더 `out/` 에 씁니다. 위젯이 대화 요청마다 `file_create: true` 를 실을 때만 도구가 열리므로 붙이는 앱의 서버 호출은 바뀌지 않습니다. 모델에게 보이는 도구 설명은 테넌트 프롬프트 틀 `tool.create-file.description` 에서 고칩니다. 실행기(Claude CLI) 연결은 실행기가 붙이는 계산 도구 통로(`/mcp-data`)로 이 도구를 부르므로 api 와 실행기를 함께 올립니다. 대화 중에 파일 만들기가 켜지거나 꺼지면 실행기가 그 대화의 CLI 를 다시 기동하고 대화 전체를 다시 넘깁니다.

**PDF 한글 글꼴.** api 이미지에 `fonts-nanum` 을 깝니다. 글꼴 폴더는 환경변수 `AIMBASE_DOCUMENT_PDF_FONT_DIR`(기본 `/usr/share/fonts/truetype/nanum`)입니다. 폴더에 글꼴이 없으면 PDF 만 503 `pdf_font_missing` 이고 위젯 형식 목록에서 PDF 가 빠집니다. 워드, 마크다운은 그대로 됩니다.

**공유 링크 공개 주소.** 받는 사람은 `{공개 주소}/share/{tenant_id}/{token}` 을 로그인 없이 엽니다. 런타임 설정 `chat.share.public-base-url` 에 위젯이 붙는 Aimbase 공개 주소(예: `https://ai.banpoom.co.kr`)를 넣어야 공유가 켜집니다. 비어 있으면 위젯에 공유 단추가 보이지 않습니다. 앞단 nginx 에 `/share/` 경로를 api 로 넘기는 설정이 있어야 합니다.

```nginx
location /share/ { proxy_pass http://127.0.0.1:8280; }
```

**사본 저장.** 링크를 만들 때 그 순간의 사본을 작업 폴더 기준 경로 `shares/{tenant_id}/{share_id}/` 에 둡니다. 작업 폴더 24시간 지움과 따로 살고, 기한이 지나면 1시간마다 도는 지움이 사본만 지웁니다(테넌트 DB `chat_shares` 행은 남습니다). 링크 끊기와 대화 삭제는 사본을 바로 지웁니다.

**런타임 설정.** 사이드바 Super Admin 묶음 「런타임 설정」 의 Chat 묶음에서 재기동 없이 바꿉니다.

| 키 | 처음 값 | 뜻 |
|---|---|---|
| `chat.file-create.enabled` | true | 파일 만들기 도구를 위젯 대화에 준다 |
| `chat.file-create.max-bytes` | 20971520 | 만든 파일 크기 상한(20MB) |
| `chat.export.default-timezone` | Asia/Seoul | 위젯이 시간대를 싣지 않았을 때 파일 이름과 본문 시각의 시간대. 공유 사본 시각도 이 값 |
| `chat.export.labels` | 문구 JSON | 저장, 내보내기, 공유 사본, 링크 끝 화면에 들어가는 낱말. 빠진 키는 기본 낱말 |
| `chat.share.enabled` | true | 공유 링크를 만든다 |
| `chat.share.public-base-url` | (비움) | 받는 사람이 여는 공개 주소. 비면 공유가 꺼진다 |
| `chat.share.ttl-days` | 7 | 기본 기한(일) |
| `chat.share.max-ttl-days` | 30 | 요청으로 늘릴 수 있는 기한 상한 |
| `chat.share.open-rate-per-minute` | 60 | 같은 주소에서 분당 열기 상한. 넘으면 429 |
| `chat.purge.retention-days` | 30 | 삭제 표시된 대화, 되감긴 질문과 답, 삭제 표시된 그림과 문서 판을 삭제 시각부터 이 일수가 지나면 자동으로 완전 삭제합니다. 1시간마다 테넌트마다 돕니다 (CR-204) |
| `chat.purge.batch-limit` | 200 | 일괄 완전 삭제 API 한 번과 자동 완전 삭제 한 회차에 지우는 대화 상한. API 요청의 `limit` 이 이보다 크면 이 값으로 줄입니다 (CR-204) |

| 증상 | 원인 | 조치 |
|---|---|---|
| 응답 아래 「저장」 이나 더 보기 「대화 내보내기」 에 PDF 가 없다 | api 컨테이너에 한글 글꼴이 없다 | 이미지를 다시 만들거나 `AIMBASE_DOCUMENT_PDF_FONT_DIR` 을 글꼴이 있는 폴더로 맞춘다 |
| 더 보기에 「공유 링크 만들기」, 파일 칩에 「공유」 가 없다 | `chat.share.public-base-url` 이 비었거나 `chat.share.enabled` 가 꺼짐 | 공개 주소를 넣고 위젯을 다시 연다 |
| 받는 사람이 링크를 열면 Aimbase 화면이 아닌 404 가 뜬다 | 앞단 nginx 에 `/share/` 경로가 없다 | 위 `location /share/` 를 더하고 nginx 를 다시 읽힌다 |
| 「링크가 없거나 끝났습니다」 | 끊긴 링크, 기한 지난 링크, 틀린 주소 | 보낸 사람이 공유 창에서 새 링크를 만든다 |
| 파일을 만들어 달라고 해도 파일 칩이 오지 않는다 | `chat.file-create.enabled` 꺼짐 또는 위젯이 CR-182 전 판 | 설정과 위젯 판을 확인한다 |
### 2-18. 위젯 사용자 선호 기억 운영 [CR-179]

위젯 더 보기 메뉴 「기억과 선호」 에서 사용자가 「내 선호」 글을 적고, AI 가 대화에서 뽑은 「자동 기억」 을 보고 삭제하는 기능입니다. 마지막에 선택한 모델과 깊게 생각하기도 사람마다 기억합니다. API 는 API 가이드 § 32.

**사람 구분.** 위젯 토큰의 `user_ref` 로 사람을 가립니다. 붙이는 앱이 토큰에 `user_ref` 를 주지 않으면 메뉴가 보이지 않고 기억도 쓰지 않습니다. 로그인 사용자와 API Key 요청도 쓰지 않습니다.

**런타임 설정.** 사이드바 Super Admin 묶음 「런타임 설정」에서 재기동 없이 바꿉니다.

| 키 | 처음 값 | 뜻 |
|---|---|---|
| `widget.memory-enabled` | true | 테넌트 스위치. 끄면 메뉴가 숨고, 선호와 기억을 대화에 넣지도 뽑지도 않는다. 저장된 것은 지우지 않는다 |
| `widget.memory-model` | (비움) | 자동 기억을 뽑을 모델. 비면 대화 연결 기본 모델 |
| `widget.memory-timeout-ms` | 15000 | 뽑기 호출 시간 한도 |
| `widget.memory-max-items` | 30 | 한 사람 자동 기억 최대 개수. 넘으면 오래된 것부터 지운다 |
| `widget.memory-item-max-chars` | 200 | 자동 기억 하나 최대 글자 수 |
| `widget.preferences-max-chars` | 1500 | 내 선호 글 최대 글자 수 |

**프롬프트 틀.** 테넌트 「프롬프트 템플릿」 두 개입니다. `widget.memory-extract` 는 이번 질문과 지금 기억 목록을 받아 `{"add": [...], "remove": [...]}` JSON 을 돌려주게 하는 뽑기 지시문이고, `widget.user-memory` 는 내 선호와 자동 기억을 대화에 넣을 때 감싸는 글입니다. 입력 칸 이름은 바꾸지 않습니다.

**저장.** 내 선호와 마지막 선택은 테넌트 DB `widget_user_preferences`, 자동 기억은 `conversation_memories`(`memory_type = USER_PROFILE`, `scope = PRIVATE`, `user_id = user_ref`)에 둡니다. 대화를 지워도 기억은 남습니다.

| 증상 | 원인 | 조치 |
|---|---|---|
| 더 보기에 「기억과 선호」 가 없다 | 토큰에 `user_ref` 가 없거나 `widget.memory-enabled` 꺼짐 | 붙이는 앱의 토큰 발급과 설정을 확인한다 |
| 자동 기억이 생기지 않는다 | 그 사람이 자동 기억을 껐거나, 뽑기가 시간 한도를 넘김 | 위젯 화면의 스위치를 확인하고, 실행기 연결이면 `widget.memory-timeout-ms` 를 늘린다 |
| 상담원끼리 기억이 섞인다 | 붙이는 앱이 여러 사람에게 같은 `user_ref` 를 준다 | 토큰 발급에서 사람마다 다른 값을 준다 |

### 2-19. 위젯 옆 창 문서 고치기 운영 [CR-181]

위젯 사용자가 옆 창에 연 문서(응답 안 HTML, SVG 코드, AI 가 만든 파일)를 옆 창 아래 입력칸에서 대화로 고치고, 고칠 때마다 남은 버전을 오가거나 앞 버전으로 되돌리는 기능입니다. 화면은 위젯이 그리고 API 는 [API 가이드 § 30](aimbase-api-guide.md) 입니다.

**고칠 수 있는 문서.** 응답 안 HTML, SVG 코드는 어느 연결로도 고칩니다. 파일은 만들 때 원본을 남긴 파일(서버 도구 `create_file` 로 만든 파일)이면 어느 연결로도 고치고, 원본이 없는 파일(사람이 올린 pptx 등)은 실행기(Claude CLI) 연결에서만 고칩니다. 고칠 수 없는 문서면 옆 창에 입력칸이 보이지 않습니다.

**버전 보관.** 버전 목록은 테넌트 DB `chat_documents`, `chat_document_versions`(테넌트 V84)에 있고, 파일 버전은 첨부와 같은 저장소(`StorageService`)의 `chat-documents` 분류에 둡니다. 대화를 되감으면 그 뒤 답이 만든 버전도 지운 표시가 됩니다. 되돌리기로 만든 버전은 지우지 않습니다.

**프롬프트 틀.** 고치기 지시문은 테넌트 「프롬프트 템플릿」 4개입니다. 바꾸면 다음 고치기부터 씁니다.

| 키 | 쓰는 때 | 입력 칸 |
|---|---|---|
| `widget.document-edit.block` | 응답 안 HTML, SVG 코드 | `{{lang}}`, `{{content}}`, `{{selection}}` |
| `widget.document-edit.file-source` | 원본이 있는 파일 | `{{name}}`, `{{source}}`, `{{selection}}` |
| `widget.document-edit.file` | 원본이 없는 파일(실행기 연결) | `{{path}}`(작업 폴더 안 파일 경로), `{{selection}}` |
| `widget.document-edit.selection` | 사용자가 문서 일부를 선택했을 때 위 세 틀의 `{{selection}}` 에 들어가는 글 | `{{text}}` |

| 증상 | 원인 | 조치 |
|---|---|---|
| 「이 연결은 이 파일을 고치지 못합니다」 | 원본 없는 파일인데 실행기 연결이 아님, 또는 원본 있는 파일인데 파일 만들기 설정(`chat.file-create.enabled`)이 꺼짐(400 `document_edit_unsupported`) | 실행기 연결로 대화하거나, 파일 만들기 설정을 켜거나, 그 파일을 대화로 다시 만들게 한다 |
| 「파일이 정리되어 고치지 못합니다」 | 산출물 보관 기한(`aimbase.artifact.ttl-hours`)이 지나 작업 폴더 파일이 지워짐(410 `document_source_gone`) | 다시 만들게 한다. 이미 버전이 있는 파일은 저장소의 버전으로 고친다 |
| 「문서가 바뀌지 않았습니다」 | 답이 문서를 바꾸지 않았거나 바뀐 내용이 앞 버전과 같음 | 요청을 더 구체적으로 다시 보낸다 |
### 2-20. 위젯 답 읽어 주기와 음성 대화 운영 [CR-186]

위젯 사용자가 응답을 소리로 듣고(「읽어 주기」), 말로 묻고 답을 소리로 듣는(「음성 대화」) 기능입니다. API 는 API 가이드 § 35.

**필요한 것.** 읽어 주기는 테넌트의 `tts_local` 연결(맥 음성 엔진, § 2-11)이나 쓸 수 있는 OpenAI 연결이 있어야 합니다. 음성 대화는 테넌트의 활성 `stt_local` 연결(맥 받아쓰기 서버)이 있어야 하고, 그 서버의 `/stream` 이 실시간 모델(large-v3-turbo)을 올린 판이어야 합니다. 위젯 토큰 scopes 에 `chat:tts`, `chat:voice` 가 있어야 단추가 보입니다. 마스터 V89 가 `widget.allowed-scopes` 에 둘을 덧붙입니다.

**앞단 nginx.** 위젯이 붙는 주소의 nginx 에 음성 중계 경로만 웹소켓 전환을 엽니다. `/api/v1/chat/` 의 `Connection ""` 설정은 그대로 둡니다.

```nginx
location = /api/v1/chat/voice/stream {
    proxy_pass http://api:8080;
    proxy_http_version 1.1;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";
    proxy_set_header Host $host;
    proxy_set_header Origin $http_origin;
    proxy_read_timeout 90s;
}
```

`proxy_pass` 는 그 nginx 의 기존 `/api/` 경로와 같은 곳으로 둡니다. `proxy_read_timeout` 은 `widget.voice.max-utterance-seconds` 에 30초를 더한 값입니다.

**런타임 설정.** 사이드바 Super Admin 묶음 「런타임 설정」의 `widget` 분류에서 재기동 없이 바꿉니다.

| 키 | 처음 값 | 뜻 |
|---|---|---|
| `widget.tts.enabled` | true | 답 읽어 주기 사용 |
| `widget.tts.voice` | (비움) | 위젯이 읽을 목소리. 목록 목소리 id 면 맥 엔진 먼저, 그 밖의 값(`nova` 등)은 OpenAI. 비면 목록의 기본 목소리 |
| `widget.tts.speed` | 1.0 | 읽는 속도 |
| `widget.tts.max-chars` | 300 | 한 요청 글자 수 상한. 위젯이 응답을 이 길이 이하 조각으로 나눈다 |
| `widget.tts.rate-limit-per-minute` | 60 | 세션의 분당 읽기 요청 수 |
| `widget.tts.local-timeout-seconds` | 20 | 맥 엔진을 기다리는 시간. 넘으면 OpenAI 로 전환 |
| `widget.tts.stream-enabled` | false | 위젯이 소리를 만드는 대로 받을지. 맥 음성 엔진과 api 를 반영한 뒤 켠다(§ 2-11). 끄면 한 조각을 다 만든 뒤 받는 방식으로 돌아간다(CR-259) |
| `widget.voice.enabled` | true | 음성 대화 사용 |
| `widget.voice.ticket-ttl-seconds` | 30 | 입장권 유효 시간 |
| `widget.voice.max-concurrent-streams` | 3 | 동시에 열 수 있는 음성 중계 수(맥 받아쓰기 서버 하나가 감당하는 수) |
| `widget.voice.end-silence-ms` | 1200 | 말이 끝났다고 보는 조용한 시간 |
| `widget.voice.speech-level` | 0.02 | 말소리로 보는 크기(0 ~ 1). 주변이 시끄러우면 올린다 |
| `widget.voice.max-utterance-seconds` | 60 | 말 한 번의 최대 길이 |
| `widget.voice.idle-end-seconds` | 120 | 듣는 중 말이 없으면 음성 대화를 끝내는 시간 |
| `widget.voice.final-timeout-seconds` | 10 | 말이 끝난 뒤 마지막 글을 기다리는 시간 |
| `widget.voice.connect-timeout-seconds` | 30 | 받아쓰기 서버가 준비될 때까지 음성 중계가 기다리는 시간 |

**맥 서버를 다시 켰을 때.** 받아쓰기 서버는 켜진 뒤 약 10초 동안 모델을 올리고, 그동안 음성 대화는 「연결하는 중」에서 기다립니다. `GET /health` 의 `stream_loaded` 가 true 면 준비된 것입니다. 맥 음성 엔진과 받아쓰기 서버는 오래 쉬어도 첫 사용이 느려지지 않게 모델 메모리를 묶어 두므로, 두 서버가 맥 메모리를 약 6GB 늘 차지합니다.

| 증상 | 원인 | 조치 |
|---|---|---|
| 「읽어 주기」 단추가 없다 | `widget.tts.enabled` 꺼짐, 또는 위젯 토큰에 `chat:tts` 없음 | 설정을 켜고, 붙이는 앱이 scopes 를 위젯에 그대로 넘기는지 본다 |
| 「음성 대화」 단추가 없다 | `widget.voice.enabled` 꺼짐, 테넌트에 활성 `stt_local` 연결 없음, 토큰에 `chat:voice` 없음, 또는 브라우저가 WebM(Opus) 녹음을 못 함 | 연결과 scopes 를 확인한다 |
| 「읽어 드리지 못했습니다」 | 맥 엔진이 시간 한도를 넘겼고 OpenAI 연결이 없음(503 `tts_unavailable`) | 맥 엔진 상태를 보고, 필요하면 OpenAI 연결을 둔다 |
| 「음성 인식 서버에 연결하지 못했습니다」 | 맥 받아쓰기 서버가 꺼졌거나 앞단이 웹소켓 전환을 막음 | 받아쓰기 서버와 위 nginx 경로를 확인한다. 감사 로그 `VOICE_STREAM` 의 `end_reason` 을 본다 |
| 「지금은 음성 대화 자리가 없습니다」 | 열린 중계가 `widget.voice.max-concurrent-streams` 개 | 잠시 뒤 다시 하거나 상한을 올린다(받아쓰기 서버 부하를 함께 본다) |
| 말을 했는데 「잘 듣지 못했습니다」 | 받아쓴 글이 비었음 | 마이크 소리가 작으면 `widget.voice.speech-level` 을 내린다 |
| 말이 끝나기 전에 끊긴다, 또는 끝났는데 한참 기다린다 | 조용한 시간 기준이 환경에 맞지 않음 | `widget.voice.end-silence-ms` 를 늘리거나 줄인다 |

### 2-21. 위젯 데이터 첨부, 계산, 그래프, 수식 운영 [CR-183]

위젯 첨부가 엑셀(xlsx, xls), CSV, TSV, 워드(docx), 텍스트(txt, md)까지 받습니다. 엑셀, CSV, TSV 를 올리면 AI 가 계산 도구 `data_query` 로 SQL 을 돌려 값을 구하고 표와 그래프로 답합니다. 응답 안 수식도 그립니다. API 는 API 가이드 § 31.

**런타임 설정.** 사이드바 Super Admin 묶음 「런타임 설정」(분류 widget)에서 재기동 없이 바꿉니다. 위젯은 크기 상한을 위젯 설정 조회로 받아 올리기 전에 검사하므로 바꾼 뒤 위젯을 다시 열면 화면 문구의 「최대 N」 도 바뀝니다.

| 키 | 처음 값 | 뜻 |
|---|---|---|
| `widget.attachment.max-data-bytes` | 10485760 | 엑셀, CSV, TSV 한 파일 크기 상한 |
| `widget.attachment.max-text-bytes` | 10485760 | 워드, 텍스트 한 파일 크기 상한 |
| `widget.attachment.max-text-chars` | 100000 | 워드, 텍스트에서 모델에 보내는 글자 상한. 넘으면 앞부분만 보낸다 |
| `widget.data.max-rows` | 100000 | 표(시트) 하나 행 상한 |
| `widget.data.max-columns` | 200 | 표 하나 열 상한 |
| `widget.data.inline-rows` | 200 | 모든 표 행 합이 이 이하면 모델에 전체 행을 보낸다 |
| `widget.data.preview-rows` | 20 | 그보다 크면 표마다 모델에 보내는 앞 행 수 |
| `widget.data.max-result-rows` | 500 | 계산 결과 행 상한 |
| `widget.data.max-result-bytes` | 65536 | 계산 결과 크기 상한 |
| `widget.data.query-timeout-seconds` | 10 | 계산 한 번 시간 상한 |

사진과 PDF 크기 상한(`widget.attachment.max-image-bytes`, `max-pdf-bytes`), 세션당 첨부 개수, 보관 기간은 지금과 같습니다.

**프롬프트 틀.** 테넌트 「프롬프트 템플릿」 에서 고칩니다. 비활성으로 두면 그 안내가 모델에 가지 않습니다.

| 키 | 뜻 |
|---|---|
| `widget.data.guide` | 데이터 파일 요약 끝에 붙는 계산 안내. 합계, 평균, 순위 같은 값은 반드시 `data_query` 로 계산하라는 지시와 SQL 쓰는 법 |
| `widget.render.chart` | 숫자를 비교하거나 추이를 보일 때 그래프 블록을 쓰라는 안내와 블록 형식 |
| `widget.render.math` | 수식 표기 안내. 돈 표시 `$` 는 `\$` 로 쓰게 한다 |
| `widget.artifact-out` | 실행기 연결 대화에서 사용자에게 줄 파일을 작업 폴더 `./out/` 에 두라는 안내(CR-187). 이 폴더의 파일만 대화 파일 카드가 된다. 비활성이면 실행기가 직접 만든 파일이 `/tmp` 나 작업 폴더 바로 아래에 떨어져 카드가 붙지 않는다 |

**CLI 연결.** Claude CLI 연결(NATIVE, AIMBASE, HYBRID)은 대화마다 실행기가 MCP 통로 `aimbase-data` 를 붙이고 세션 번호를 머리글 `X-Aimbase-Session-Id` 로 싣습니다. 이 머리글은 CR-183 이 들어간 실행기 판부터 실리므로 실행기를 함께 바꿔야 CLI 연결에서 계산이 됩니다.

| 증상 | 원인 | 조치 |
|---|---|---|
| 「행이 너무 많습니다(최대 N행)」 | 시트 하나 행이 `widget.data.max-rows` 초과 | 시트를 나누거나 상한을 올린다 |
| 「암호가 설정된 파일은 열 수 없습니다」 | 엑셀, 워드에 열기 암호 | 암호를 풀어 다시 올린다 |
| 그래프 숫자가 엑셀 피벗과 다르다 | 모델이 `data_query` 를 부르지 않고 요약의 앞 행만 보고 답했다 | 세션 상세의 도구 실행에 `data_query` 가 있는지 본다. 없으면 `widget.data.guide` 틀이 활성인지, 요청 도구 필터가 `data_query` 를 빼지 않았는지 본다 |
| CLI 연결에서 「file not found」 | 실행기가 세션 머리글을 싣지 않는 옛 판 | 실행기를 새 판으로 바꾼다 |
| 그래프 대신 코드 블록과 「그래프를 그리지 못했습니다」 | 모델이 쓴 블록 형식이 틀렸다(계열 7개 이상, 항목 수와 값 수가 다름 등) | `widget.render.chart` 틀의 형식 안내를 확인한다 |

### 2-22. 실행기 계정 토큰과 만료 알림 [CR-196]

플랫폼 메뉴 「실행기 계정 토큰」 은 모든 테넌트의 서버 실행기 계정 폴더와 1년 토큰 상태를 한 목록으로 보여 줍니다.

- 칸은 테넌트, 실행기, 계정 폴더, 연결(그 폴더를 쓰는 연결 수), 관리(테넌트, Aimbase), 1년 토큰, 기한입니다.
- 이 목록은 실행기에 묻지 않고 마지막으로 확인해 둔 값을 보여 줍니다. 그 값은 테넌트가 연결 관리를 열 때, 토큰을 넣을 때, 매일 만료 점검 때 바뀝니다. 1년 토큰 칸 아래에 확인한 시각이 붙고, 실행기가 답하지 않았던 줄은 「실행기가 꺼져 있어 (시각) 에 마지막으로 확인한 값입니다.」 가 보입니다.
- 관리가 Aimbase 인 줄은 실행기 설정 `aimbase.runner.token-managed-by=platform`(환경변수 `AIMBASE_RUNNER_TOKEN_MANAGED_BY`)인 실행기의 폴더입니다. 기본값은 `tenant` 입니다. 운영 chaws 와 59 의 서버 실행기는 Aimbase 가 빌려준 계정 폴더를 여러 실행기가 같이 붙이므로 모두 `platform` 으로 둡니다. 소비앱이 자기 계정을 가져와 그 실행기만 붙일 때 `tenant` 로 둡니다.
- 상태 칩은 모든 줄을 토큰 상태로 가르고, 「Aimbase 관리」 는 그 위에 겹쳐 거르는 칩입니다. Aimbase 가 빌려준 계정의 기한 지남도 「토큰 기한 지남」 에 잡힙니다.
- 줄을 누르면 「1년 토큰」 창이 뜹니다. Aimbase 관리 계정도 여기서 넣습니다. 넣기는 그 테넌트로 임퍼소네이션(CR-096)해 부르고, 감사 기록에는 플랫폼 관리자가 남습니다. 관리자 로그인은 그대로입니다.
- Aimbase 관리 계정의 만료 알림 수신자는 목록 위 카드에서 고칩니다. 런타임 설정 `runner.token_expiry.emails`, `runner.token_expiry.phones` 를 바꿉니다.

**만료 알림**:

| 런타임 설정(분류 runner) | 기본값 | 뜻 |
|---|---|---|
| `runner.token_expiry.notify_days` | `30,7,1,0` | 만료 며칠 전에 알릴지. 0 은 만료 당일과 그 뒤 |
| `runner.token_expiry.emails`, `runner.token_expiry.phones` | 빈 값 | Aimbase 관리 계정의 수신자(쉼표) |
| `runner.token_expiry.email_template`, `runner.token_expiry.sms_template` | `AIMBASE_CLI_TOKEN_EXPIRY_EMAIL`, `AIMBASE_CLI_TOKEN_EXPIRY_SMS` | bp-notification 양식 코드 |

- 매일 09:00(Asia/Seoul, `aimbase.runner.token-expiry.cron`)에 모든 테넌트의 실행기에 토큰 상태를 묻습니다. 남은 날이 문턱 이하인 문턱 가운데 가장 작은 것 하나를 고르고, 같은 토큰 기한에 그 문턱으로 보낸 적이 없으면 보냅니다. 토큰을 새로 넣으면 기한이 바뀌어 다시 셉니다.
- 수신자는 계정 폴더의 관리 주체로 가릅니다. 테넌트가 넣은 계정은 그 테넌트의 수신자(§ 3-1), Aimbase 관리 계정은 위 런타임 설정입니다.
- 발송은 bp-notification 입니다(`notification.base-url`, `notification.api-key`, 시간 제한 `aimbase.runner.token-expiry.send-timeout` 기본 10초). 키가 없거나 발송이 하나라도 실패하면 보낸 기록을 남기지 않아 다음 날 다시 보냅니다.
- bp-notification 에 Aimbase 솔루션 키와 양식 둘(변수 `runner`, `account`, `expiresOn`, `daysLeft`)이 등록돼 있어야 합니다.

### 2-23. 소비앱별 운영 서버 배포와 서버 추가

소비앱마다 운영 서버를 따로 둡니다(운영 3PL 서버 `chaws`, 우진비드 AWS 서버 `wjbid`, AXOPM AWS 서버 `axopm`). LexFlow 등도 같은 방식으로 추가합니다. 소스는 하나이며, 운영 서버에는 `origin/main` 에 병합된 커밋만 배포합니다. 개발기 59 는 이 방식이 아니라 맥 작업 폴더를 빌드합니다.

| 순번 | 파일 | 내용 |
|---|---|---|
| 1 | `deploy.sh` | 배포 입구. `<서버>-<대상>` 형식의 이름이면 아래 배포 순서를 실행합니다 |
| 2 | `deploy/release.sh` | 모든 운영 서버가 함께 쓰는 배포 순서 |
| 3 | `deploy/servers/<서버>.sh` | 서버별 값과 배포 전 확인 |
| 4 | `docker-compose.<서버>.yml` | 서버별 컨테이너 구성. 서버에는 `docker-compose.yml` 로 둡니다 |

**배포 명령**: `<서버>_COMMIT=<main 커밋> ./deploy.sh <서버>-<대상>`. 예: `CHAWS_COMMIT=origin/main ./deploy.sh chaws-be`

| 순번 | 대상 | 배포 내용 |
|---|---|---|
| 1 | (비움) | 서버 파일의 `GROUP` 에 적힌 대상을 차례로 배포. 예: `./deploy.sh wjbid` |
| 2 | `be` | api. 서버 파일의 `BASE_SERVICES` 를 먼저 기동하고 `SEND_FILES` 도 서버 `build/` 에 둡니다 |
| 3 | `agent`, `agent-<이름>` | 실행기 `aimbase-agent`, `aimbase-agent-<이름>` |
| 4 | `tts`, `sandbox` | `tts-sidecar`, `skill-sandbox` |
| 5 | `bootstrap` | `SEND_FILES` 만 서버 `build/` 에 둡니다. 서비스는 다시 생성하지 않습니다 |
| 6 | `init` | 서버 파일의 `server_init`. 처음 한 번 폴더와 비밀값 파일을 생성합니다 |
| 7 | `compose` | 이미지를 만들지 않고 compose 만 그 커밋 것으로 바꾼 뒤, 서버에 컨테이너가 있는 서비스 가운데 설정이 바뀐 것을 다시 생성합니다. 컨테이너가 없는 서비스는 띄우지 않습니다(CR-242) |
| 8 | 그 밖 | compose 서비스 이름 그대로 |

**배포 순서**(서비스 하나):

1. 서버 파일의 `server_check` 로 비밀값 파일과 키를 확인합니다. 빠진 것이 있으면 배포하지 않습니다.
2. 지정한 커밋이 `origin/main` 에 있는지 확인하고, 그 커밋을 별도 worktree(`~/.cache/aimbase-<서버>-build`)에 체크아웃합니다.
3. 그 커밋의 compose 에서 서비스의 `build` 설정을 읽어 재료를 전송합니다. context 가 `./build/backend` 이면 그 모듈의 jar 와 Dockerfile, `./build/<폴더>` 이면 그 커밋의 `<폴더>` 파일입니다.
4. compose 를 서버에 반영합니다. 이전 파일은 `deploy-backup/` 에 보관합니다.
5. 그 서비스 컨테이너가 쓰는 이미지에 `pre-<서비스>-<시각>` 태그를 붙이고 되돌리기 명령을 출력합니다. 그 서비스의 옛 태그는 `PRE_IMAGE_KEEP`(기본 1)개만 남기고 지웁니다(§ 2-10 되돌리기 이미지 정리).
6. 도커 디스크 여유를 보고 서버에서 이미지를 빌드합니다(아래 디스크 확인). 서버 파일에 `server_before_up` 이 있으면 실행한 뒤 그 서비스만 다시 생성합니다(`--no-deps`).
7. `healthy` 를 확인한 뒤 서비스와 커밋을 `deploy-backup/deployed.log` 에 기록합니다.

**디스크 확인**(CR-242, `scripts/build-with-disk-check.sh`): 운영 서버 도커 디스크에는 운영 DB 와 Kafka 도 있어 이미지를 만들다 디스크가 차면 운영 DB 가 멈춥니다(2026-12-13 chaws).

- 빌드 전: 빌드 뒤 예상 사용률이 `BUILD_DISK_MAX_PCT`(기본 85, 운영 서버 디스크 경보와 같음)를 넘으면 빌드 캐시를 지우고 다시 봅니다. 그래도 넘으면 이미지를 만들지 않고 배포를 멈춥니다. 컨테이너는 그대로입니다. 빌드 캐시는 서버 전체 것이라 같은 서버 운영 3PL 의 다음 빌드가 캐시 없이 돌 수 있습니다. 빌드가 더 쓰는 양은 지금 이미지 크기(`docker image ls` 의 SIZE)의 `BUILD_DISK_IMAGE_TIMES`(기본 1)배로 봅니다. 검색 서버 이미지(12.2GB)를 캐시 없이 만들 때 실측 11.5GB 를 더 썼습니다.
- 빌드 중: 5초마다 여유를 재 사용률이 `BUILD_DISK_STOP_PCT`(기본 95)를 넘으면 빌드를 끊고 빌드 캐시를 지웁니다. 지금 도는 서비스는 그대로입니다.
- 기록: 빌드 전, 빌드 중 가장 적었던, 빌드 뒤 여유를 서버 `deploy-backup/build-disk.log` 에 남깁니다. 빌드 전에 멈춘 것도 남습니다.
- 멈췄을 때: 안 쓰는 이미지를 지우거나 도커 디스크를 늘린 뒤 다시 배포합니다. 값을 바꿀 때는 `BUILD_DISK_IMAGE_TIMES=1 CHAWS_COMMIT=<main 커밋> ./deploy.sh chaws-rag-pipeline` 처럼 앞에 줍니다. 빌드 중 멈춤 선은 그대로 지켜집니다.

**서버 파일 값**:

| 순번 | 값 | 내용 |
|---|---|---|
| 1 | `LABEL` | 안내에 쓰는 서버 이름 |
| 2 | `HOST`, `HOST_KEY` | ssh 접속 계정과 주소, 열쇠 파일 |
| 3 | `HOST_DIR` | 서버의 Aimbase 폴더 |
| 4 | `COMPOSE` | 저장소의 compose 파일 이름 |
| 5 | `GROUP` | 대상을 비웠을 때 배포할 대상과 순서 |
| 6 | `BASE_SERVICES` | api 배포 전에 기동해 둘 서비스(DB, Redis, 문서 해석기 등) |
| 7 | `SEND_FILES` | api 배포와 `bootstrap` 때 서버 `build/` 에 둘 파일 |
| 8 | `server_check` | 서비스별 배포 전 확인. `srv_require "<확인 명령>" "<안내>"` 로 기재합니다 |
| 9 | `server_init` | 처음 한 번 실행할 준비 작업(없어도 됩니다) |
| 10 | `server_before_up` | 이미지를 빌드한 뒤 컨테이너를 다시 생성하기 전에 서버에서 할 작업(없어도 됩니다). 예: `wjbid` 실행기의 Codex 계정 폴더 소유자 맞추기(CR-210) |

**새 소비앱 서버 추가**:

1. 서버에 Docker 와 Docker Compose 를 설치하고, ssh 접속 계정과 Aimbase 폴더를 준비합니다.
2. `docker-compose.<서버>.yml` 을 작성합니다. 배포하는 서비스에는 `image` 와 `build`(context, dockerfile)를 기재합니다. `chaws`, `wjbid` 의 compose 를 참고합니다.
3. `deploy/servers/<서버>.sh` 를 작성합니다. 값의 뜻은 `deploy/servers/chaws.sh` 에 있습니다.
4. 서버에 비밀값 파일을 작성합니다(§ 2-9).
5. 두 파일을 `dev` 에 병합해 확인한 뒤 `main` 에 병합합니다.
6. `<서버>_COMMIT=origin/main ./deploy.sh <서버>` 로 배포합니다(`server_init` 이 있으면 `<서버>-init` 을 먼저 실행).
7. 테넌트를 생성하고(§ 2-1) 실행기 계정을 등록합니다(§ 2-22). 그 소비앱 담당 인계서는 `docs/인계/` 에 작성합니다.

### 2-24. 소비앱 회사 준비 키와 공용 실행기 [CR-217]

회사마다 테넌트를 두는 소비앱(bp-office)이 회사 테넌트를 스스로 만들고 회사 관리자 계정으로 AI 를 쓰게 하는 준비입니다. 소비앱 하나에 한 번씩 합니다. 소비앱 쪽 순서는 API 가이드 § 43 입니다.

**1. 회사 준비 키 발급** (SUPER_ADMIN)

```bash
curl -X POST /api/v1/platform/api-keys \
  -H "Authorization: Bearer {admin_token}" \
  -d '{"name": "bp-office 회사 준비", "domainApp": "bp_office", "scope": {"tenant_prepare": true}}'
```

- `tenantId` 를 넣으면 400 `tenant_prepare_key_has_tenant` 입니다
- 키 원문은 이 응답에서 한 번만 나옵니다. 소비앱 서버의 비밀값으로만 둡니다

**2. 공용 실행기 지정** (SUPER_ADMIN)

```bash
curl -X PUT /api/v1/platform/app-shared-runners/bp_office/cli-runner-bp-office \
  -H "Authorization: Bearer {admin_token}" \
  -d '{"host_tenant_id": "bp_office", "runner_api_key": "<그 실행기의 AIMBASE_RUNNER_API_KEY>"}'
```

- 회사 테넌트의 CLI 연결이 `agent_name` 실행기를 자기 테넌트에서 못 찾으면 이 지정으로 host 테넌트의 실행기를 씁니다
- 목록 `GET /api/v1/platform/app-shared-runners`(실행기 키는 싣지 않음), 지우기 `DELETE` 같은 경로
- 회사 요청에 실리는 도구 토큰의 기한은 런타임 설정 `cli.shared-runner.mcp-token-ttl-hours`(기본 24)

**3. 실행기 회사 계정 폴더**

- bp-office 실행기(`aimbase-agent-bp-office`, CR-256 부터 개발기는 `aimbase-agent-vmr-ai-office`)에 `./company-accounts:/home/appuser/.company-accounts` 를 붙입니다. `./deploy.sh agent-bp-office`(개발기는 CR-256 부터 `agent-vmr-ai-office`) 가 `claude`, `codex` 기준 폴더를 실행 계정 소유로 만듭니다
- 회사 폴더 `claude/<회사 ID>`, `codex/<회사 ID>` 는 실행기가 700 으로 만들고, 회사 테넌트를 지우면 같이 지웁니다
- 회사 폴더의 토큰 넣기와 Codex 로그인은 `AIMBASE_RUNNER_TOKEN_MANAGED_BY=platform` 이어도 회사가 합니다. 실행기 공용 계정 폴더는 그대로 플랫폼만 바꿉니다
- 플랫폼 「실행기 계정 토큰」 화면(§ 2-22)에 회사 폴더 줄도 보입니다

**4. CLI 사용 테넌트 설정**

- 런타임 설정 `llm.anthropic-cli.enabled-tenants` 에 없는 테넌트는 기본 CLI 연결 찾기와 연결 시험에서 CLI 를 쓰지 않습니다. 회사 테넌트가 늘 때마다 넣지 않으려면 값을 `*` 로 둡니다

**점검**

- 정지(`POST /api/v1/app-tenants/{id}/suspend`)는 소비앱이 합니다. 정지한 회사의 키는 403 `tenant_suspended`
- 회사 사이 격리: 회사 A 키로 B 의 자료가 보이지 않고, 공용 실행기의 회사 A CLI 가 부르는 Aimbase 도구는 A 자료만 봅니다

### 2-25. AXOPM AWS 서버 [CR-221]

AXOPM 상용 서버(13.125.153.225, `/opt/axopm/aimbase`)의 Aimbase 입니다. AXOPM 앱과 같은 서버에서 돌고, DB(pgvector)와 Redis 는 AXOPM 쪽 `/opt/axopm/infra` 의 것을 같이 씁니다. 테넌트는 `axopm_companyA` 와 AXFLOW 시험용 `axflow_dev`(CR-264) 둘이고, 관리 화면과 스킬 실행 컨테이너는 두지 않습니다. ssh 는 사무실 IP 에서만 열립니다.

| 순번 | 항목 | 내용 |
|---|---|---|
| 1 | 배포 파일 | `deploy/servers/axopm.sh`, `docker-compose.axopm.yml`. 대상 이름은 `axopm-init`, `axopm-rag-pipeline`, `axopm-be`, `axopm-agent`, `axopm-bootstrap` |
| 2 | 서비스 | `rag-pipeline`(지식 검색과 색인의 임베딩), `api`, `aimbase-agent`(실행기 `cli-runner-axopm`) |
| 3 | 앱이 부르는 주소 | `http://host.docker.internal:8280`. api 는 `127.0.0.1:8280`, `172.17.0.1:8280` 에만 열립니다 |
| 4 | 비밀값 | `api.env`, `rag.env`, `agent.env`. `axopm-init` 이 서버에서 만들고, DB 비밀번호는 `/opt/axopm/infra/.env` 의 `POSTGRES_PASSWORD` 를 읽습니다. 토큰 만료 알림 열쇠 `NOTIFICATION_API_KEY` 는 이전 스크립트가 59 `.env` 의 값을 넣습니다(알림 서버 `http://59.8.160.12:8185`) |
| 5 | Redis | AXOPM 앱과 같은 인스턴스라 Aimbase 는 1번 DB 를 씁니다 |
| 6 | 플랫폼 관리자 | `platform-admin@aimbase.local`. 비밀번호는 서버 `secrets/admin-password` |
| 7 | 테넌트 자료 | 59.8.160.12 에서 `scripts/axopm-tenant-copy.sh` 로 옮겼습니다. 이력은 서버 `deploy-backup/tenant-copy.log` |
| 8 | 코치 DB 접속값 [CR-222] | `agent.env` 의 `AXOPM_DB_HOST`(host.docker.internal), `AXOPM_DB_PORT`(3306), `AXOPM_DB_USER`(axopm_coach_ro), `AXOPM_DB_PASSWORD`, `AXOPM_DB_NAME`(axopm). 실행기가 띄우는 CLI 가 이 환경변수를 물려받고, 코치 연결 지시문은 변수 이름만 적어 `os.environ` 으로 읽게 합니다. 비밀번호는 `secrets/axopm-coach-db-password` 에 두고 AXOPM MariaDB 계정과 같은 값입니다. 지시문에 비밀번호를 글로 적지 않습니다. 실행기 기록과 대화 기록에 그대로 남습니다 |

**처음 세우는 순서**:

1. `./deploy.sh axopm-init` 으로 폴더와 비밀값 파일을 만듭니다.
2. `AXOPM_COMMIT=origin/main ./deploy.sh axopm-rag-pipeline`, 이어서 `axopm-be`. 문서 해석기 이미지는 처음 빌드에 시간이 걸립니다.
3. `ACCOUNT=<계정 폴더> scripts/axopm-tenant-copy.sh` 로 59 의 `axopm_companyA` 를 옮깁니다. 앱 정식 연동키와 관리 도구 키, 연결, 지식 소스, 워크플로우 ID 가 그대로라 앱은 주소만 바꿉니다. 실행기 전용 키는 이때 이 서버에서 발급해 `agent.env` 에 넣습니다.
4. `AXOPM_COMMIT=origin/main ./deploy.sh axopm-agent` 로 실행기를 올립니다.
   실행기를 올리기 전에 `agent.env` 에 코치 DB 접속값 다섯(위 표 8)을 서버 안에서 적습니다.
5. 실행기 계정에 1년 토큰을 넣습니다(§ 2-22). 사람이 칩니다.
   ```bash
   ssh -t -i ~/.ssh/axopm-prod.pem ubuntu@13.125.153.225 'cd /opt/axopm/aimbase && bash build/chaws-bootstrap.sh token aimbase-agent <계정>'
   ```
6. 앱 정식 연동키로 CLI 연결(형식답) 대화를 한 번 불러 답이 오는지 봅니다.

**AXFLOW 실행기** [CR-264]: 테넌트 `axflow_dev` 는 실행기 `cli-runner-axflow-dev`(서비스 `aimbase-agent-axflow-dev`)를 따로 씁니다. 배포는 `AXOPM_COMMIT=origin/main ./deploy.sh axopm-agent-axflow-dev`, 비밀값은 서버 `agent-axflow-dev.env`, 계정 폴더는 `claude-accounts-axflow-dev/axflow01` 입니다. 1년 토큰은 2027-12-26 에 만료되며 다시 넣을 때 아래 명령을 사람이 실행합니다.

```bash
ssh -t -i ~/.ssh/axopm-prod.pem ubuntu@13.125.153.225 'cd /opt/axopm/aimbase && bash build/chaws-bootstrap.sh token aimbase-agent-axflow-dev axflow01'
```

**테넌트 다시 맞추기**: `scripts/axopm-tenant-copy.sh` 는 다시 돌릴 수 있습니다. AXOPM 앱이 아직 59 Aimbase 를 부르는 동안 59 에 쌓인 대화, 실행 기록, 색인을 맞출 때 씁니다. 앱이 이 서버를 부르기 시작한 뒤에는 이 서버가 원본이므로 돌리지 않습니다. 돌리면 그 사이 이 서버에 쌓인 자료가 59 것으로 덮입니다.

**관리 API**: 관리 화면이 없으므로 ssh 터널로 부릅니다. `ssh -L 18280:127.0.0.1:8280 -i ~/.ssh/axopm-prod.pem ubuntu@13.125.153.225` 뒤 `http://127.0.0.1:18280/api/v1/...`.

| 증상 | 확인 |
|---|---|
| CLI 연결이 「실행기를 찾지 못함」 | 실행기 기록의 `Aimbase registration` 줄. 403 이면 `agent.env` 의 실행기 전용 키가 이 서버 master 에 없는 것 |
| 코치 답이 AXOPM 자료를 못 읽음 | 실행기 컨테이너에 `AXOPM_DB_` 환경변수 다섯이 있는지(`docker exec aimbase-aimbase-agent-1 env` 를 이름만 걸러 봅니다), `secrets/axopm-coach-db-password` 가 AXOPM MariaDB 읽기 전용 계정 비밀번호와 같은지. `agent.env` 를 고치면 실행기를 다시 만들어야 반영됩니다 |
| 지식 검색이 비어 있음 | `rag-pipeline` 이 healthy 인지. 처음 검색 때 임베딩 모델을 받습니다(볼륨 `hf-cache`) |

### 2-26. 위젯 조회 위임 [CR-233]

붙이는 앱이 위젯 토큰에 조회 위임 값을 실어 보내면 AI 도우미가 그 앱 API 를 부를 때만 Aimbase 서버가 값을 머리글로 붙인다. 테넌트에 아래 둘을 둔다.

| 순번 | 연결 | 설정 |
|---|---|---|
| 1 | 위임 대상 연결(`type` `HTTP`) | config `baseUrl`(Aimbase 서버에서 닿는 앱 API 주소), `delegation.header`(앱이 받는 머리글 이름), `delegation.methods`(없으면 `["GET"]`). 머리글 이름은 Authorization, Proxy-Authorization, Cookie, Host, Content-Length 를 쓸 수 없다. `auth` 는 두지 않는다. 위임이 실린 호출에는 싣지 않는다 |
| 2 | AI 도우미 연결 | API 연결이거나 Claude CLI 연결(`anthropic-cli`, `tool_mode` `AIMBASE`). config `exposed_tools` 에 `http_request` 만 둔다. Codex 연결과 `NATIVE`, `HYBRID` 연결은 위임 토큰에 쓸 수 없다 |

```json
{ "baseUrl": "http://office-api:8080", "delegation": { "header": "X-Office-Delegation", "methods": ["GET"] } }
```

붙이는 앱 화면 주소를 `widget.allowed-origins` 에 넣는다(§ 2-5). 앱은 토큰 발급 때 `connection_ids` 에 2번 연결 ID 를, `delegation.connection_id` 에 1번 연결 ID 를 보낸다(API 가이드 § 44). 한 대화에서 앱 여러 곳을 조회하면 1번 연결을 앱마다 두고 앱은 `delegations` 로 함께 보낸다(CR-258).

- 위임 값은 Redis `widget:dlg:*` 에 토큰 기한만큼만 있다. Redis 를 비우면 열린 위젯 대화는 401 `widget_delegation_missing` 을 받고, 화면을 새로 열면 다시 된다
- 위임이 실린 호출의 감사 기록에서 위임 머리글 값은 가린다
- 위임 대화는 2번 연결의 `exposed_tools` 밖 도구를 실행하지 않는다. CLI 실행기가 서버 도구 목록을 다 보여 줘도 도구 실행 관문이 막는다(api 기록 `CR-233 위임 대화에서 연결 밖 도구를 막음`)
- 2번 연결의 `exposed_tools` 를 늘리면 위임 대화가 쓰는 도구도 늘어난다. 늘리기 전에 그 도구가 위임 대상 밖 자료를 읽지 않는지 본다

---

### 2-27. 회의 듣기와 맥 구간 암호화 [CR-247]

붙이는 앱의 서버가 회의 소리를 웹소켓으로 넘기면 맥 받아쓰기 서버가 말한 사람별 확정 글을 돌려줍니다. 앱은 담당자 목소리 특징값을 미리 만들어 둡니다. API 는 API 가이드 § 45.

**필요한 것.** 테넌트에 사용 중인 `stt_local` 연결이 있고, 그 받아쓰기 서버가 `/meeting`, `/speaker-embedding` 이 있는 판(목소리 모델 `speechbrain`, `GET /health` 의 `speaker_loaded` true)이어야 합니다. 마스터 V102 가 아래 설정 키를 넣습니다.

**맥 구간 암호화.** 받아쓰기 서버와 음성 엔진은 평문 포트 옆에 TLS 포트를 엽니다(받아쓰기 8292, 음성 엔진 8392).

1. 각 서버의 `deploy/install-mac.sh` 를 돌리면 인증서가 없을 때만 자체 서명 인증서를 `certs/` 에 만들고 `tls_cert_sha256: <64자>` 를 찍습니다. 이미 있으면 그대로 둡니다.
2. 공유기 포트 전달 8292, 8392 를 맥으로 둡니다.
3. 연결 config 의 `base_url` 을 `https://<공유기 주소>:8292`(음성 엔진은 8392)로 바꾸고 `tls_cert_sha256` 에 1번 값을 넣습니다. Aimbase 는 그 인증서만 믿고 이름 검사는 하지 않습니다. 지문이 있는데 `base_url` 이 http 면 연결 설정 오류로 붙지 않습니다.
4. 그 맥 서버를 쓰는 연결을 모두 옮긴 뒤 평문 포트 전달(8291, 8391)을 닫습니다.
5. 접속할 수 있는 주소를 맥 방화벽으로 제한합니다. `deploy/mac-voice-firewall/` 의 파일을 맥에 두고 `sudo bash install.sh` 를 실행합니다. 허용 주소는 `rules.pf` 의 `allowed` 에 있고, Aimbase 서버가 늘거나 주소가 바뀌면 여기에 더한 뒤 `install.sh` 를 다시 실행합니다. 해제는 `sudo bash uninstall.sh` 입니다. 지금 맥은 개발기, 운영(chaws), 내부망만 허용합니다(`~/Server/voice-firewall/`).

인증서를 다시 만들면 지문이 바뀌므로 그 맥 서버를 쓰는 모든 연결의 `tls_cert_sha256` 을 같이 바꿉니다.

**맥이 켜질 때 자동으로 시작.** [CR-254] 받아쓰기 서버와 음성 엔진을 시스템 서비스로 등록하면 맥이 꺼졌다 켜졌을 때 로그인하지 않아도 8292, 8392 가 응답합니다. 두 서버는 사용자 계정으로 실행됩니다.

1. `deploy/mac-voice-servers/` 를 맥의 `~/Server/voice-autostart/` 에 두고 회의가 없는 때에 `sudo bash ~/Server/voice-autostart/install.sh` 를 실행합니다. 서버마다 잠깐 멈추고, 끝나면 멈춘 시간을 보여 줍니다. 열린 연결이 있으면 바꾸지 않고 끝나며, 확인에 실패하면 스스로 되돌립니다.
2. 마지막에 정전 뒤 전기가 들어오면 맥을 스스로 켤지 묻습니다. 답하지 않으면 그대로 둡니다.
3. 맥을 다시 켜 확인할 때는 로그인 화면에서 3분쯤 둔 뒤 로그인해 `bash ~/Server/voice-autostart/check.sh` 를 실행합니다. 두 서버가 로그인 전에 준비됐는지 알려 줍니다.
4. 로그인할 때 켜지는 등록으로 되돌리려면 `sudo bash ~/Server/voice-autostart/uninstall.sh` 를 실행합니다.

맥에서 다른 작업이 많아도 받아쓰기와 음성이 늦어지지 않도록 두 서버의 처리 우선순위를 일반 앱과 같게 둡니다(`ProcessType` `Interactive`) [CR-263]. 이미 등록한 맥은 위 1번을 다시 실행해야 적용됩니다.

말한 뒤 글이 늦게 나오면 `~/Server/transcribe-sidecar/logs/sidecar.log` 의 `[CR-263]` 줄을 봅니다. 확정 글마다 말끝 소리가 도착한 때부터 감지, 인식 시작과 끝, 전송까지 걸린 초와 그때 맥의 1분 부하가 있습니다. 「밀린 소리」 가 크면 맥이 바빠 소리를 제때 처리하지 못한 것입니다.

디스크 암호화(FileVault)를 켠 맥은 로그인 전에 사용자 폴더를 열 수 없어 로그인해야 켜집니다.

**앞단 nginx.** 앱 서버가 앞단 nginx 를 거쳐 붙으면 회의 경로도 웹소켓 전환을 엽니다. 같은 도커 망 안에서 api 로 바로 붙으면 필요 없습니다.

```nginx
location ~ ^/api/v1/speech/meetings/[A-Za-z0-9_-]+/stream$ {
    proxy_pass http://api:8080;
    proxy_http_version 1.1;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";
    proxy_set_header Host $host;
    proxy_read_timeout 120s;
}
```

`proxy_read_timeout` 은 `meeting.stream.idle-timeout-seconds` 보다 길게 둡니다. 서버가 `meeting.stream.ping-seconds` 마다 ping 을 보내므로 조용한 회의도 끊기지 않습니다.

**런타임 설정.** 사이드바 Super Admin 묶음 「런타임 설정」의 「회의 듣기」, 「목소리 특징값」 묶음에서 재기동 없이 바꿉니다.

| 키 | 처음 값 | 뜻 |
|---|---|---|
| `meeting.stream.enabled` | true | 회의 듣기 사용 |
| `meeting.stream.max-concurrent` | 2 | 서버 전체 동시 회의 수. 위젯 음성 대화 상한과 따로 센다 |
| `meeting.stream.max-seconds` | 10800 | 회의 연결 하나의 최대 길이 |
| `meeting.stream.resume-seconds` | 300 | 끊긴 회의의 말한 사람 정보를 두는 시간 |
| `meeting.stream.connect-timeout-seconds` | 30 | 받아쓰기 서버가 준비될 때까지 기다리는 시간 |
| `meeting.stream.final-timeout-seconds` | 30 | `end` 뒤 마지막 글을 기다리는 시간 |
| `meeting.stream.ping-seconds` | 15 | 앱 쪽에 ping 을 보내는 간격 |
| `meeting.stream.idle-timeout-seconds` | 30 | 이 동안 pong, 글, 소리가 하나도 없으면 끊긴 것으로 보고 닫음 |
| `meeting.speaker.same-threshold` | 0.60 | 같은 말한 사람으로 보는 가까움 하한. 낮추면 한 사람으로 묶이고 높이면 새 키가 는다 |
| `meeting.speaker.person-threshold` | 0.50 | 등록 목소리로 보는 가까움 하한 |
| `meeting.speaker.min-segment-ms` | 1000 | 이보다 짧은 마디는 앞 마디의 말한 사람을 잇는다 |
| `speaker.enroll.min-speech-seconds` | 8 | 목소리 특징값 만들기의 최소 말소리 |
| `speaker.enroll.max-file-mb` | 25 | 목소리 특징값 만들기 파일 상한 |
| `speaker.enroll.timeout-seconds` | 120 | 목소리 특징값 만들기에서 받아쓰기 서버 답을 기다리는 시간 |

| 증상 | 원인 | 조치 |
|---|---|---|
| 핸드셰이크 503 `meeting_stt_unavailable` | 테넌트에 사용 중인 `stt_local` 이 없거나, 지문이 있는데 `base_url` 이 http, 지문 모양이 틀림 | 연결 config 를 본다 |
| 연결 뒤 1011 `upstream`, 특징값 503 | 받아쓰기 서버가 꺼졌거나 준비 중, 공유기 포트 전달 없음, 맥 방화벽의 허용 주소에 없음, 인증서 지문이 다름 | `GET /health` 와 지문을 본다. 감사 로그 `MEETING_STREAM` 의 `end_reason`(`connect_failed`, `upstream_closed`) |
| 4429 `meeting_limit` | 동시 회의 수 상한 | 맥 부하를 보고 `meeting.stream.max-concurrent` 를 정한다 |
| 확정 글이 늦다 | 회의, 위젯 음성, 특징값, 긴 녹음이 맥 하나에서 차례로 돈다 | 동시 회의 수를 줄이거나 긴 녹음을 회의 없는 때로 미룬다 |
| 한 사람이 여러 키로 갈린다 | 짧은 마디의 특징값이 흔들림 | `meeting.speaker.same-threshold` 를 조금 낮춘다 |

---

### 2-28. 소비앱 실행기와 연결 이름 바꾸기(bp-office 에서 vmr-ai-office) [CR-256]

bp-office 가 vmr-ai-office(AI 오피스)와 vmr-office(부메랑 오피스)로 나뉘면서 Aimbase 의 실행기와 연결 이름을 vmr 앞머리로 바꿉니다. 테넌트 `bp_office`, 소비앱 키와 회사 준비 키(`secrets/bp-office-*`), 지식 자료와 작업 세션의 앞머리는 그대로 둡니다.

| 대상 | 옛 이름 | 새 이름 |
|---|---|---|
| 실행기와 컨테이너 | `cli-runner-bp-office`, `aimbase-agent-bp-office` | `cli-runner-vmr-ai-office`, `aimbase-agent-vmr-ai-office` |
| 업무 연결과 묶음 | `cli-runner-bp-office-<계정>`, `-001`, `-rr`, `-codex-001`, `-codex` | `cli-runner-vmr-ai-office-` 같은 꼴 |
| AI 도우미 | `bp-office-ai-assistant`, `-<계정>`, `-rr` | `vmr-ai-office-ai-assistant` 같은 꼴 |
| 회의 도우미 | `bp-office-conference-<계정>`, `-rr` | `vmr-ai-office-conference-` 같은 꼴 |
| AI 오피스 조회 위임 | `bp-office-api` | `vmr-ai-office-api` |
| 공용 실행기 지정 | `bp_office / cli-runner-bp-office` | `bp_office / cli-runner-vmr-ai-office` |

부메랑 오피스의 조회 위임 연결(`vmr-office-api`, `vmr-office-conference-api`)과 두 앱의 작업 정의는 소비앱이 만듭니다.

**순서**(서버 폴더에서 `bash build/chaws-bootstrap.sh <단계> vmr-ai-office`). 옛 실행기와 새 실행기를 같이 두고, 소비앱 확인이 끝난 뒤 옛 것을 지웁니다.

| 순번 | 할 일 | 비고 |
|---|---|---|
| 1 | `copy-accounts` | 옛 실행기 계정 폴더를 새 폴더로 복사. 59 는 Codex 계정 폴더 하나, chaws 는 Claude, Codex, 회사 계정 폴더와 `agent-vmr-ai-office.env` |
| 2 | 새 실행기 배포 | 59 `./deploy.sh agent-vmr-ai-office`, chaws `./deploy.sh chaws-agent-vmr-ai-office`(실행 직전 승인) |
| 3 | `connections` | 업무 연결과 묶음, Codex 연결과 묶음 |
| 4 | `assistant < ai-assistant-instructions.md` | 조회 위임 연결, AI 도우미 연결과 묶음. 안내문은 vmr-ai-office 의 파일. 단독 연결 계정은 `ASSISTANT_ACCOUNT` |
| 5 | `conference` | 회의 도우미 연결과 묶음 |
| 6 | `prepare` | 공용 실행기 지정 추가. 다른 회사의 연결은 소비앱이 새 실행기 이름으로 만듭니다 |
| 7 | `smoke` | 업무 묶음과 Codex 묶음 응답 |
| 8 | 옛 실행기, 연결, 묶음, 작업 정의 삭제 | 소비앱 확인 뒤, 진행 중인 AI 작업이 없을 때 |

개발기 59 는 2026-12-21 에 8번까지 마쳤습니다. 옛 연결 16, 묶음 4, 공용 실행기 지정을 지우고, 작업 정의 48은 비활성으로 두었으며(실행 기록은 남습니다) 옛 실행기 등록은 해제했습니다. 지운 행은 `deploy-backup/cr256-<일시>/` 에 남깁니다. 개발기 배포 대상에서도 `aimbase-agent-bp-office` 와 `./deploy.sh agent-bp-office` 를 뺐습니다. 운영 chaws 의 옛 실행기 정의는 운영 반영 뒤에 뺍니다.

Codex(ChatGPT 구독) 로그인 파일은 복사하면 두 폴더가 같은 갱신 토큰을 갖습니다. 두 실행기를 같이 두는 동안 Codex 작업은 새 연결로만 보내고, 새 폴더 로그인이 끊기면 `codex-login vmr-ai-office` 로 다시 로그인합니다.

---

## 3. 테넌트 관리 (ADMIN)

테넌트 관리자가 Aimbase UI에서 수행하는 설정 작업입니다.

### 3-1. Connection (LLM·HTTP 연결) 관리

LLM 프로바이더(Anthropic, OpenAI, Ollama 등) 및 외부 어댑터(HTTP, SEARCH 등) 연결을 등록합니다. `type` 컬럼으로 구분되며 자유 문자열(e.g., `LLM`, `HTTP`, `SEARCH`).

**UI 경로**: Connections

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /connections` | type 필터 가능 |
| 생성 | `POST /connections` | LLM/Write/Notification 어댑터 |
| 상세 | `GET /connections/{id}` | 설정 상세 |
| 수정 | `PUT /connections/{id}` | 키, 모델 변경 |
| 삭제 | `DELETE /connections/{id}` | 연결 제거 |
| 테스트 | `POST /connections/{id}/test` | 연결 상태 확인. 회사 시스템 DB 연결은 실제로 접속해 쓰기 권한까지 본다 |
| 끄기 | `POST /connections/{id}/disable` | 회사 시스템 DB 연결만. 설정과 비밀번호를 두고 AI 조회와 시험을 막는다(CR-245) |
| 다시 켜기 | `POST /connections/{id}/enable` | 끈 회사 시스템 DB 연결을 저장된 비밀번호 그대로 다시 쓴다(CR-245) |

**회사 시스템 DB 연결 (CR-215)**: 소비앱의 회사가 AI 에게 읽게 할 업무 DB 읽기 계정이다. `type` `DATABASE`, `adapter` `postgresql`, config `host`, `port`, `database`, `username`, `password`. 화면과 API 응답의 비밀번호는 `***` 이고, 화면에서 저장해도 저장된 비밀번호가 그대로다. 주소, 포트, DB 이름, 계정을 바꾸면 비밀번호를 다시 넣어야 한다. 시험 결과 `writable: true` 면 그 계정에서 `write_privileges` 의 권한을 거둔다. 조회 시한과 최대 행 수는 플랫폼 설정 `company-db.connect-timeout-seconds`(5), `company-db.query-timeout-seconds`(30), `company-db.max-rows`(500) 이다. 시험이 실패하면 `reason_code` 로 볼 곳을 가른다(CR-241): UNREACHABLE 은 주소, 포트, 방화벽, AUTH_FAILED 는 계정과 비밀번호, DB_NOT_FOUND 는 DB 이름, NO_CONNECT_PRIVILEGE 는 그 DB 의 CONNECT 권한, CONFIG_INVALID 는 연결 설정, PRIVILEGE_CHECK_FAILED 는 권한 조회를 막은 카탈로그 권한이다. UNKNOWN 이면 api 기록의 `Company DB ... failed` 줄에 남은 SQLState 를 본다. 회사 시스템을 잠시 막을 때는 연결을 지우지 말고 끈다(CR-245). 끈 연결은 `enabled: false` 로 보이고 설정과 비밀번호가 그대로라 다시 켤 때 비밀번호를 다시 넣지 않는다. 끈 연결의 AI 조회는 `CONNECTION_DISABLED` 도구 오류, 시험은 409 `connection_disabled` 다. 끄고 켠 기록은 감사 기록 `connection_disable`, `connection_enable` 에 남는다.

**LLM Connection 생성 예시**:

```json
{
  "name": "Claude Sonnet",
  "type": "LLM",
  "provider": "ANTHROPIC",
  "config": {
    "apiKey": "sk-ant-...",
    "model": "claude-sonnet-4-20250514",
    "maxTokens": 4096
  }
}
```

> **권장**: Connection 생성 후 반드시 `test` API로 연결 상태를 확인하세요.

**키를 서버 환경변수에 두는 LLM 연결** [CR-165]:

키 값을 테넌트 DB 와 연결 조회 응답에 싣지 않으려면 서버 `.env` 에 값을 두고 `config` 에는 변수 이름만 `apiKey_env` 로 둔다. `apiKey` 에 값이 있으면 그것이 먼저다. 연결 만들기, 연결 시험, 음성 합성(`POST /api/v1/speech/tts`)이 같은 순서로 키를 읽는다.

```json
{
  "id": "openai-tts-001",
  "name": "OpenAI 음성 합성",
  "adapter": "OpenAI",
  "type": "llm",
  "config": { "apiKey_env": "BP_OFFICE_OPENAI_API_KEY", "model": "gpt-4o-mini" }
}
```

1. 서버 `.env` 에 변수를 더하고 api 컨테이너를 다시 만든다(`docker compose up -d --force-recreate api`). 컨테이너는 만들 때의 `.env` 만 읽는다
2. 연결을 만들고 `test` 로 `connected` 를 받는다. 시험은 OpenAI 에 1토큰 요청을 보낸다
3. 관리 화면의 연결 수정 창은 화면에 없는 `config` 항목을 지운다. 이 연결은 화면에서 고쳐 저장하지 말고 `PUT /connections/{id}` 로 고친다

음성 합성은 테넌트 연결 중 상태가 `connected` 인 것에서 키를 찾는다. 처음 모양(`type=openai`, `config.api_key`)을 먼저 보고, 없으면 OpenAI LLM 연결(어댑터 `OpenAI`)을 본다. OpenAI 호환 연결(`OpenAI Compatible`, `openai_compatible`)은 보지 않는다. 못 찾으면 503 이다.

**HTTP Connection 생성 예시** [CR-054]:

범용 HTTP 요청 도구(`http_request`)가 참조하는 Connection. 외부 REST API(FlowGuard, 소비앱 내부 API, 외부 SaaS 등) 호출 시 공통 자격 보관소로 사용됩니다.

```json
{
  "id": "flowguard-local",
  "name": "FlowGuard Local",
  "adapter": "http",
  "type": "HTTP",
  "config": {
    "baseUrl": "http://59.8.160.12:8180",
    "auth": {
      "type": "API_KEY",
      "in": "header",
      "name": "X-Api-Key",
      "value_env": "FLOWGUARD_API_KEY"
    },
    "healthPath": "/actuator/health",
    "readTimeoutMs": 30000
  }
}
```

- **인증 타입**: `API_KEY`(header 권장), `BEARER`, `BASIC`, `NONE`
- **주소 값 인증**(CR-197): 받는 쪽이 인증키를 요청 주소 값으로만 받으면 `"in": "query"` 로 둔다. `name=값` 이 주소에 붙고, 워크플로우가 같은 이름(대소문자 무관)을 `query` 로 보내도 연결 값이 이긴다. 예: 법제처 Open API `{"type": "API_KEY", "in": "query", "name": "OC", "value_env": "<환경변수 이름>"}`
- **시크릿 저장**: 운영환경은 반드시 `value_env`(환경변수 참조). 평문 `value`는 개발환경 전용
- **감사**: 실행 시 `Authorization`/`X-Api-Key`/`Cookie` 헤더는 `***`로 마스킹되어 `tool_executions`에 기록
- **가림**(CR-197): 주소 값 인증키는 감사 기록 주소와 도구 결과 요약에서 `***` 로 바뀐다. 응답 본문, 응답 머리값, 감사 응답 요약에 연결 인증값(그대로, URL 인코딩 꼴, BASIC 은 Base64 꼴)이 되돌아오면 그 글자도 `***` 로 바뀐다. 연결 조회 API 응답의 `config.auth.value` 는 `***` 이고, 수정 때 `***` 를 그대로 보내면 저장된 값이 유지된다
- **정책 연계**: 외부 호출 범위는 `DomainFilterPolicy`(CR-035)로 통제 — 허용 host 화이트리스트 기반으로 운영

**운영 체크리스트**:
1. `healthPath` 지정 후 Connection 생성 → `POST /connections/{id}/test`로 연결 확인
2. 허용할 외부 도메인(host)을 `DomainFilterPolicy`에 등록 (초기 deny-all 권장)
3. 시크릿 회전 시 Connection `config.auth.value_env` 참조만 유지하고 환경변수 재배포

#### 연결 목록과 1년 토큰 [CR-196]

연결 관리는 카드 대신 검색되는 목록입니다. 칸은 이름, 어댑터, 상태, 실행기, 계정 폴더, 1년 토큰, 기한입니다.

- 상태 칩(토큰 기한 지남, 토큰 없음, 토큰 30일 이내, 토큰 있음, Aimbase 관리, CLI 아님)으로 거릅니다. 기한 지남과 토큰 없음이 위에 옵니다.
- 줄을 누르면 「연결 수정」 창이 뜹니다. 서버 실행기를 쓰는 Claude CLI 연결이면 Config Dir 아래에 「1년 토큰」 칸이 있습니다.
- 그 Claude 계정으로 터미널에서 `claude setup-token` 을 치고 받은 `sk-ant-oat01-` 값을 붙여 넣은 뒤 「토큰 넣기」(이미 있으면 「바꾸기」)를 누릅니다. 실행기가 그 값으로 짧은 질문을 던져 답이 와야 넣습니다. 창의 「수정」 은 누르지 않아도 됩니다.
- 같은 계정 폴더를 쓰는 연결은 그 토큰을 함께 씁니다.
- Aimbase 가 빌려준 계정(Aimbase 관리)은 입력 칸이 없습니다. Aimbase 담당에게 요청합니다.
- 사용자 PC 실행기 연결은 그 PC 에서 넣습니다(시나리오 P).
- 목록 위 「만료 알림 수신자」 카드의 「수신자 고치기」 에서 이메일과 휴대폰 번호를 쉼표로 적습니다. 이 테넌트가 넣은 토큰의 기한이 알림 문턱(§ 2-22)에 닿으면 문턱마다 한 번 이메일과 문자가 갑니다. 수신자가 없으면 알림이 가지 않습니다.

### 3-2. 정책 (Policy) 관리

요청에 대한 허용/거부/승인 규칙을 정의합니다. priority 내림차순으로 평가되며, 첫 DENY/REQUIRE_APPROVAL에서 중단됩니다.

**UI 경로**: Policies

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /policies` | domain 필터 가능 |
| 생성 | `POST /policies` | 규칙 정의 |
| 상세 | `GET /policies/{id}` | 규칙 상세 |
| 수정 | `PUT /policies/{id}` | 규칙 변경 |
| 삭제 | `DELETE /policies/{id}` | 규칙 제거 |
| 활성화 토글 | `PATCH /policies/{id}/activate` | 활성/비활성 전환 |
| 시뮬레이션 | `POST /policies/simulate` | 정책 적용 결과 사전 확인 |

**정책 생성 예시**:

```json
{
  "name": "민감 정보 차단",
  "domain": "SECURITY",
  "priority": 100,
  "action": "DENY",
  "rules": {
    "conditions": [
      { "field": "content", "operator": "contains", "value": "주민등록번호" }
    ]
  },
  "isActive": true
}
```

> **팁**: 정책 변경 전 `simulate` API로 의도한 대로 동작하는지 사전 검증하세요.

#### 도구 실행 전 승인 [CR-185]

AI 가 관리자가 선택한 도구를 부를 때 위젯 사용자에게 승인을 받게 합니다. 사용자는 위젯 응답 안의 승인 요청 카드에서 승인, 거절을 누릅니다.

**UI 경로**: Policies, 정책 만들기, 규칙 타입 「도구 실행 전 승인」

| 칸 | 설명 |
|---|---|
| 대상 도구 | 승인을 받을 도구를 하나 이상 고릅니다. 비우면 저장되지 않습니다 |
| 안내 문구 | 승인 요청 카드의 안내 칸에 보입니다(선택) |

- 대상 도구 정책은 도구를 부를 때만 평가합니다. 대화 요청 전체를 보는 기존 정책과 섞이지 않습니다
- 승인은 위젯 대화(스트림)에서만 받습니다. 워크플로우 도구 단계와 LLM 단계, 예약 실행, 관리 화면 도구 실행, 스트림이 아닌 대화, 바깥 MCP 호출에서 대상 도구를 부르면 실행하지 않고 실패합니다. 정책을 만들기 전에 그 도구를 쓰는 워크플로우와 예약이 있는지 확인하세요
- 기다리는 시간은 플랫폼 설정 `chat.approval-timeout-seconds`(기본 120, 10 ~ 240초)입니다. 대화 스트림 한도가 300초라 그보다 길게 둘 수 없습니다
- Claude CLI 연결 대화에서 카드를 띄우려면 실행기를 CR-185 이후 판으로 다시 배포해야 합니다. 옛 실행기에서는 대상 도구가 실행되지 않고 실패합니다
- 기록은 `pending_approvals`(`approval_channel = chat`)에 남습니다. 관리자 승인 API(`POST /api/v1/admin/approvals/{id}/approve`, `/reject`)로도 정할 수 있고, 정한 사람은 로그인한 관리자로 남습니다

### 3-3. 프롬프트 관리

프롬프트 템플릿을 버전 단위로 관리합니다.

**UI 경로**: Prompts

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /prompts` | user, project 필터 가능 |
| 생성 | `POST /prompts` | 새 프롬프트 버전 |
| 상세 | `GET /prompts/{id}/{version}` | 버전별 상세 |
| 수정 | `PUT /prompts/{id}/{version}` | 버전 수정 |
| 삭제 | `DELETE /prompts/{id}/{version}` | 버전 삭제 |
| 테스트 | `POST /prompts/{id}/{version}/test` | 변수 바인딩 테스트 |

### 3-4. 스키마 관리

구조화된 출력(Structured Output)을 위한 JSON Schema를 버전 관리합니다.

**UI 경로**: Schemas

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /schemas` | user, project 필터 가능 |
| 생성 | `POST /schemas` | 새 스키마 버전 |
| 상세 | `GET /schemas/{id}/{version}` | 버전별 상세 |
| 삭제 | `DELETE /schemas/{id}/{version}` | 버전 삭제 |
| 검증 | `POST /schemas/{id}/{version}/validate` | 데이터 검증 테스트 |

### 3-5. 워크플로우 관리

DAG 기반 워크플로우를 설계하고 실행합니다. Workflow Studio(비주얼 에디터)에서 노드를 배치하거나, API로 직접 정의할 수 있습니다.

**UI 경로**: Workflows (목록) / Workflow Studio (편집)

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /workflows` | 전체 워크플로우 |
| 생성 | `POST /workflows` | 새 워크플로우 |
| 상세 | `GET /workflows/{id}` | inputSchema 포함 |
| 수정 | `PUT /workflows/{id}` | 스텝/연결 변경 |
| 삭제 | `DELETE /workflows/{id}` | 워크플로우 제거 |
| 실행 | `POST /workflows/{id}/run` | 수동 실행 |
| 실행 이력 | `GET /workflows/{id}/runs` | 실행 이력 목록 |
| 실행 결과 | `GET /workflows/{id}/runs/{runId}` | 개별 실행 결과 |
| 횡단 실행 내역 | `GET /workflows/runs` | 전체 워크플로우 횡단 run 목록 (CR-102) |
| 이벤트 본문 | `GET /workflows/runs/{runId}/events/{eventId}` | 이벤트 단건 본문 전문 (CR-102) |
| 실행 중지 | `POST /workflows/runs/{runId}/cancel` | 진행 중 run 협조적 중지 (CR-105). `?force=true` 면 CLI worker 즉시 kill (CR-116) |
| 실행 재실행 | `POST /workflows/runs/{runId}/rerun` | 원 run 입력으로 새 run 실행 (원 run 보존, 새 runId 반환, CR-116) |

**실행 내역 화면 (한눈에 보는 UI) [CR-102]**

**UI 경로**: 실행 내역 (사이드바) → run 클릭 → 실행 상세

- 특정 워크플로우에 얽매이지 않고 **전체 run 을 횡단 조회** (워크플로우/상태 필터, 페이지네이션)
- 실행 상세 = run 메타 + 이벤트 타임라인 (STEP/TOOL/LLM 6종 시간순). **행을 클릭하면 본문 전문 펼침** — LLM 프롬프트↔응답, 도구 input↔output, 단계 결과를 절단 없이 정독 (품질 분석용)
- 본문 적재는 V66(`workflow_run_events` 본문 4컬럼)부터. 그 이전 run 은 "본문이 적재되지 않은 이벤트" 표기 (정상)
- **내부 도구 루프까지 가시화 (CR-102 2차)**: AGENT_CALL 서브에이전트가 도는 도구 루프(회차별 LLM_RESPONSE + TOOL_USE/TOOL_RESULT) 와 CLI 어댑터 내부 자율 루프(관찰 운반)도 같은 타임라인에 표시. 멀티에이전트 병렬은 `subagent_run_id` 로 구분
- **용량 주의**: 본문은 절단 없는 전문 적재 + 내부 루프 이벤트 추가로 run 이 잦은 테넌트는 `workflow_run_events` 테이블 크기 모니터링. 보관기간(TTL)은 후속 CR 예정

**노드 타입** (Studio 팔레트):
- `LLM_CALL` / `TOOL_CALL` / `CONDITION` / `PARALLEL` / `HUMAN_INPUT` / `ACTION` / `AGENT_CALL` — 기존
- `EVALUATOR_LOOP` (v7.10, CR-055) — 아래 별도 설명
- `ROUTER` (CR-084) — N-way 동적 라우팅, 아래 그래프 모드 설명 참조

**그래프 모드 (`graphMode`) [CR-084]**

워크플로우 생성/수정 시 `graphMode`로 실행 방식을 선택한다:

| 모드 | 동작 | 용도 |
|------|------|------|
| `dag` (기본, 생략 시) | Kahn 위상정렬 후 1-pass 실행. 기존 모든 워크플로우 동작 그대로 | 선형/분기 파이프라인 (대다수) |
| `cyclic` | 워크리스트 스케줄러. 임의 노드 순환 + `ROUTER`/`CONDITION`의 `next_step` 추종 | 에이전트가 조건 만족까지 루프 도는 오픈엔드 흐름 |

- **기존 워크플로우는 영향 없음** — `graphMode` 미지정 = `dag`. cyclic은 명시한 워크플로우에서만 가동
- **무한루프 방어 (step budget)**: cyclic run당 총 스텝 실행 횟수 상한. 기본 50, 절대 상한 200. `triggerConfig.max_total_steps`로 조정(상한 초과 시 200으로 clamp). 초과 시 run이 `failed` + `error.reason=step_budget_exceeded`로 종료 — **운영 점검**: cyclic 워크플로우가 자주 `step_budget_exceeded`로 실패하면 ROUTER 종료 조건(default route → `__end__` 또는 종료 스텝)이 누락됐는지 확인
- **HUMAN_INPUT 재개**: cyclic 워크플로우가 HUMAN_INPUT에서 중단되면 worklist+실행 회차가 `workflow_runs.pending_worklist`에 보존되어, resume 시 처음부터 다시 돌지 않고 이어 실행. 같은 HUMAN_INPUT 에 다시 도달하면 다시 승인 대기가 된다(CR-265)
- **ROUTER 종료**: 무한루프를 막으려면 cyclic 그래프에 반드시 종료 경로 필요 — ROUTER `to`를 `__end__`로 두거나, 다음 노드 없는(=`onSuccess` 미지정) 스텝으로 수렴시킨다
- **SSE 모니터링**: cyclic은 같은 스텝이 N회 실행되므로 워크플로우 SSE 스텝 이벤트에 `iterationIndex`(0-based)가 동반된다. DAG 모드는 `null`

**State 채널 reducer + 중첩 경로 + 토큰 스트리밍 [CR-085]**

세 기능 모두 opt-in — 미지정 시 기존 동작 100% 보존(하위호환). 운영자 관점 점검 항목:

| 기능 | 활성 조건 | 운영 점검 |
|------|----------|----------|
| 중첩 경로 참조 (`{{s.a[0].b}}`) | 자동 (표현력 확장) | 경로가 끊기면 빈 문자열 — 워크플로우 결과가 비면 참조 경로/실제 결과 구조 대조 |
| 채널 reducer (`output_channel`+`reduce`) | 스텝 config 명시 시 | `append` 채널은 cyclic에서 무한 누적 가능 — step budget과 함께 메모리/`stepResults` 크기 모니터링. `workflow_runs.step_results` JSONB 비대 주의 |
| 단계 첨부 (`attachments`, CR-159) | `LLM_CALL` config 명시 + 실행에 `session_id` | 첨부를 못 읽으면(세션 다름, 24시간 지남) 단계 실패. 실행 상세의 LLM 요청 본문 끝 `[첨부]` 줄에 파일 이름, 형식, 크기, 보낸 방식(그림, 줄임, PDF 통째 N쪽, 쪽 그림 N장과 추출한 글 N자, 추출한 글 N자)이 남는다. 사진 축소 상한 `aimbase.workflow.attachment.image-max-edge`(기본 1568). PDF 는 문서 전체를 싣고(CR-226) 상한 `aimbase.workflow.attachment.pdf.max-bytes`(기본 20MB, 환경변수 `AIMBASE_WORKFLOW_PDF_MAX_BYTES`), `max-pages`(기본 100, `AIMBASE_WORKFLOW_PDF_MAX_PAGES`), `max-text-chars`(기본 150,000, `AIMBASE_WORKFLOW_PDF_MAX_TEXT_CHARS`)를 넘으면 모델을 부르지 않고 `attachment_too_large:` 로 단계 실패 |
| 노드 토큰 스트리밍 (`stream_tokens:true`) | `LLM_CALL` config 명시 + `response_schema` 없을 때만 | SSE `step_token` 이벤트량 증가 — 구독자 없는 run은 fire-and-forget으로 유실(정상). `response_schema` 지정 스텝은 자동 비활성(구조화 출력 우선) |

- **append 채널 비대 방어**: cyclic + `reduce:append` 조합은 회차마다 채널 List가 늘어난다. step budget(기본 50)이 1차 방어선이지만, `workflow_runs.step_results` JSONB가 커지면 조회/저장 지연 — 장기 루프 워크플로우는 채널 누적 대신 요약 스텝을 중간에 두도록 설계 검토
- **스트리밍 타임아웃**: 노드 토큰 스트리밍은 내부적으로 300초 상한. 초과 시 부분 응답으로 진행하고 경고 로그(`토큰 스트리밍 타임아웃`) — 장시간 LLM_CALL은 step `timeoutMs`와 별개로 이 상한 인지

**실행 중지·재실행 운영 [CR-105 / CR-116]**

진행 중이거나 멈춘(hang) run을 운영자/소비앱이 직접 끊고 다시 돌릴 수 있다.

| 동작 | 호출 | 효과 |
|------|------|------|
| 협조적 중지 | `POST /workflows/runs/{runId}/cancel` | `running`은 중지 표식만 세우고 **다음 스텝 경계에서** `cancelled` 전이(현재 스텝은 끝까지 수행 — 즉시성 없음). `pending_approval`은 즉시 `cancelled` + 대기 승인 정리. terminal은 멱등. 미존재 404 |
| 강제 중지 | `POST /workflows/runs/{runId}/cancel?force=true` | 그 run이 띄운 **CLI worker를 즉시 kill**하고 즉시 `cancelled` 종료. AGENT_CALL의 CLI worker가 응답 전 hang하면 협조적 cancel은 스텝 안에 막혀 안 먹으므로 `force=true` 사용. worker 매핑(`ActiveCliWorkerRegistry`)을 못 찾으면 협조적 표식으로 폴백 |
| 재실행 | `POST /workflows/runs/{runId}/rerun` | 원 run의 입력(`input_data`)+`workflowId`로 **새 run 실행**(원 run 보존, 새 runId 반환, 202). 워크플로우 정의 삭제 시 404 |

- **소비앱 UI 권장**: cancel 응답의 `status`를 그대로 화면에 박지 말 것 — `running` 취소 시 응답이 아직 `running`이므로 "중지 요청 접수→`중지 중…` 표시→SSE `workflow.done` 또는 `GET /workflows/runs/{runId}` 폴링으로 terminal 확정" 흐름. 중지보다 완료가 빨라 `completed`로 끝날 수 있음
- **멀티노드 주의**: 메모리 플래그라 `running` cancel은 인스턴스 로컬(다른 노드 실행 run 미인터셉트), `pending_approval`은 DB 기반이라 노드 무관
- **api 재기동 뒤 남은 run [CR-235]**: 실행 스레드는 run 을 시작한 api 안에만 있습니다. api 가 내려가면 그 run 은 살아 있음 기록(`heartbeat_at`)이 끊기고, 기록이 5분 넘게 없으면 다른 api 나 다시 켠 api 가 `failed`(`error.reason = heartbeat_lost`)로 닫습니다. 다시 켠 뒤 최대 6분쯤 `running` 으로 보일 수 있습니다. 채팅 실행(RUNNING)도 같고, 승인 대기는 그대로 둡니다. 같은 DB 를 쓰는 api 가 둘이어도 서로의 run 을 닫지 않습니다

**run별 격리 workspace [CR-107]**

워크플로우 run마다 격리된 작업장 경로를 만들어 TOOL_CALL/AGENT_CALL 스텝의 cwd(`ToolContext.workspacePath` / CLI worker cwd)로 쓴다. run 간 파일 간섭을 막고, HYBRID 모드 CLI 내장 Read/Bash가 작업장 파일을 직접 읽게 한다.

- **사전 조건**: agent 컨테이너에 BE/사이드카와 **동일 workspace 볼륨 마운트** 필수 — `docker-compose.prod.yml`에 `./workspace:/data/workspace` 3곳(be/rag/agent) 정렬됨. 누락 시 CLI 내장 Read가 작업장 파일을 못 찾아 헤매다 turn timeout
- 세션에 명시 `workspaceRef`가 있으면(소비앱 채팅 연동 지정) 그걸 사용(기존 동작 보존), 없으면 run별 격리 경로 생성
- 작업 폴더를 api 공용 폴더와 따로 붙인 실행기(CS 실행기 등)의 대화는 `AIMBASE_WORKSPACE_RUNNER_BASES` 로 그 실행기 폴더 아래에 잡는다(CR-187, § 2-10). 워크플로우 run 폴더는 아직 공용 base 아래다

**CLI worker 좀비 누수 점검 [CR-109 / CR-114]**

AGENT_CALL이 Claude CLI 경로(`adapter=anthropic-cli`)를 쓰면 run마다 CLI worker(별도 `claude` 프로세스)가 뜬다. timeout/정상완료 시 결정적으로 정리되도록 보강됨(CR-109=timeout 경로, CR-114=정상 success 경로).

- **점검**: agent 호스트/컨테이너에서 `ps -ef | grep 'claude'` — run이 모두 끝났는데 `claude` 프로세스가 남아 누적되면 좀비. 누적 시 메모리/동시성 압박 → 새 run의 worker가 hang(`[CLI-INIT]` 못 찍고 600s 침묵)할 수 있음
- **응급 조치**: 컨테이너에서 좀비 `claude` 프로세스 `pkill`(TERM→KILL) 후 단발 CLI 정상 동작 확인. 멈춘 run은 위 `?force=true`로 강제 중지 후 `rerun`

**EVALUATOR_LOOP (평가-최적화 루프)** [CR-055]

한 노드 내부에서 생성 → 평가 → 재생성 루프를 반복. Anthropic "Evaluator-Optimizer" 패턴.

사용처 예: 문학 번역 품질 개선, 마케팅 카피 페르소나 평가, 코드 리뷰 대응.

- **팔레트**: 🔁 "평가-최적화 루프" (보라색)
- **속성 편집**: `max_iterations` (1-10, 기본 3) + `generator`/`evaluator`/`pass_criteria` 3개 JSON 블록
- **Evaluator 프롬프트**: 기본 템플릿 3종 제공 (`evaluator.literary_critic`, `evaluator.code_reviewer`, `evaluator.persona_copy` — 영문. 한국어/커스터마이징은 prompt_templates 테이블에 `version=2`로 추가)
- **통과 조건 3종**:
  - `SCORE_THRESHOLD` (권장 기본) — evaluator 응답의 `score` 필드를 threshold와 비교
  - `JSONPATH_MATCH` — 단순 dot-path (`$.passed`) 기반 매칭
  - `LLM_JUDGE` — evaluator 응답의 `passed` 필드 그대로 사용
- **실행 결과 뷰**: WorkflowDetail 페이지에서 iteration별 아코디언으로 전개 (score 배지, gen/eval 소요시간, 에러/재시도 표시)
- **비대칭성 원칙**: generator와 evaluator에 **다른 역할 프롬프트**를 사용해야 개선폭이 큼. 같은 모델로 자가 평가 시 WARN 로그

**FE JSON 편집 힌트** (`{{loop.*}}` 변수):
- `{{loop.iteration}}` — 0부터 시작하는 현재 반복 인덱스
- `{{loop.previous_output}}` — 직전 generator 출력
- `{{loop.feedback}}` — 직전 evaluator feedback
- `{{loop.generator_output}}` — (evaluator 시점) 현재 iteration의 generator 출력
**코드 대조 (code_check)** [CR-193]

글자 그대로 맞춰 봐야 하는 기준(예: 작성 결과의 법조문이 사건자료에 있는가)은 검사 LLM 이 놓친다. 이런 기준은 스킬 묶음에 대조 스크립트를 올리고 검사 반복 config 에 `code_check` 를 둔다.

```json
"code_check": {
  "skill": "lexflow-draft-checks",
  "script": "scripts/check_laws.py",
  "timeout_seconds": 30,
  "input": { "case": "{{input.case}}", "docType": "{{input.docType}}", "guide": "{{guide.output}}" }
}
```

- 회차마다 작성 뒤, 검사 LLM 앞에 한 번 돈다. 위반을 찾아도 검사 LLM 은 돈다. 둘 다 통과해야 그 회차가 통과다(BIZ-195)
- 스크립트는 입력 파일 경로 하나(`sys.argv[1]`)를 받는다. 파일은 JSON `{step_id, iteration, output, output_text, input}` 이다
- stdout 에 JSON 하나 `{"passed": bool, "feedback": "...", "issues": [...]}` 를 내고 종료 코드 0 으로 끝낸다. 위반이면 `passed: false` 와 비지 않은 `feedback`. 이 feedback 이 다음 작성 지적(`{{loop.feedback}}`) 앞에 붙는다
- 스크립트 실패, 시간 초과, 규약 밖 출력은 그 회차 미통과로 기록하고 다음 회차로 간다. 단계는 실패하지 않는다. 없는 스킬이나 스크립트는 첫 작성 전에 단계 실패다
- 실행 상세 반복 이력에서 회차마다 「코드 대조 통과, 위반, 오류」와 지적, 오류 문구를 본다
- 실행 환경은 `skill_run` 과 같은 실행 컨테이너다(Python 3.12, Node.js, bash, 인터넷 없음). 시간 한도는 `timeout_seconds`, 없으면 운영 설정 `skills.script-timeout-seconds`

**스킬 스크립트 단계 (SKILL_SCRIPT)** [CR-199]

바깥 API 로 보내기 전에 개인정보가 든 검색어를 버리거나, 받은 결과 목록을 작성 모델이 읽을 글로 바꾸는 일처럼 코드로 정해야 하는 가공은 모델에 맡기지 않는다. 스킬 묶음에 스크립트를 올리고 워크플로우에 「스킬 스크립트」 단계를 넣는다.

```json
{
  "id": "query",
  "type": "SKILL_SCRIPT",
  "depends_on": ["plan"],
  "config": {
    "skill": "lexflow-law-research",
    "script": "scripts/filter_queries.py",
    "timeout_seconds": 30,
    "input": { "plan": "{{plan.structured_data}}", "parties": "{{input.case.parties}}" }
  }
}
```

- 칸과 `input` 푸는 규칙은 코드 대조(`code_check`)와 같다. `{{참조}}` 하나뿐인 글은 참조한 값을 객체나 목록 그대로 넘긴다
- 스크립트는 입력 파일 경로 하나(`sys.argv[1]`)를 받는다. 파일은 JSON `{step_id, input}` 이다
- stdout 에 JSON 객체 하나를 내고 종료 코드 0 으로 끝낸다. 칸은 워크플로우를 짜는 쪽이 정한다
- 그 객체가 단계 결과 `output` 이 된다. 다음 단계에서 `{{query.output.laws}}` 는 목록 그대로 FOREACH `items` 에, `{{query.output.summary}}` 는 글로 LLM 요청문에 넣는다
- 0 이 아닌 종료 코드, 시간 초과, JSON 객체가 아닌 출력은 단계 실패다. 실패 문구에 까닭과 stderr 앞 1000자가 남고, 워크플로우 오류 처리(재시도, `on_failure`)를 탄다
- 없는 스킬이나 판, 없는 스크립트는 단계를 시작할 때 실패한다. 저장 때는 칸 형식만 본다
- 실행 상세에서 도구 이름 `skill_script` 의 도구 사용과 결과로 넘긴 값, 받은 값, 걸린 시간을 본다
- 편집 화면 단계 목록의 「스킬 스크립트」 로 넣는다. 속성 칸은 스킬, 판, 스크립트, 시간 한도(초), 입력(JSON)이다

### 3-6. 지식소스 (Knowledge Source) 관리

RAG를 위한 지식소스를 등록하고 인제스션합니다.

**UI 경로**: Knowledge

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /knowledge-sources` | 전체 소스 |
| 생성 | `POST /knowledge-sources` | 소스 생성 (file/api/url) |
| 상세 | `GET /knowledge-sources/{id}` | 소스 상세 |
| 수정 | `PUT /knowledge-sources/{id}` | 청킹/임베딩 설정 변경 |
| 삭제 | `DELETE /knowledge-sources/{id}` | 소스 + 임베딩 삭제 |
| 파일 업로드 | `POST /knowledge-sources/{id}/upload` | 파일 업로드 |
| 전체 인제스션 | `POST /knowledge-sources/{id}/sync` | 전체 재인제스션 |
| 텍스트 인제스션 | `POST /knowledge-sources/{id}/ingest-text` | 개별 문서 upsert |
| 문서 삭제 | `DELETE /knowledge-sources/{id}/documents/{docId}` | 개별 문서 임베딩 삭제 |
| 검색 | `POST /knowledge-sources/search` | 벡터 검색 |
| 인제스션 로그 | `GET /knowledge-sources/{id}/ingestion-logs` | 인제스션 이력 |

**소스 생성 예시** (file 타입):

```json
{
  "name": "판례 데이터베이스",
  "type": "file",
  "embeddingModel": "BAAI/bge-m3",
  "chunkingConfig": {
    "strategy": "contextual",
    "chunkSize": 512,
    "overlap": 50
  }
}
```

> **주의**: `sync`는 소스 전체를 재인제스션합니다(기존 임베딩 삭제 후 재생성). 증분 업데이트는 `ingest-text`를 사용하세요. `ingest-text` 로만 채우는 소스는 `api` 유형으로 만드세요. `api` 소스는 모을 문서가 없어 sync 해도 지우지 않습니다. `text`, `url`, `file` 소스를 sync 하면 `ingest-text` 로 넣은 문서가 지워집니다(CR-170).

### 3-7. MCP 서버 관리

Model Context Protocol 서버를 등록하여 도구를 확장합니다.

**UI 경로**: MCP Servers

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /mcp-servers` | 등록된 서버 목록 |
| 등록 | `POST /mcp-servers` | 새 MCP 서버 등록 |
| 상세 | `GET /mcp-servers/{id}` | 서버 상세 |
| 수정 | `PUT /mcp-servers/{id}` | 설정 변경 |
| 삭제 | `DELETE /mcp-servers/{id}` | 서버 제거 |
| 도구 탐색 | `POST /mcp-servers/{id}/discover` | 서버에서 도구 자동 등록 |
| 연결 해제 | `POST /mcp-servers/{id}/disconnect` | 서버 연결 해제 |

**열쇠 머리글 싣기 (CR-145)**: 상대 MCP 서버가 열쇠 머리글을 요구하면 등록 config 에 `headers` 를 넣습니다.
그 서버로 가는 모든 요청(SSE 연결과 메시지 보내기, Streamable 전 요청)에 실립니다.

```json
{ "url": "http://host:8183/api/mcp", "headers": { "X-API-Key": "<값>" } }
```

- 목록·상세 응답에서 값은 `****` 로 보입니다. 이름만 확인할 수 있습니다
- 수정할 때 값을 바꾸지 않을 머리글은 `****` 그대로 보내면 저장된 값이 유지됩니다. 요청에 빠진 머리글은 지워집니다
- 수정 뒤 `POST /mcp-servers/{id}/reconnect` 로 다시 붙여야 새 머리글이 실립니다
- 관리 화면 등록 창에는 머리글 칸이 없습니다. API 로 등록합니다

**CLI 로 나가는 도구 결과 크기 (CR-153)**: Aimbase 는 CLI 연결(/mcp, /mcp-skills)로 나가는 도구 결과를 자르지 않습니다. 도구 목록에 도구마다 "결과는 최대 몇 자" 를 적어 보내고, CLI 는 그 크기까지 결과를 그대로 모델에 넘깁니다. 넘는 결과는 CLI 가 파일로 돌리는데, AIMBASE 모드는 파일 읽기가 막혀 있어 모델은 앞 2KB 만 보게 됩니다.

| 키 | 기본값 | 뜻 |
|---|---|---|
| orchestrator.mcp-tool-result-max-chars | 200000 | CLI 가 도구 결과를 그대로 받는 최대 글자 수. CLI 자체 상한은 500000 |

- 사이드바 Super Admin 묶음 "런타임 설정" 의 Orchestrator 카드에서 바꿉니다
- 런타임 설정 화면에서 바꾼 값은 다음 30초 동기화 때 도구 목록에 실리고, 그 뒤 새로 뜨는 CLI 워커부터 씁니다. DB 에서 직접 바꾼 값은 설정 캐시(5분)가 지난 뒤에 실립니다
- 0 이하는 화면에서 저장되지 않습니다. DB 에 0 이하나 숫자가 아닌 값이 들어 있으면 기본값 200000 을 씁니다
- 단계 결과문에 "truncated", "Output too large", "exceeds maximum allowed tokens" 가 보이면 그 도구 결과가 이 값을 넘은 것입니다. 값을 올리거나 도구가 나눠 주게 합니다

### 3-8. LLM 라우팅 설정

요청 조건에 따라 어떤 LLM Connection을 사용할지 라우팅 규칙을 정의합니다.

**UI 경로**: Monitoring > Routing

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /routing` | 전체 라우팅 규칙 |
| 활성 규칙 | `GET /routing/active` | 현재 활성 규칙만 |
| 생성 | `POST /routing` | 새 라우팅 규칙 |
| 상세 | `GET /routing/{id}` | 규칙 상세 |
| 수정 | `PUT /routing/{id}` | 규칙 변경 |
| 삭제 | `DELETE /routing/{id}` | 규칙 제거 |

### 3-9. 검색 설정 (Retrieval Config)

RAG 검색 파이프라인의 동작을 세부 조정합니다.

**UI 경로**: Knowledge > Retrieval Config

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /retrieval-config` | 검색 설정 목록 |
| 생성 | `POST /retrieval-config` | 새 검색 설정 |
| 상세 | `GET /retrieval-config/{id}` | 설정 상세 |
| 수정 | `PUT /retrieval-config/{id}` | 설정 변경 |
| 삭제 | `DELETE /retrieval-config/{id}` | 설정 제거 |

**유사도 문턱** (`similarityThreshold`, 기본 0.7, CR-207): 질문과 청크의 벡터 유사도(코사인, 0~1)가 이 값 이상인 청크만 대화에 붙입니다. 결과 순서는 재정렬 점수로 정하는데, 그 점수는 범위가 없어 문턱과 견주지 않습니다. 0 이면 거르지 않습니다.

답에 자료가 붙지 않으면 먼저 검색 API(`POST /knowledge-sources/search`) 결과의 `vectorScore` 를 문턱과 견줍니다. 관련 청크의 `vectorScore` 가 문턱보다 낮으면 자료 내용이나 문턱을 봅니다. 사이드카 기록에 `Invalid arguments for tool` 이 있으면 재정렬이 실패하고 있는 것입니다.

### 3-10. RAG 평가 (Evaluation)

RAG 품질을 RAGAS 메트릭으로 평가하고, LLM 출력을 검증합니다.

**UI 경로**: RAG Evaluation

| 작업 | API | 설명 |
|------|-----|------|
| 상태 확인 | `GET /evaluations/status` | 평가 MCP 서버 가용 여부 |
| RAG 평가 | `POST /evaluations/rag` | 단건 RAG 품질 평가 |
| LLM 출력 평가 | `POST /evaluations/llm-output` | 환각/독성 평가 |
| 프롬프트 비교 | `POST /evaluations/prompt-comparison` | 프롬프트 회귀 테스트 |
| RAGAS 배치 평가 | `POST /evaluations/rag-quality` | 비동기 배치 평가 |
| 평가 결과 | `GET /evaluations/rag-quality/{id}` | 개별 평가 결과 |
| 평가 이력 | `GET /evaluations/rag-quality` | 소스별 평가 이력 |

### 3-11. 사용자/역할 관리

테넌트 내 사용자 계정과 역할을 관리합니다.

**UI 경로**: Users / Roles

**사용자**:

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /users` | 사용자 목록 |
| 생성 | `POST /users` | 사용자 추가 |
| 상세 | `GET /users/{id}` | 사용자 상세 |
| 수정 | `PUT /users/{id}` | 이름, 역할 변경 |
| 비활성화 | `DELETE /users/{id}` | 소프트 삭제 |
| API Key 재발급 | `POST /users/{id}/api-key` | 사용자 API Key 재생성 |

**역할**:

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /roles` | 역할 목록 |
| 생성 | `POST /roles` | 역할 추가 |
| 상세 | `GET /roles/{id}` | 권한 포함 상세 |
| 수정 | `PUT /roles/{id}` | 역할/권한 변경 |
| 삭제 | `DELETE /roles/{id}` | 역할 제거 |

### 3-12. 프로젝트 관리

리소스(프롬프트, 스키마, 지식소스 등)를 프로젝트 단위로 묶어 관리합니다.

**UI 경로**: Projects

**프로젝트 CRUD**:

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /projects` | user 필터 가능 |
| 생성 | `POST /projects` | 프로젝트 생성 |
| 상세 | `GET /projects/{id}` | 멤버, 리소스 포함 |
| 수정 | `PUT /projects/{id}` | 프로젝트 정보 변경 |
| 삭제 | `DELETE /projects/{id}` | 프로젝트 삭제 |

**멤버 관리**:

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /projects/{id}/members` | 멤버 목록 |
| 추가 | `POST /projects/{id}/members` | 멤버 추가 |
| 역할 변경 | `PUT /projects/{id}/members/{userId}` | 멤버 역할 변경 |
| 제거 | `DELETE /projects/{id}/members/{userId}` | 멤버 제거 |

**리소스 할당**:

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /projects/{id}/resources` | type 필터 가능 |
| 할당 | `POST /projects/{id}/resources` | 리소스 연결 |
| 해제 | `DELETE /projects/{id}/resources/{type}/{resourceId}` | 리소스 연결 해제 |

### 3-13. Native Tool 관리 [CR-029]

9종 네이티브 도구를 조회하고 직접 실행 테스트할 수 있습니다.

**UI 경로**: Tools

**네이티브 도구 목록**:

| 도구명 | 역할 |
|--------|------|
| `rag_search` | RAG 벡터 검색 |
| `web_search` | 웹 검색 |
| `code_interpreter` | 코드 실행 |
| `file_reader` | 파일 읽기 |
| `file_writer` | 파일 쓰기 |
| `calculator` | 수학 연산 |
| `json_transformer` | JSON 변환 |
| `http_client` | HTTP 요청 |
| `claude_code` | Claude Code 실행 |

**도구 API**:

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /tools` | contract 포함 조회 |
| 계약 상세 | `GET /tools/{toolName}/contract` | 입출력 스키마 상세 |
| 직접 실행 | `POST /tools/{toolName}/execute` | 도구 단독 실행 |
| 입력 검증 | `POST /tools/{toolName}/validate` | contract 기반 검증 |

**직접 실행 테스트 예시**:

```bash
# rag_search 도구 직접 실행
curl -X POST http://localhost:8280/api/v1/tools/rag_search/execute \
  -H "X-API-Key: plat-xxxx" \
  -H "Content-Type: application/json" \
  -d '{ "input": { "query": "서버 장애 대응", "topK": 3 } }'
```

**Workspace Policy 설정**:

도구 실행 시 보안 정책을 적용할 수 있습니다.

| 설정 | 설명 | 예시 |
|------|------|------|
| `allowed_roots` | 파일 접근 허용 경로 | `["/data/workspace", "/tmp"]` |
| `denied_paths` | 접근 차단 경로 | `["/etc", "/root", "**/.env"]` |
| `secret_patterns` | 비밀 감지 패턴 (정규식) | `["sk-[a-zA-Z0-9]+", "password\\s*="]` |

**CLI/API 도구 노출 목록 (런타임 외부화) [CR-110]**

CLI(`/mcp/sse`) 경로와 API 어댑터가 모델에 싣는 도구 화이트리스트는 코드 하드코딩이 아니라 `global_config`의 **단일 소스**로 관리된다. `ServerMcpConfig`·`ServerMcpToolDispatcher`·`ToolRegistry.getToolDefs(filter)`가 모두 같은 정책을 참조하므로 **CLI 경로와 API 경로의 도구 집합이 동일**하다.

| 항목 | 값 |
|------|-----|
| 설정 키 | `global_config.mcp.cli-exposed-tools` (CSV) |
| seed | V66 master 마이그레이션 (42개, `McpExposurePolicy.DEFAULT_FALLBACK` 코드 상수와 동일해야 함) |
| 캐시 | `PlatformSettingsService` 5분 캐시 |
| 의도적 제외 | `parse_document`(비전/직접 호출 경로만) + 내부 전용 6개(`team_create`/`team_delete`/`enter_plan_mode`/`exit_plan_mode`/`verify_plan_execution`/`temp_cleanup`) |

- **반영 시점**: 목록에서 **제거는 런타임 즉시 반영**(실행 게이트가 차단), **추가는 재기동 시** `/mcp/sse` 노출에 반영(SSE 등록 시점 결정)
- 새 환경/테넌트에서 도구 집합이 갈리지 않도록 CSV는 코드 상수와 정합 유지 — 임의 환경별 수정 지양

**서버 파일 도구와 회사 폴더 [CR-255]**

- 서버 파일 도구는 부르는 회사의 작업 폴더만 엽니다(API 가이드 § 21 「작업 폴더」). 거절하면 api 로그에 `[CR-255] 회사 폴더 밖 접근 거절: tenant=..., path=...` 가 남습니다.
- 모든 회사가 함께 읽을 폴더가 필요하면 작업 폴더와 겹치지 않는 폴더를 `aimbase.workspace.whitelist-roots` 에 더합니다. 이 폴더는 모든 회사에 열리므로 회사 자료를 두지 않습니다.
- 서버는 셸 도구 `bash` 를 싣지 않습니다. 노출 목록에 `bash` 가 남아 있어도 도구가 없어 실행되지 않습니다. 셸이 필요한 작업은 실행기 연결(NATIVE, HYBRID)로 실행합니다.

### 3-14. Context Recipe 설정 [CR-029]

컨텍스트 조립 레시피를 생성하여 LLM에 전달할 컨텍스트를 체계적으로 구성합니다.

**UI 경로**: Context Recipes

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /context-recipes` | 전체 레시피 |
| 생성 | `POST /context-recipes` | 새 레시피 |
| 상세 | `GET /context-recipes/{id}` | 레시피 상세 |
| 수정 | `PUT /context-recipes/{id}` | 레시피 변경 |
| 삭제 | `DELETE /context-recipes/{id}` | 레시피 제거 |
| 미리보기 | `POST /context-recipes/{id}/preview` | 조립 결과 미리보기 |

**레시피 생성 예시**:

```json
{
  "name": "AXOPM 기본 레시피",
  "layers": [
    { "type": "system_prompt", "priority": 1 },
    { "type": "rag", "sourceId": "src_xxx", "priority": 2, "topK": 5 },
    { "type": "conversation_history", "priority": 3, "maxTurns": 10 }
  ],
  "budget": { "maxTokens": 8000 },
  "freshness": "real_time"
}
```

**주요 설정**:

| 항목 | 설명 |
|------|------|
| `layers` | 컨텍스트 레이어 배열. `type`: system_prompt, rag, conversation_history, tool_result 등 |
| `budget.maxTokens` | 전체 컨텍스트 토큰 상한 |
| `priority` | 레이어 우선순위 (낮을수록 먼저 조립, 토큰 부족 시 높은 priority부터 제거) |
| `freshness` | `real_time` (매 요청 재조립) 또는 `cached` (캐시 활용) |

### 3-15. Domain Config 관리 [CR-029]

도메인(소비앱) 단위로 기본 설정을 등록하여, 해당 도메인의 모든 요청에 일괄 적용합니다.

**UI 경로**: Domain Configs

| 작업 | API | 설명 |
|------|-----|------|
| 목록 | `GET /domain-configs` | 전체 도메인 설정 |
| 생성 | `POST /domain-configs` | 도메인 설정 등록 |
| 상세 | `GET /domain-configs/{domainApp}` | 도메인별 상세 |
| 수정 | `PUT /domain-configs/{domainApp}` | 설정 변경 |
| 삭제 | `DELETE /domain-configs/{domainApp}` | 설정 제거 |

**등록 예시 (AXOPM)**:

```json
{
  "domainApp": "axopm",
  "defaultRecipeId": "recipe_xxx",
  "toolAllowlist": ["rag_search", "web_search", "calculator"],
  "runtime": {
    "maxTokens": 4096,
    "temperature": 0.7,
    "defaultConnectionId": "conn_xxx"
  }
}
```

| 필드 | 설명 |
|------|------|
| `domainApp` | 도메인 식별자 (테넌트 생성 시 지정한 값) |
| `defaultRecipeId` | 기본 Context Recipe. 요청에 recipe 미지정 시 자동 적용 |
| `toolAllowlist` | 허용 도구 목록. 미지정 시 전체 허용 |
| `runtime` | LLM 호출 기본값 (maxTokens, temperature, defaultConnectionId) |

### 3-16. 서브에이전트 관리 [CR-030]

서브에이전트는 메인 세션에서 독립적인 LLM 에이전트를 생성하여 병렬/순차로 작업을 위임하는 기능입니다.

**관리 엔드포인트:**

| 작업 | 경로 | 설명 |
|------|------|------|
| 단일 실행 | `POST /agents/run` | 포그라운드/백그라운드 실행 |
| 멀티 조율 | `POST /agents/orchestrate` | 병렬 또는 순차 실행 |
| 상태 조회 | `GET /agents/{runId}` | 실행 결과 확인 |
| 목록 조회 | `GET /agents/session/{parentSessionId}` | 부모 세션별 목록 |
| 강제 취소 | `POST /agents/{runId}/cancel` | 실행 중인 에이전트 중단 |
| 활성 현황 | `GET /agents/active` | 현재 실행 중인 에이전트 수 |

**Worktree 격리:**
- `isolation: "WORKTREE"` 설정 시 git worktree 기반 격리 환경에서 실행
- 변경사항 없으면 자동 정리, 있으면 `worktreePath`/`branchName` 반환
- 타임아웃 스캔(30초 간격), 고아 worktree 정리(5분 간격) 자동 수행

**워크플로우 통합:**
- `AGENT_CALL` 스텝 타입으로 DAG에서 서브에이전트 실행 가능
- 단일 에이전트 또는 멀티에이전트(parallel/sequential) 지원
- `{{input.key}}`, `{{stepId.field}}` 변수 치환 지원

### 3-17. 스킬 묶음 관리 [CR-147]

**화면**: 사이드바 "스킬"(`/skills`). 탭이 두 개입니다.

| 탭 | 내용 |
|---|---|
| 묶음형(기본) | 올린 스킬 묶음. 우리 전용과 플랫폼 공용이 같이 보인다 |
| 지시문형 | 지금까지 쓰던 지시문형 스킬. 바뀐 것 없음 |

묶음형 탭:
- 묶음 올리기로 우리 전용 스킬을 올린다. 올릴 때마다 새 판이 생기고 옛 판은 남는다.
- 상태가 "우리 전용에 가려짐" 인 공용 스킬은 같은 이름의 우리 전용 스킬이 있어 쓰이지 않는다.
- 공용 스킬은 보기만 한다. 우리 전용 스킬은 비활성으로 바꿀 수 있다. 끄면 같은 이름의 공용 스킬이 대신 쓰이고, 없으면 이 스킬을 지정한 단계가 실패한다.

**워크플로우 단계 지정**: 워크플로우 스튜디오에서 LLM_CALL(프롬프트 탭 맨 아래) 또는 AGENT_CALL 노드 설정의 "스킬" 칸.

| 칸 | 선택 |
|---|---|
| 스킬 | 활성이고 가려지지 않은 스킬만 목록에 나온다 |
| 판 | 최신(실행 때 가장 큰 판) 또는 판 번호 고정 |
| 미리 붙일 파일 | 처음부터 지시문에 붙일 텍스트 파일 |

| 단계 | 동작 |
|---|---|
| LLM_CALL | 스크립트를 돌리지 않는다. 안내서와 선택한 파일이 지시문에 붙는다 |
| AGENT_CALL | 에이전트가 skill_open, skill_read 로 스킬을 열어 읽고 skill_run 으로 스크립트를 돌린다. 선택한 파일은 처음부터 붙는다. API 연결과 CLI 연결(AIMBASE, HYBRID, NATIVE)이 같은 도구를 쓴다 |

판은 단계 시작 때 정해지고, 실행 내역의 단계 시작 이벤트에 스킬 이름, 범위, 판이 남는다. 판을 고정해 두면 새 판을 올려도 그 단계는 바뀌지 않는다.

| 증상 | 확인 |
|---|---|
| 스킬 칸에 "쓸 수 없음" 또는 "판 N 이 없어 이 단계가 실패합니다" | 스킬이 비활성이거나 가려졌는지, 판 번호가 있는지 |
| "선택한 판에 없는 파일" | 판을 바꿔 그 파일이 없어졌다. 제외 단추로 지정에서 제외한다 |
| 단계가 크기 초과로 실패 | 미리 붙일 파일을 줄이거나 `skills.inline-max-bytes` 상향(Super Admin) |
| skill_run 이 실패 | § 2-8 실행 컨테이너 표 |

---

## 4. 운영 시나리오

### 시나리오 A: 새 소비앱 온보딩 (예: LexFlow)

```
1. [플랫폼 관리자] 테넌트 생성
   POST /platform/tenants  { identifier: "lexflow_companya", domainApp: "lexflow", ... }

2. [플랫폼 관리자] API Key 발급
   POST /platform/api-keys  { domainApp: "lexflow", tenantId: "lexflow_companya" }

3. [테넌트 관리자] LLM Connection 등록
   POST /connections  { provider: "ANTHROPIC", config: { apiKey: "...", model: "..." } }
   POST /connections/{id}/test  → 연결 확인

4. [테넌트 관리자] 기본 정책 세팅
   POST /policies  { name: "토큰 제한", domain: "RATE_LIMIT", ... }
   POST /policies  { name: "민감정보 차단", domain: "SECURITY", ... }

5. [테넌트 관리자] 지식소스 + 인제스션
   POST /knowledge-sources  { name: "판례DB", type: "file", embeddingModel: "BAAI/bge-m3" }
   POST /knowledge-sources/{id}/upload  → 파일 업로드
   POST /knowledge-sources/{id}/sync  → 인제스션

6. [소비앱 개발자] API Key로 연동 시작
   → aimbase-api-guide.md 참조
```

### 시나리오 B: 기존 테넌트에 새 워크플로우 추가

```
1. [테넌트 관리자] 프롬프트 등록
   POST /prompts  { name: "법률 분석", template: "...", variables: [...] }

2. [테넌트 관리자] 스키마 등록 (구조화된 출력이 필요한 경우)
   POST /schemas  { name: "분석 결과", jsonSchema: { ... } }

3. [테넌트 관리자] 워크플로우 생성
   POST /workflows  { name: "판례 분석 파이프라인", steps: [...] }
   → 또는 Workflow Studio에서 비주얼로 설계

4. [테넌트 관리자] 테스트 실행
   POST /workflows/{id}/run  { input: { ... } }
   GET /workflows/{id}/runs/{runId}  → 결과 확인

5. [소비앱 개발자] 워크플로우 실행 API 연동
   → aimbase-api-guide.md § 4 참조
```

### 시나리오 C: RAG 품질 모니터링

```
1. [테넌트 관리자] RAGAS 배치 평가 실행
   POST /evaluations/rag-quality  { sourceId: "...", testSet: [...] }

2. [테넌트 관리자] 결과 확인
   GET /evaluations/rag-quality/{id}
   → faithfulness, answer_relevancy, context_precision 등 메트릭 확인

3. [테넌트 관리자] 품질이 낮으면 조치
   - 청킹 전략 변경: PUT /knowledge-sources/{id}  { chunkingConfig: { strategy: "contextual" } }
   - 검색 설정 조정: PUT /retrieval-config/{id}  { topK: 10, reranking: true }
   - 재인제스션: POST /knowledge-sources/{id}/sync
```

### 시나리오 D: 도메인 앱 설정 + Context Recipe 구성 [CR-029]

```
1. [테넌트 관리자] Context Recipe 생성
   POST /context-recipes  {
     name: "AXOPM 기본",
     layers: [
       { type: "system_prompt", priority: 1 },
       { type: "rag", sourceId: "src_xxx", priority: 2, topK: 5 },
       { type: "conversation_history", priority: 3 }
     ],
     budget: { maxTokens: 8000 }
   }

2. [테넌트 관리자] Recipe 미리보기로 검증
   POST /context-recipes/{id}/preview  { query: "테스트 질문" }
   → 조립 결과 확인 (토큰 사용량, 레이어별 내용)

3. [테넌트 관리자] Domain Config 등록
   POST /domain-configs  {
     domainApp: "axopm",
     defaultRecipeId: "{recipeId}",
     toolAllowlist: ["rag_search", "calculator"],
     runtime: { maxTokens: 4096, temperature: 0.7 }
   }

4. [테넌트 관리자] 도구 실행 테스트
   POST /tools/rag_search/execute  { input: { query: "검색 테스트" } }
   → 정상 응답 확인

5. [테넌트 관리자] 도구 실행 이력 확인
   GET /tool-executions?session_id={sessionId}
   → 실행 기록, 소요 시간, 상태 확인
```

### 시나리오 E: 테넌트 일시 정지 / 재활성화

```
1. [플랫폼 관리자] 정지
   POST /platform/tenants/{id}/suspend
   → 해당 테넌트의 모든 API 호출 차단, 데이터는 보존

2. [플랫폼 관리자] 재활성화
   POST /platform/tenants/{id}/activate
   → 즉시 서비스 재개. 정지한 동안 배포된 DB 판도 이때 올라갑니다
   → `active` 인데 요청이 503 `Unknown tenant` 이면 같은 요청을 보내 DB 연결을 다시 만듭니다
```

### 시나리오 F: 멀티에이전트 워크플로우 구성 [CR-030]

```
1. [테넌트 관리자] 워크플로우에 AGENT_CALL 스텝 추가
   POST /workflows
   body.steps = [
     { "id": "s1", "type": "LLM_CALL", ... },
     { "id": "s2", "type": "AGENT_CALL",
       "config": {
         "agents": [
           { "description": "코드 분석", "prompt": "{{s1.output}} 분석" },
           { "description": "테스트 생성", "prompt": "{{s1.output}} 테스트" }
         ],
         "execution": "parallel"
       },
       "dependsOn": ["s1"]
     }
   ]

2. [소비앱] 워크플로우 실행
   POST /workflows/{id}/execute
   → s1 완료 → s2에서 2개 에이전트 병렬 실행 → 결과 병합

3. [운영자] 에이전트 모니터링
   GET /agents/active → 활성 에이전트 현황
   GET /agents/session/{sessionId} → 세션별 실행 이력
   POST /agents/{runId}/cancel → 필요 시 강제 종료
```

### 시나리오 G: 원격 에이전트 관리 [CR-041]

**시나리오**: 소비앱이 Aimbase Agent SDK를 사용해 원격 에이전트로 등록하고, Aimbase가 해당 에이전트의 도구를 오케스트레이션에 활용한다.

**사전 조건:**
- 소비앱이 `aimbase-tool-sdk-mcp` 의존성 추가
- 소비앱이 Agent MCP 서버 기동 완료

**절차:**

```
1. [소비앱] AgentLifecycle.start() 호출
   → MCP 서버 기동 + STUN 주소 탐색 + Aimbase 자동 등록

2. [운영자] 등록된 에이전트 확인
   GET /agents?status=ACTIVE

3. [Aimbase] 에이전트의 도구가 30초 내 ToolRegistry에 자동 동기화

4. [소비앱/오케스트레이터] LLM 오케스트레이션 시 원격 도구 자동 호출 가능

5. [소비앱] 에이전트 종료 시 AgentLifecycle.close() 호출
   → Aimbase에서 자동 해제
```

**주의사항:**
- BIZ-079: 5분간 하트비트 없으면 STALE 처리됨
- 같은 주소:포트로 재등록 시 기존 등록 갱신
- STALE 에이전트가 하트비트 재개하면 자동 ACTIVE 복구
- 서버에 이미 있는 이름의 도구는 싣지 않습니다. 실행기가 기본으로 올리는 도구 14개(`get_current_time`, `zip_extract`, `bash` 등)도 싣지 않으며, 모델이 그 이름을 부르면 서버 도구가 실행됩니다 [CR-255]
- 서버가 에이전트의 MCP 주소에 닿지 않으면 그 에이전트의 도구는 목록에서 빠지고, 다시 닿으면 30초 안에 돌아옵니다. 도구가 보이지 않으면 api 로그와 에이전트의 MCP 포트를 확인합니다 [CR-255]

### 시나리오 I: 채팅 세션 운영 — 중지·끼어들기·삭제 [CR-046]

**상황**: 사용자가 채팅 중 잘못된 질문을 했거나, 응답이 너무 길어지거나, 대화방을 정리하려는 경우.

**중지 (Abort)**:
1. FE 채팅창에서 [중지] 버튼 클릭
2. `POST /api/v1/chat/{sessionId}/abort` 호출 → BE가 즉시 LLM 스트림 + 도구 루프 중단
3. 부분 메시지는 `[중단됨] {지금까지 받은 텍스트}`로 DB 저장. 중지 시점까지의 토큰만 과금.
4. 운영 영향: LLM 토큰·도구 비용이 즉시 끊김 (이전엔 BE 가상 스레드가 계속 돌며 과금됨).

**자동 끼어들기 (옵션 B)**:
- 사용자가 응답 도중 새 메시지 전송 시 BE가 자동으로 이전 스트림 abort 후 새 요청 처리 (ChatGPT 표준).
- 별도 조작 없이 자연스럽게 동작.

**대화방 삭제 (Soft Delete)**:
1. 좌측 사이드바 대화방 호버 → 휴지통 아이콘 → 확인 모달 → DELETE 호출
2. `deleted_at` 컬럼만 마킹 (실제 데이터 보존). 모든 목록/조회는 `deleted_at IS NULL` 필터.
3. 권한: **본인 세션만 삭제 가능**. 관리자 강제 삭제 미제공.
4. 활성 스트림 존재 시 자동 abort.
5. 감사·과금 로그(`tool_execution_log`/`usage_logs`/`audit_logs`/`traces`/`session_briefs`)는 보존 (FK 미연결 의도적).
6. **휴지통/복구 UI 미제공** — DB 직접 `UPDATE deleted_at = NULL`로만 복구 가능 (DBA 권한).

**모니터링**:
- `usage_logs.metadata->>'aborted'`가 `true`인 비율로 사용자 중지 빈도 추적
- `conversation_sessions WHERE deleted_at IS NOT NULL` 카운트로 삭제 추세 확인

### 시나리오 H: 독립 실행형 Agent 설치/운영 [CR-042]

**시나리오**: 코드 작성 없이 `aimbase-agent` 설치 패키지(dmg/msi)를 고객 PC에 설치하여 Aimbase 원격 도구 에이전트로 활용한다.

**사전 조건:**
- Aimbase 서버 기동 중
- 고객에게 API Key 발급 완료

**절차:**

```
1. [고객] 설치 파일 실행
   macOS: AimbaseAgent.dmg → Applications 드래그
   Windows: AimbaseAgent.msi → 설치 마법사

2. [고객] 설정 파일 편집
   ~/.aimbase-agent/config/application.yml
   → agent.aimbase-url, agent.api-key 설정

3. [자동] OS 서비스로 자동 기동
   macOS: launchd (com.platform.aimbase-agent)
   Windows: WinSW 서비스

4. [자동] Aimbase 서버에 자동 등록 + 하트비트 시작

5. [운영자] 등록된 에이전트 확인
   GET /agents?status=ACTIVE

6. [Aimbase] 에이전트의 14개 도구 자동 동기화
```

**도구 비활성화:**
- `agent.disabled-tools: [bash]` — 보안상 위험한 도구 제외 가능

**모니터링:**
- 로그: `~/.aimbase-agent/logs/agent.log` (14일 보관, 100MB 상한)
- 상태: `~/.aimbase-agent/status.json` (5분 주기 갱신)

**업그레이드:**
- 새 설치 패키지를 덮어 설치. 사용자 설정(`~/.aimbase-agent/config/`)은 유지됨

**CLI 실행기 계정 1년 토큰 [CR-196]:**
- PC 에서 CLI 실행기를 돌리면 계정 폴더마다 1년 토큰 파일 `oauth-token.json` 이 있어야 CLI 가 뜹니다. 계정 폴더는 커넥션의 `config_dir`, 없으면 `CLAUDE_CONFIG_DIR`, 그것도 없으면 사용자 폴더의 `.claude` 입니다
- 레포가 있는 맥, 리눅스: `python3 scripts/cli-token.py [계정 폴더]`. setup-token 을 띄우고, 붙여 넣은 값을 파일로 적은 뒤 짧은 질문 하나로 확인합니다. 터미널 폭이 좁아 토큰이 두 줄로 꺾여 찍혀도 화면에서 이어 받고, 두 줄로 붙여 넣어도 하나로 받습니다 [CR-216]
- 설치 패키지만 있는 PC(맥, 윈도): `claude setup-token` 으로 값을 받고 계정 폴더에 아래 파일을 만듭니다. 그 사용자만 읽게 둡니다(맥은 `chmod 600`)

```json
{"token": "sk-ant-oat01-...", "issued_at": "2026-11-16T09:00:00+09:00", "expires_at": "2027-11-16T09:00:00+09:00"}
```

- `issued_at` 은 넣은 시각, `expires_at` 은 그로부터 1년 뒤입니다. 기한이 지나면 실행기가 그 계정으로 CLI 를 띄우지 않습니다

**장기 AGENT_CALL turn timeout 정렬 [CR-111 / CR-106]:**

정확도 요구가 큰 AGENT_CALL(다수 PDF 적재·11항목 추출 등)은 거대 출력을 만드느라 turn이 수 분 걸린다. 이전엔 agent의 async timeout 미설정 + 300초 상한이 turn을 조기 절단했다. 다음 3겹을 함께 상향·정렬해야 한다(한 곳만 짧으면 거기서 끊김).

| 위치 | 설정 | 기본값 | 환경변수 |
|------|------|--------|----------|
| agent (Runner) | `spring.mvc.async.request-timeout` (StreamingResponseBody) | 600000ms (600s) | `AIMBASE_AGENT_ASYNC_TIMEOUT_MS` |
| BE (platform-core) | `platform.llm.anthropic-cli.http-timeout-seconds` (Runner HTTP 호출) | 300s | `ANTHROPIC_CLI_HTTP_TIMEOUT_SECONDS` |
| agent (Runner) | `aimbase.runner.turn-timeout-seconds` (단계 시한이 없는 요청의 턴 시한) | 300s | `AIMBASE_RUNNER_TURN_TIMEOUT_SECONDS` |
| agent (Runner) | `aimbase.runner.max-turn-timeout-seconds` (단계 시한 상한, 0 이하면 상한 없음) [CR-192] | 3600s | `AIMBASE_RUNNER_MAX_TURN_TIMEOUT_SECONDS` |
| BE (platform-core) | `platform.llm.anthropic-cli.turn-timeout-margin-seconds` (턴 시한을 실은 요청의 대기 여유) [CR-192] | 60s | `ANTHROPIC_CLI_TURN_TIMEOUT_MARGIN_SECONDS` |

- **단계 시한이 실행기 시한보다 앞선다 [CR-192]**: AGENT_CALL 단계에 `timeout_ms` 가 있으면 실행기는 그 요청을 받은 때부터 그 시간까지 턴을 이어 가고, 서버는 (그 시간 + 대기 여유)와 HTTP timeout 가운데 긴 쪽만큼 기다린다. 실행기 async timeout 은 실행기가 뜰 때 (줄 서기 + MCP 연결 + 상한)보다 짧으면 그 값으로 올라간다. 그래서 공유 실행기의 턴 시한을 올리지 않고 긴 단계만 길게 줄 수 있다. 단계 시한이 상한보다 길면 상한에서 끊기고 실행기 기록에 줄인 사실이 남는다
- **운영 점검**: AGENT_CALL이 "진행 중"으로 멈춰 보이면 ① agent 로그에 `turn timeout after Ns` 가 찍히는지(끊긴 위치) ② BE의 HTTP timeout이 agent async timeout보다 짧지 않은지 확인. compose ENV로 상향 시 코드 수정 0
- **안전망(CR-106)**: retry가 멱등(`--resume` 이어하기)이라 중간 절단 시 처음부터 재spawn하지 않고 이어간다. 근본 단축은 출력량↓(워크플로우 스텝 분할 — 소비앱 영역)

### 시나리오 J: ClaudeCodeTool 다중계정 운영 [CR-043]

**목적**: 여러 OAuth/API Key 계정을 풀로 등록해 (1) 테넌트별 격리, (2) 공용 라운드로빈, (3) 계정 실패 시 자동 페일오버를 제공.

**등록 플로우**:
1. 계정 등록 — `agent_accounts` 테이블에 레코드 삽입 (또는 Admin API 사용)
   - `auth_type`: `oauth_token` 또는 `api_key`
   - `auth_token`: OAuth 토큰 또는 Anthropic API Key
   - `agent_type`: `claude_code`
   - `priority`: 선택 우선순위 (높을수록 먼저)
   - `max_concurrent`: 계정당 동시 실행 한도
2. 할당 매핑 — `agent_account_assignments`로 (테넌트, 앱)↔계정 연결
   - 테넌트별 전용: `tenant_id=<uuid>, app_id=null`
   - 공용 라운드로빈: `assignment_type='round_robin'` (테넌트/앱 비움)
3. 토큰 배포 — `POST /api/v1/platform/agent-accounts/{id}/deploy-token`
4. 헬스체크 — 60초 주기 자동 실행, `GET /api/v1/platform/agent-accounts/pool-status`로 상태 확인

**호출중 자동 재시도 (CR-043 핵심)**:
- 특정 계정으로 실행 중 인증 실패(401/403) · Rate Limit(429) · 5xx 서버 장애 발생 시,
  해당 계정은 GenericCircuitBreaker에 실패 기록 → 다음 후보 계정으로 자동 재시도
- 최대 재시도 횟수는 `claude-code.max-retry` (기본 2회)
- 재시도 간 backoff는 `claude-code.retry-backoff-ms` (기본 500ms, exponential: 500/1500/3500…)
- 비재시도 에러(프롬프트 오류, 파일 없음, 도구 거부 등)는 즉시 실패 반환
- 사용자 노출 메시지: `"다중 계정 시도 후 실패: <마지막 에러>"` — 계정 ID는 audit log에만 기록

**설정 예시 (`application.yml`)**:
```yaml
claude-code:
  enabled: true
  max-retry: 2           # 추가 재시도 횟수 (총 시도 = 1 + max-retry)
  retry-backoff-ms: 500  # 0이면 즉시 재시도
```

**Circuit Breaker 튜닝**:
- 기본 임계값: 연속 실패 3회 시 OPEN, 5분간 차단 후 HALF_OPEN 전환
- 수동 리셋: `POST /api/v1/platform/agent-accounts/{id}/circuit-reset`

**장애 대응 runbook**:
1. `pool-status` 조회 → `circuitState=OPEN` 계정 확인
2. 해당 계정 토큰 만료 여부 점검 (`extract-and-save-token` 후 재발급)
3. 재발급된 토큰으로 `deploy-token` → `circuit-reset`
4. 이후 테스트 요청으로 `healthy` 상태 확인

### 시나리오 P: CLI 계정 여러 개 나눠 쓰기 [CR-161]

**목적**: 한 실행기(Runner)의 Claude CLI 사용을 계정 여러 개에 나눠, 한 계정이 한도에 걸리면 다른 계정이 이어받게 한다. 계정을 바꾸는 단위는 커넥션이고, 커넥션을 묶는 것은 커넥션 그룹(CR-015)이다.

**준비**:
1. 실행기 서버에 계정마다 폴더를 둔다(예: `claude-accounts/work01`, `work02`). 폴더마다 그 계정의 1년 토큰을 넣는다(§ 2-10 계정 1년 토큰, PC 는 시나리오 H). 토큰은 그 폴더 안에만 있고 Aimbase 에 넣지 않는다
2. 커넥션을 계정마다 하나씩 만든다. 기존 실행기 커넥션의 config 를 그대로 복사하고 `config_dir` 만 그 계정 폴더로 바꾼다. 이름은 `<기존 이름>-work01` 식으로 붙인다. 기존 커넥션은 되돌리기용으로 남긴다
3. 커넥션 그룹을 만든다(`POST /api/v1/connection-groups`, adapter `anthropic-cli`, 전략 `ROUND_ROBIN`, 멤버는 위 커넥션들)
4. 쓰는 쪽에 그룹을 지정한다. 워크플로우는 단계 config 의 `connection_id` 자리에 `connection_group_id`, 채팅은 요청 본문에 `connection_group_id` (API 가이드 § 25)

**도는 모습**:
- 같은 채팅 세션, 같은 워크플로우 실행 1건은 같은 계정으로 간다. 새 세션, 새 실행은 차례대로 다음 계정
- 한 계정이 한도에 걸리면 그 요청은 다음 계정으로 다시 가고, 걸린 계정은 한도가 풀리는 시각까지 후보에서 빠진다
- 모든 계정이 빠지면 요청이 `connection_group_unavailable:retry_after=<시각>` 으로 실패한다(비실시간 503)
- 어느 계정이 돌았는지는 워크플로우 실행 이벤트와 채팅 실행 기록의 `connection_id` 로 본다
- 차례와 빠짐 상태는 Aimbase 서버 메모리에 있어 api 를 재기동하면 처음부터 센다. 그룹을 고치거나 지우면 그 그룹의 차례와 고정이 지워진다

**계정 추가와 되돌리기**:
- 계정 추가: 토큰을 넣은 계정 폴더 준비, 커넥션 1개 추가, 그룹 멤버에 추가(`PUT /api/v1/connection-groups/{id}`)
- 한 계정만 잠시 빼기: 그룹 멤버에서 뺀다
- 되돌리기: 쓰는 쪽의 `connection_group_id` 를 지우고 기존 커넥션 `connection_id` 로 되돌린다

**점검**:
- `GET /api/v1/connection-groups/{id}` 응답의 멤버별 `circuit_breaker_state` 가 `OPEN` 이면 지금 빠져 있는 계정이다
- `POST /api/v1/connection-groups/{id}/test` 로 멤버별 연결을 확인한다

---

### 시나리오 K: 개발 작업 상태 알림 구성 [CR-164]

개발 작업 상태가 바뀔 때마다 다른 서비스(예 bp-office)로 보내는 구성입니다. 상태 원천과 API 는 API 가이드 § 26 에 있습니다.

1. 받는 쪽 토큰을 Aimbase 서버 환경변수에 넣습니다. 값은 연결 설정, 워크플로우, 문서에 쓰지 않습니다
2. 연결을 `type=HTTP` 로 만들고 `auth` 를 `{"type": "API_KEY", "in": "header", "name": "<받는 쪽 머리값>", "value_env": "<환경변수 이름>"}` 로 둡니다
3. 워크플로우를 만들고 `trigger_config` 를 `{"type": "event", "event": "DEV_WORK_ITEM_STATUS_CHANGED"}` 로 둡니다. 단계는 `http_request` 하나로, 본문을 `{{input.work_item_id}}`, `{{input.status}}`, `{{input.reported_at}}` 같은 입력 칸으로 짭니다. `error_handling` 에 재시도를 둡니다
4. `POST /api/v1/dev-work-items/{작업 번호}/status` 로 한 번 보고하고 워크플로우 실행 기록에 알림 run 이 생겼는지, 받는 쪽에 들어갔는지 봅니다
5. 감사 기록(도구 실행 기록)의 `requestHeaders` 에서 받는 쪽 머리값이 `***` 인지 봅니다

**장애 대응**:
- 알림 run 이 실패하면 실행 기록에서 재실행합니다. 같은 입력이라 받는 쪽은 같은 보고를 중복으로 거릅니다
- 알림 run 이 아예 없으면 워크플로우가 활성인지, `trigger_config` 의 `type`, `event` 철자가 맞는지 봅니다. 같은 값을 다시 보고하면 바뀐 것이 없어 알림이 나가지 않습니다
- 이벤트 트리거를 단 워크플로우는 그 테넌트의 모든 상태 변경마다 돕니다. 보내지 않을 동안은 비활성화합니다

---

### 시나리오 Q: 도구 실행 전 승인 켜기 [CR-185]

환불처럼 되돌리기 어려운 도구를 AI 가 부르기 전에 위젯 사용자의 승인을 받게 하는 구성입니다. 흐름과 API 는 API 가이드 § 31 에 있습니다.

1. 대상 도구를 쓰는 워크플로우(도구 단계)와 예약이 있는지 봅니다. 있으면 그 길은 정책을 켜는 순간 실패합니다
2. Policies 에서 규칙 타입 「도구 실행 전 승인」으로 정책을 만들고 대상 도구와 안내 문구를 넣습니다
3. 필요하면 플랫폼 설정 `chat.approval-timeout-seconds` 를 바꿉니다(10 ~ 240초)
4. 위젯에서 그 도구를 부르는 질문을 하고 카드가 뜨는지, 승인하면 실행되고 거절하면 AI 가 다른 길로 답하는지 봅니다
5. `pending_approvals` 에 `approval_channel = chat` 줄이 생기고 정한 사람과 시각이 남았는지 봅니다

**장애 대응**:
- 카드가 뜨지 않고 「위젯 대화에서만 실행할 수 있습니다」로 실패하면, 스트림이 아닌 대화이거나 Claude CLI 연결의 실행기가 옛 판입니다
- 카드가 뜬 채 응답이 끊기면 위젯과 서버 사이 프록시의 읽기 한도를 봅니다. 기다리는 동안 15초마다 빈 줄이 갑니다
- 정책을 되돌리려면 정책을 비활성화합니다. 다음 도구 호출부터 묻지 않습니다. 이미 떠 있는 카드는 그대로 승인, 거절할 수 있습니다

---

## 5. 운영 주의사항

### 보안
- LLM API Key는 Connection의 `config` 필드에 암호화 저장됨. UI에서 마스킹 표시
- 시스템 API Key는 발급 시 1회만 노출 — 분실 시 재발급 필요
- 테넌트 간 데이터 격리는 Database-per-Tenant로 보장. 교차 접근 불가
- 로그인 없이 열리는 상태 확인 주소는 `/actuator/health`, `/actuator/info`, `/actuator/metrics`, `/actuator/prometheus` 뿐입니다. 그 밖의 `/actuator/**` 는 401(로그인한 요청은 403)이며, 앱 기능을 `/actuator` 아래에 두지 않습니다 [CR-255]

### 성능
- RAG 인제스션(`sync`)은 대용량 파일 시 수 분 소요 가능. 비동기 처리됨
- pgvector HNSW 인덱스는 대량 데이터 시 빌드 시간이 증가. 오프피크에 실행 권장
- 워크플로우 DAG 실행은 Virtual Threads 기반. 병렬 스텝 자동 분배

### 임베딩
- 기본 모델: BGE-M3 (1024차원, 로컬 실행)
- OpenAI text-embedding-3-small 선택 가능 (외부 API 호출)
- 모델 변경 시 해당 소스의 전체 재인제스션 필요

### 정책
- priority 숫자가 높을수록 먼저 평가
- 첫 DENY 또는 REQUIRE_APPROVAL 매칭 시 평가 중단
- 정책 변경 후 `simulate`로 반드시 검증
- 「도구 실행 전 승인」 대상 도구는 위젯 대화 밖에서는 실행되지 않는다. 워크플로우와 예약에서 쓰는 도구를 대상으로 선택하지 않는다 (CR-185)

### 컨텍스트·토큰 효율 운영 (CR-048)

**SessionToolRegistry (Deferred Tool 스키마 런타임 주입)**
- 세션 초기 활성 도구: `Read`, `Edit`, `Grep`, `Bash`, `TodoWrite`, `ToolSearch`, `ReadToolResult` (기본값)
- 그 외 도구는 이름+1줄 설명만 system prompt 후미 텍스트 블록에 노출됨. 모델이 `ToolSearch`로 검색해야 스키마 주입됨
- 기본 활성 세트 변경은 PlatformSettings `deferred_tool.default_active` 수정 (CR-040)
- 세션 종료(24h TTL) 시 레지스트리 엔트리 자동 삭제. Redis 백업 사용 시 `SESSION_TOOL_REG:{sessionId}` 키 확인 가능

**Tool Result Storage (TTL 24h)**
- 81920B 초과 tool result는 `tool_result_storage` 테이블에 원본 저장 + 체인에는 요약 stub 주입
- `expires_at < NOW()` 레코드는 일일 스케줄러로 삭제. 수동 삭제 시 `DELETE FROM tool_result_storage WHERE expires_at < NOW()`
- 모니터링: `aimbase.tool_result_storage.size_bytes` Micrometer gauge. 급증 시 임계치(기본 81920B) 조정 검토
- 트러블슈팅:
  - 모델이 "이전 결과가 보이지 않음" 보고 → 해당 result_id 만료 또는 타 세션 이관 확인
  - `ReadToolResult` 403 → 감사 로그(`TOOL_RESULT_READ`)에서 session_id 불일치 사례 확인
  - 테이블 비대화 → 임계치 상향 또는 TTL 단축(세션 TTL 범위 내)

**Adaptive Thinking 동적 조정**
- ADAPTIVE 모드 커넥션만 동적 budget 적용. DISABLED/ENABLED는 기존 동작 유지
- 공식 설정 키 5종은 PlatformSettings에서 런타임 조정 가능:
  - `adaptive_thinking.base_budget` (4000)
  - `adaptive_thinking.tool_calls_multiplier` (1.5)
  - `adaptive_thinking.error_multiplier` (2.0)
  - `adaptive_thinking.long_question_multiplier` (1.3)
  - `adaptive_thinking.cap` (32000)
- A/B 튜닝: `session_metadata.thinking_budget` + 당 턴의 재시도/에러 발생 여부를 주기 집계하여 공식 조정
- 비용 모니터링: 특정 테넌트의 thinking_budget 평균이 지속 상승하면 cap 하향 또는 공식 완화 검토

---

### 시나리오 K: 테넌트/프로젝트 시스템 지침 운영 [CR-049]

테넌트 관리자가 코드 배포 없이 자신의 테넌트(또는 특정 프로젝트)에 대해 시스템 지침을 편집할 수 있다. 우선순위는 PROJECT > TENANT > GLOBAL이며 cascade append로 병합된다(BIZ-098).

**적용 단계**:
1. **테넌트 관리자 로그인** → 좌측 메뉴 "설정" → "시스템 지침" 탭 진입
2. monaco editor에서 지침 본문 작성 (markdown). 예: "본 테넌트는 결제 도메인이며 PCI-DSS 준수를 항상 명시할 것"
3. 우측 미리보기 패널에서 `GLOBAL + TENANT + PROJECT` 합산 결과 확인
4. 길이 진행 바가 노란색(8KB 초과) 경고 시 압축 또는 분리
5. "저장" 클릭 → version 자동 증가 + audit_log 기록

**프로젝트 단위 지침**:
- 프로젝트 상세 페이지 → "프로젝트 지침" 탭에서 동일 절차
- 프로젝트 지침은 해당 프로젝트 컨텍스트에서만 cascade 마지막 단계로 append됨

**권한 규칙**:
- 슈퍼어드민: GLOBAL 편집 가능 (`/platform/prompt-templates`)
- 테넌트 관리자: TENANT/PROJECT 편집 가능
- 일반 사용자: 메뉴 노출 안 됨

**운영 주의**:
- secret 패턴(API_KEY=, sk-, ghp_ 등) 입력 시 인라인 경고 + audit_log 기록. 저장은 진행되지만 시스템 프롬프트로 그대로 노출되므로 별도 비밀 저장소(Connection 환경변수 등)로 옮기기 권장
- cascade 합산 길이 8KB 초과는 경고만 발행하고 잘라내지 않는다 — 토큰 비용 직결이므로 주기적으로 정리
- 버저닝은 prompt_templates.version 컬럼 재사용 — 이전 버전 비교는 DB 직접 조회 또는 향후 별도 UI

---

### 시나리오 L: 장기 세션 재개 + 압축 경계 [CR-049]

자동 압축으로 잘려나간 장기 대화를 사용자가 무손실 재개할 수 있다.

**자동 동작**:
- ContextWindowManager가 토큰 임계 초과를 감지해 압축 수행 시, 압축된 메시지 그룹 뒤에 `COMPACT_BOUNDARY` 메시지를 자동 INSERT
- boundary_meta JSONB에 `{summary, compacted_count, tokens_saved}` 저장
- LLM 컨텍스트 직렬화 시 본문은 전달되지 않고 메타데이터로만 전달

**사용자 동작**:
1. Chat 페이지 좌측 대화방 목록에서 압축 경계가 있는 세션은 "재개" 버튼 노출
2. 클릭 시 `POST /sessions/{id}/resume` 호출 → 가장 최근 boundary 이후 메시지 + preserved_context 반환
3. MessageList에 `CompactBoundaryDivider` 컴포넌트가 표시됨 (접기/펼치기 가능, summary + "N개 메시지 / Xk 토큰 절약" 메타)
4. 위쪽 압축 메시지는 기본 접힘 — 펼치면 이전 맥락 표시(보존된 부분만)

**제약**:
- 24h TTL 이내 active 세션만 (BIZ-002). 만료 세션은 향후 archived 별도 조회로 분리
- 본인(user_id 일치)만 재개 가능
- 진행 중(streaming) 세션은 409 — 중지(abort, CR-046) 후 재개

**운영 모니터링**:
- Resume 사용률(=호출 수 / boundary 보유 세션 수)
- boundary 평균 tokens_saved
- 압축 빈도 비정상 증가 시 컨텍스트 임계값 검토

---

### 시나리오 M: Stop Hook 검증 게이트 운영 [CR-049]

사용자 정의 검증 hook(예: TodoWrite 미완료 차단, 테스트 FAIL 차단)이 실효성을 갖도록 STOP hook BLOCK 시 루프 재진입이 강제된다.

**동작 흐름**:
1. 도구 루프 종료 직전 STOP hook이 동기 호출됨 (BIZ-096 게이팅 hook)
2. hook 결과가 BLOCK이면 BLOCK reason을 새 user 메시지로 주입하고 루프 재진입
3. 모델은 reason을 보고 보완 작업 수행 → 다시 종료 시도
4. 동일 BLOCK reason이 한 턴 내 3회 초과 누적되면 강제 종료 + 사용자에게 시스템 메시지로 알림 (BIZ-097)

**Hook 등록 예 (관리자)**:
- 정책 페이지에서 STOP hook 등록 → script로 TodoWrite 상태 검사
- 미완료 todo 존재 시 `{ decision: 'BLOCK', reason: 'TODO 미완료: 인증 모듈 테스트' }` 반환

**운영 모니터링**:
- BLOCK → 재진입 → PASS 전환율(검증 hook 효과 지표)
- 동일 reason 3회 초과 강제 종료 발생률 — 임계값 조정 후보
- max_iterations 우선 종료 vs BIZ-097 강제 종료 비율

### 시나리오 O: OCR 운영 (Tesseract) [CR-092]

전통적 OCR. Vision 모델(CR-061) 우회와 분리. 결정론·오프라인·비용 0.

**적용 경로 2가지**:
1. BE `PdfTextExtractor` 자동 fallback — 위젯/채팅 PDF 첨부 시 텍스트 < 50자(BIZ-107)면 자동 OCR
2. `ocr_image` Built-in Tool — Claude CLI/워크플로우/직접 호출에서 자율 사용 (`McpExposurePolicy.CLI` 노출)

**기동 점검**:
- 사이드카 Docker 컨테이너에 `tesseract-ocr-kor` 설치 확인:
  ```bash
  docker exec aimbase-sidecar tesseract --list-langs | grep -E "kor|eng"
  ```
- `global_config` 4 키 확인 (V65 마이그레이션):
  ```sql
  SELECT config_key, config_value FROM global_config WHERE config_key LIKE 'aimbase.ocr.%';
  ```
- application.yml: `aimbase.ocr.enabled=true` (기본). 임시 OFF: `AIMBASE_OCR_ENABLED=false`

**언어팩 추가 (BIZ-106 화이트리스트 외)**:
1. 사이드카 Dockerfile 의 apt 라인에 `tesseract-ocr-<lang>` 추가
2. `rag_pipeline/tools/ocr.py` `_LANGUAGE_WHITELIST` 에 lang code 추가
3. 사이드카 이미지 재빌드 + 재기동
4. (선택) `global_config` `aimbase.ocr.languages` 갱신

**페이지 상한 조정 (BIZ-105)**:
- `aimbase.ocr.max-pages` 키 또는 `AIMBASE_OCR_MAX_PAGES` 환경변수
- 50 페이지 OCR ≈ 150s, 100 페이지 ≈ 300s — SLA 영향 확인 후 조정
- 초과 시 응답에 `truncated: true, total_pages: N, pages: [...50개...]` 반환

**모니터링 포인트**:
- `PdfTextExtractor` 로그: `"PDF text < 50 chars (got X), falling back to OCR ..."` — 스캔 PDF 비율 추정
- `ocr_image` Tool 호출 메타: 감사 로그에 `characterCount`, `languages` 기록
- 실패 패턴: `tesseract_not_installed` (언어팩 누락 / 바이너리 부재), `ocr_dependencies_missing` (pytesseract/pdf2image 미설치), `pdf2image_failed` (poppler-utils 부재 또는 손상 PDF)

**Vision 모델(CR-061)과 선택 기준**:
- 결정론 / 오프라인 / 비용 0 → CR-092 OCR
- 손글씨 / 표 레이아웃 / 일회성 채팅 응답 → CR-061 Vision
- RAG 인제스션은 OCR 기본, 위젯 채팅은 Vision 기본
- BE `PdfTextExtractor` 만 자동 fallback (호출자 선택 불필요)

### 시나리오 N: 임베드 위젯 SDK 온보딩 [CR-058]

새 소비앱(예: OMS / Rescue) 이 채팅 + 워크플로우 진행 가시화 + RAG 출처 카드를 자기 UI 에 얹을 때의 표준 절차.

**1) Aimbase 관리자 작업 (운영자)**
```bash
# ① 소비앱 전용 API Key 발급 (§ 2-4 참조)
curl -X POST $AIMBASE/api/v1/platform/api-keys \
  -H "Authorization: Bearer $SUPER_ADMIN_JWT" \
  -H "Content-Type: application/json" \
  -d '{"name":"OMS 위젯 BFF", "domainApp":"oms", "tenantId":"rescue_prod"}'
# → apiKey 는 BFF env 에만 저장, 브라우저 번들 금지

# ② 소비앱 origin 을 화이트리스트에 추가
psql -U platform -h localhost -p 5432 aimbase_master \
  -c "UPDATE global_config SET config_value='https://oms.company.com',
      updated_by='ops', updated_at=NOW()
      WHERE config_key='widget.allowed-origins';"
```

**2) 소비앱 BFF 구현 (소비앱 개발자)**
- `/my-bff/aimbase-token` 엔드포인트 신설 — 인증된 사용자 요청에 한해 Aimbase 로 프록시
- API Key 는 서버 환경변수 (`AIMBASE_API_KEY`) 로만 보관
- 요청 시 `user_ref`, `project_id`, `origin`(고정) 을 첨부하여 Aimbase 에 단기 JWT 요청

**3) 소비앱 브라우저 통합 (프론트엔드)**
- 위젯 마운트 시 `authResolver()` 로 BFF 호출 → 토큰 수신
- `/api/v1/chat/completions` 는 `Authorization: Bearer` 헤더, SSE 구독은 `?access_token=` 쿼리
- `refresh_after` 초 경과 시 BFF 재호출로 토큰 갱신

**4) 검증 체크리스트**
- [ ] 소비앱에서 `OPTIONS /api/v1/chat/completions` 프리플라이트 200 확인
- [ ] `issue-widget-token` 성공 응답의 `scopes` 가 기대값과 일치
- [ ] 채팅 SSE `done` 이벤트 payload 에 `citations` 가 포함 (`rag_source_id` 지정 시)
- [ ] 워크플로우 실행 후 `GET /workflows/runs/{runId}/subscribe` 구독 → `workflow.snapshot` + `workflow.step` + `workflow.done` 순 수신

**문제 해결**:
- CORS 거부 → `widget.allowed-origins` 에 origin 이 빠졌거나 프로토콜/포트 불일치. 캐시 5분 TTL 대기 또는 재시작
- 401 "API Key is required to issue widget token" → BFF 가 JWT 로 호출함. 반드시 `X-API-Key` 헤더로
- 400 "origin is not allowed" → 토큰 발급 시 바디의 `origin` 과 화이트리스트 불일치
- SSE 연결은 되는데 아무 이벤트도 안 옴 → 런이 이미 종료됨(완료/실패) 가능. `GET /workflows/{id}/runs/{runId}` 로 상태 선확인

---

## 변경 이력

| 버전 | 날짜 | 변경 내용 |
|------|------|----------|
| v3.69.2 | 2026-12-27 | **CR-265 순환 실행의 사람 판단** (§ 3-5). `cyclic` 에서 같은 HUMAN_INPUT 에 다시 도달하면 다시 승인 대기 |
| v3.69.1 | 2026-12-26 | **CR-263 맥 음성 서버 우선순위와 받아쓰기 구간별 처리 시각** (§ 2-27). 맥이 바쁠 때 받아쓰기가 늦어지지 않게 하는 등록값, 늦은 단계를 찾는 기록 |
| v3.69.0 | 2026-12-25 | **CR-261 발음 사전** (§ 2-11). 관리 화면 「발음 사전」 에서 약어를 읽는 발음을 회사별로 등록. 테넌트 V104 |
| v3.68.0 | 2026-12-24 | **CR-260 같은 대화의 새 질문** (§ 2-10). 앞 답이 멈추기를 기다리는 상한 `platform.chat.takeover-wait-ms` 추가 |
| v3.67.0 | 2026-12-24 | **CR-259 소리를 만드는 대로 보내기** (§ 2-11, § 2-20). 맥 음성 엔진과 api 의 반영 순서, 설정 `widget.tts.stream-enabled`(처음 값 꺼짐), `tts.stream-stall-seconds`(마스터 V103) |
| v3.66.2 | 2026-12-24 | **CR-258 조회 위임 여러 개** (§ 2-26). 앱마다 위임 대상 연결을 두고 한 토큰에 함께 보냄 |
| v3.66.1 | 2026-12-21 | **CR-256 개발기 옛 이름 삭제** (§ 2-28). 59 옛 연결, 묶음, 공용 실행기 지정 삭제와 작업 정의 비활성, 개발기 배포 대상에서 옛 실행기 제외 |
| v3.66.0 | 2026-12-21 | **CR-256 실행기와 연결 이름 vmr 로 변경** (§ 2-28). 실행기 `aimbase-agent-vmr-ai-office`(`cli-runner-vmr-ai-office`), bootstrap 대상 `vmr-ai-office` 와 단계 `assistant`, `copy-accounts`, 옛 실행기와 같이 두는 순서 |
| v3.65.0 | 2026-12-18 | **CR-255 원격 도구 이름, 서버 파일 도구, 상태 확인 주소** (§ 3-13, § 4 시나리오 G, § 5). 실행기 기본 도구와 서버 도구의 이름이 같으면 서버 도구를 사용함. 서버 파일 도구는 회사 폴더 안에서만 열리고 서버 셸 도구는 없음. 로그인 없이 열리는 `/actuator` 주소는 네 가지임 |
| v3.64.0 | 2026-12-18 | **CR-254 맥 음성 서버 자동 시작과 API 키 거절** (§ 2-10, § 2-11, § 2-27). 맥이 켜지면 로그인하지 않아도 8292, 8392 가 켜지게 등록하는 방법, 확인과 되돌리기. Claude 가 API 키를 거절했을 때의 사유 |
| v3.63.1 | 2026-12-17 | **CR-251 맥 음성 포트 접속 제한** (§ 2-11, § 2-27). 맥 방화벽으로 8292, 8392 에 접속할 주소를 제한하는 방법, 평문 포트 전달 안내를 암호화 포트로 바꿈 |
| v3.63.0 | 2026-12-16 | **CR-251 bp-office 회의, 음성, 새 회사 준비 설치 단계** (§ 2-10). `chaws-bootstrap.sh` 단계 `conference`, `voice`, `prepare`. bp-office 실행기의 Claude 프로세스 상한 3 을 6 으로 |
| v3.62.5 | 2026-12-16 | **CR-250 테넌트 재활성화** (§ 테넌트 관리, 시나리오 E). 실패하면 정지 그대로이고, 연결이 없는 `active` 테넌트는 같은 요청으로 다시 연결 |
| v3.62.4 | 2026-12-16 | **CR-248 운영 실측** (§ 문서 검색 서버). 글 넣기 1,542건을 이어 돌린 최대 사용량 4.0GB |
| v3.62.3 | 2026-12-15 | **CR-248 쉬는 연결** (§ 문서 검색 서버). 환경변수 `MCP_KEEP_ALIVE_SECONDS`(75) |
| v3.62.2 | 2026-12-15 | **CR-248 올리는 순서** (§ 문서 검색 서버 「올리기」). CR-248 을 처음 올릴 때는 api 를 먼저 올린다 |
| v3.62.1 | 2026-12-15 | **CR-248 문서 검색 서버 글 넣기 차례** (§ 문서 검색 서버). 글을 한 번에 한 건만 넣고 바쁨은 503 과 `Retry-After`, 환경변수 `INGEST_MAX_CONCURRENCY`, `INGEST_WAIT_SECONDS`, `INGEST_RETRY_AFTER_SECONDS`. 연결 확인을 핑으로 바꿈 |
| v3.62.0 | 2026-12-15 | **CR-247 회의 듣기와 맥 구간 암호화** (§ 2-27). 회의 듣기 런타임 설정 14개(마스터 V102), 맥 받아쓰기 서버와 음성 엔진의 TLS 포트(8292, 8392)와 연결 config `tls_cert_sha256`, 회의 경로 nginx 설정 |
| v3.61.1 | 2026-12-14 | **CR-240 문서 검색 서버 올리기 안내 보정** (§ 2-10). 이미지를 다시 만들 때 손으로 하던 도커 디스크 확인과 빌드 캐시 삭제 안내를 배포 스크립트의 자동 확인(CR-242)으로 바꿨습니다 |
| v3.61.0 | 2026-12-13 | **CR-245 회사 시스템 연결 끄기와 다시 켜기** (§ 3-1). 연결 작업 표에 끄기, 다시 켜기. 회사 시스템 DB 연결의 꺼짐 동작과 감사 기록 |
| v3.60.2 | 2026-12-13 | **CR-241 연결 시험 실패 구분** (§ 3-1). 회사 시스템 DB 연결 시험의 `reason_code` 별로 볼 곳 |
| v3.60.1 | 2026-12-13 | **CR-243 api 의 검색 서버 재연결** (§ 2-10). api 가 검색 서버에 붙지 못하거나 끊기면 60초마다 스스로 다시 붙으므로 「api 를 다시 만든다」, 「`docker compose restart api`」 안내를 지우고 점검 기록(`Reconnected`, `still unavailable`)을 적었습니다. 붙기 전의 찾기와 글 넣기는 대체 경로 대신 503 「RAG sidecar is connecting. Retry shortly.」 로 답합니다. |
| v3.60.0 | 2026-12-13 | **CR-242 되돌리기 사본과 로그 상한** (§ 2-8, § 2-10, § 2-23). 되돌리기 꼬리표를 서비스마다 `pre-<서비스>-<시각>` 하나만 남기고 이미지를 만들기 전에 옛 것을 지움, 정상이 아닌 컨테이너는 그대로 둠, 같은 이미지 이름을 쓰는 다른 서비스 보호, `scripts/keep-pre-image.sh`(`prune-pre-images.sh` 대신). 이미지 빌드 전과 빌드 중 도커 디스크 확인(`BUILD_DISK_MAX_PCT` 85, `BUILD_DISK_STOP_PCT` 95, `BUILD_DISK_IMAGE_TIMES` 1, `deploy-backup/build-disk.log`). 배포 대상 `<서버>-compose`. chaws 컨테이너 로그 상한(json-file 50MB 3개) |
| v3.59.0 | 2026-12-12 | **CR-240 운영 chaws 문서 검색 서버** (§ 2-10 문서 검색 서버). rag-pipeline 서비스와 api 연결 켜기, 배포 대상 `chaws-rag-pipeline`, `rag.env`, 사이드카 도구를 허용 목록으로 거르는 노출 판정 |
| v3.58.0 | 2026-12-10 | **CR-235 api 재기동 뒤 남은 run 정리** (§ 장애 대응, 설정값). 진행 중 run 의 살아 있음 기록과 5분 끊긴 run 을 `failed`(`heartbeat_lost`)로 닫는 감시기, 설정 2개 |
| v3.57.0 | 2026-12-10 | **CR-237 API 키만 있는 설치** (bp-office 실행기 절). 실행기 계정 폴더 `api-key.json`, 설치 단계 `api-key`(`CLAUDE_API_KEY`), `connections` 의 API 키 계정, 충돌 오류 `cli_account_auth_conflict`, 빈 Aimbase 첫 준비 순서 |
| v3.56.0 | 2026-12-10 | **CR-233 위젯 조회 위임** (§ 2-26). 위임 대상 HTTP 연결 config `delegation`(머리글, 방법)과 AI 도우미 연결 조건(API 연결 또는 `tool_mode` `AIMBASE` Claude CLI 연결, `exposed_tools` `http_request`) |
| v3.55.0 | 2026-12-09 | **CR-231 운영 bp-office 실행기** (§ 2-10). chaws 실행기 `aimbase-agent-bp-office`(Claude CLI 와 Codex CLI), 연결 묶음 `cli-runner-bp-office-rr`, `cli-runner-bp-office-codex`, 연결 `cli-runner-bp-office-001`, 설치 스크립트 대상 `bp-office` 와 단계 `codex-login` |
| v3.54.1 | 2026-12-05 | **CR-226 단계 첨부 PDF 전체 전달**. 워크플로우 단계 첨부 행에 PDF 상한 설정 세 개와 실패 머리, 실행 기록 `[첨부]` 줄의 쪽 수와 글자 수 |
| v3.54.0 | 2026-12-05 | **CR-199 스킬 스크립트 단계** (§ 3-5). 워크플로우 단계 「스킬 스크립트」 로 스킬 묶음 스크립트를 돌려 값을 거르고 정리한다. stdout JSON 객체를 다음 단계가 `{{단계.output.칸}}` 으로 쓴다 |
| v3.53.1 | 2026-12-05 | **CR-222 코치 DB 접속값** (§ 2-25). 코치 연결 지시문의 DB 비밀번호를 실행기 환경변수 `AXOPM_DB_*` 로 옮김, 처음 세우는 순서와 증상 표 보완. 실행기 기록은 지시문을 글자 수로만 남김 |
| v3.53.0 | 2026-12-04 | **CR-221 AXOPM AWS 서버** (§ 2-25). 서버 정의와 compose, 처음 세우는 순서, 59 에서 `axopm_companyA` 를 옮기는 스크립트와 다시 맞추기, 관리 API 터널 |
| v3.52.1 | 2026-12-04 | **CR-219 Codex 한도가 풀리는 시각** (Codex CLI 연결). 한도 실패 run 의 `error.resetsAt` 과 실행기 시간대 |
| v3.52.0 | 2026-12-04 | **CR-217 소비앱 회사 준비 키와 공용 실행기** (§ 2-24). 회사 준비 키 발급, 공용 실행기 지정, bp-office 실행기의 회사 계정 폴더 볼륨, `cli.shared-runner.mcp-token-ttl-hours`, CLI 사용 테넌트 설정 |
| v3.51.0 | 2026-12-04 | **CR-215 회사 시스템 DB 연결** (§ 3-1). DATABASE 연결, 비밀번호 가림, 쓰기 권한을 보는 연결 시험, 플랫폼 설정 `company-db.*` |
| v3.50.1 | 2026-12-04 | **CR-216 토큰 스크립트** (시나리오 H). `cli-token.py` 가 좁은 터미널에서 꺾여 찍힌 토큰과 두 줄로 붙여 넣은 토큰을 이어 받는다 |
| v3.50.0 | 2026-12-04 | **CR-211 소비앱별 운영 서버 배포 구조** (§ 2-8, § 2-10, § 2-23). 우진비드 AWS 서버도 운영 3PL 서버와 같이 `WJBID_COMMIT` 으로 커밋을 지정해 별도 worktree 에서 빌드하고 `deployed.log` 에 기록합니다. 두 서버 모두 `origin/main` 에 없는 커밋은 거절합니다. 브랜치 규칙은 `docs/인계/Aimbase_개발_인계서.md` § 5 입니다. 배포 순서를 `deploy/release.sh` 하나로 통합하고 서버마다 다른 값은 `deploy/servers/<서버>.sh` 로 분리했습니다. 명령(`chaws-be`, `wjbid` 등)과 커밋 지정(`CHAWS_COMMIT`, `WJBID_COMMIT`)은 그대로입니다. 우진비드 AWS 서버도 그 서비스만 다시 생성하고(`--no-deps`), api 배포 전에 문서 해석기를 기동합니다. 운영 3PL 서버 설치 스크립트는 bp-wms 워크플로우를 다시 등록할 때 `compose` 단계에도 커넥션을 넣고, 연결 안내문을 바꾸는 `prompt` 단계를 둡니다(§ 2-10) |
| v3.49.2 | 2026-12-02 | **CR-213 기본 모델과 예비 모델** (§ 2-14). 기본 모델 claude-sonnet-5-5, 예비 모델 설정 `llm.fallback-models`, 모델이 종료될 때 바꿀 곳, API 키 방식 Claude 연결의 요청값 |
| v3.49.1 | 2026-12-02 | **CR-212 Codex LLM_CALL 도구 없음** (§ 2-9). Codex 연결의 워크플로우 `LLM_CALL` 단계는 도구 없이 돈다 |
| v3.49.0 | 2026-11-30 | **CR-210 실행기 Codex CLI 계정** (§ 2-9). Codex 계정 로그인, Codex CLI 연결 만들기, 실행기 Codex 설정, 사용 한도 확인 |
| v3.48.0 | 2026-11-30 | **CR-192 단계 시한과 실행기 턴 시한** (시나리오 장기 AGENT_CALL turn timeout 정렬). 실행기 `AIMBASE_RUNNER_MAX_TURN_TIMEOUT_SECONDS`(3600), api `ANTHROPIC_CLI_TURN_TIMEOUT_MARGIN_SECONDS`(60). AGENT_CALL 단계 `timeout_ms` 가 실행기 턴 시한이 된다 |
| v3.47.1 | 2026-11-29 | **CR-207 검색 문턱 척도** (§ 3-9). 검색 설정의 유사도 문턱은 벡터 유사도(코사인)와 견줍니다. 사이드카 재정렬이 테넌트 요청에서 다시 돕니다 |
| v3.47.0 | 2026-11-27 | **CR-204 대화 일괄 완전 삭제** (Chat 런타임 설정). `chat.purge.retention-days`(30), `chat.purge.batch-limit`(200). 삭제 표시된 대화는 그 일수 뒤 자동 완전 삭제, 소비앱 서버는 `POST /conversations/purge` 로 바로 완전 삭제 |
| v3.46.0 | 2026-11-27 | **CR-206 사무소별 지식 자료** (§ 2-5). 위젯 토큰에 허용 자료를 싣는 운영 흐름. 위젯 토큰은 지식 자료 API 중 청크 원문 조회만 부른다 |
| v3.46.0 | 2026-11-27 | **CR-205 채팅 분당 요청 한도** (§ 2-2). 위젯 토큰 요청을 따로 세는 구독 칸 `chatRpmLimit`, 플랜별 초기값 `plan.<플랜>.chat-rpm-limit`, 「구독 관리」 화면의 칸 |
| v3.45.1 | 2026-11-19 | **CR-201 되돌리기 이미지 정리** (§ 2-8, § 2-10). wjbid, chaws 배포가 healthy 로 끝나면 이미지마다 `pre-<시각>` 태그를 최근 `PRE_IMAGE_KEEP` 개(기본 2)만 남기고 지운다. 지울 대상만 보는 명령 |
| v3.45.0 | 2026-11-16 | **CR-196 1년 토큰 화면과 만료 알림** (§ 2-10, § 2-22, § 3-1). 연결 관리가 검색되는 목록이 되고 연결 수정 창에서 1년 토큰을 넣는다. 플랫폼 메뉴 「실행기 계정 토큰」 에서 모든 테넌트 계정 폴더를 보고 Aimbase 관리 계정 토큰을 넣는다. 매일 09:00 만료 문턱(30, 7, 1, 0일 전)에 bp-notification 으로 이메일과 문자를 보낸다 |
| v3.44.0 | 2026-11-16 | **CR-196 계정 1년 토큰** (§ 2-10, § 2-13, 시나리오 H, P). 실행기는 계정 폴더의 `oauth-token.json` 으로만 CLI 를 띄우고(`CLAUDE_CODE_OAUTH_TOKEN`), 없거나 기한이 지난 계정은 막는다. `token` 단계가 이 파일을 쓰고 로그인 파일의 1년 토큰을 옮긴다. 계정 로그인 절차와 CR-194 인증 파일 끼워 넣기를 걷어냄. PC 는 `scripts/cli-token.py` 또는 손으로 만든 파일 |
| v3.43.0 | 2026-11-16 | **CR-194 일반 화면 실행기 계정 묶음** (§ 2-10). 계정 하나짜리 위젯 연결 대신 계정마다 연결과 묶음 `cli-runner-bp-wes-assist-rr`. 로그인 계정 work01, work02, work03 |
| v3.42.0 | 2026-11-16 | **CR-194 bp-wes 일반 화면 실행기** (§ 2-10). 실행기 `aimbase-agent-wes-assist`, 조회 계정 `wes_assist_ai`, 위젯 연결 `cli-runner-bp-wes-assist-001` 을 59 와 운영에 세우는 차례. `./deploy.sh agent-wes-assist`, `chaws-agent-wes-assist`, `chaws-bootstrap.sh connections wes-assist` |
| v3.40.0 | 2026-11-16 | **CR-197 HTTP 연결 주소 값 인증** (§ 3-1). `auth.in=query` 로 인증키를 요청 주소 값에 싣는다. 기록, 도구 결과, 응답에 되돌아온 인증값과 연결 조회 응답의 `auth.value` 를 가린다 |
| v3.39.0 | 2026-11-15 | **CR-193 검사 반복 코드 대조** (§ 3-5). 검사 반복 config `code_check` 로 회차마다 스킬 스크립트를 돌려 판정과 다음 작성 지적에 더한다. 스크립트 입출력 규약과 실패 처리 |
| v3.38.0 | 2026-11-14 | **CR-191 플랜별 분당 요청 한도** (§ 2-2). 테넌트 생성과 플랜 변경 때 그 플랜의 기본 한도를 넣는다. 플랜 목록 API, 운영 설정 「플랜」 카드 |
| v3.37.1 | 2026-11-14 | **CR-187 파일 위치 안내** (§ 2-10, § 2-21). 테넌트 프롬프트 틀 `widget.artifact-out`(테넌트 V90). 실행기 연결 대화에 질문마다 붙는다 |
| v3.37.0 | 2026-11-14 | **CR-187 따로 붙인 실행기의 대화 작업 폴더** (§ 2-10, CR-107 run별 격리 절). 환경설정 `AIMBASE_WORKSPACE_RUNNER_BASES`(`실행기 이름=폴더`), CS 실행기와 api 가 `workspace-wes-cs` 를 `/data/workspace-wes-cs` 로 붙임 |
| v3.36.2 | 2026-11-13 | **CR-182 파일 만들기 CLI 경로 보정** (§ 2-17). 실행기 연결은 계산 도구 통로(`/mcp-data`)로 `create_file` 을 부르므로 api 와 실행기를 함께 올린다. 파일 만들기가 바뀌면 그 대화의 CLI 를 다시 기동한다 |
| v3.36.1 | 2026-11-13 | **CR-186** (§ 2-20) 설정 `widget.voice.connect-timeout-seconds`, 맥 서버를 다시 켰을 때 안내. API 가이드 절 번호 § 35 로 바로잡음 |
| v3.36.0 | 2026-11-13 | **CR-185 도구 실행 전 승인** (§ 3-2, § 4 시나리오 Q, § 5). 정책 규칙 타입 「도구 실행 전 승인」(대상 도구, 안내 문구), 플랫폼 설정 `chat.approval-timeout-seconds`, 대상 도구는 위젯 대화 밖에서 실행되지 않음, CLI 연결은 실행기 재배포 필요 |
| v3.35.0 | 2026-11-13 | **CR-183 위젯 데이터 첨부, 계산, 그래프, 수식** (§ 2-21). 첨부 종류 확대, 런타임 설정 `widget.attachment.max-data-bytes`, `max-text-bytes`, `max-text-chars`, `widget.data.*` 7개(마스터 V86), 프롬프트 틀 `widget.data.guide`, `widget.render.chart`, `widget.render.math`(테넌트 V86), CLI 실행기 판, 증상과 조치 |
| v3.34.0 | 2026-11-13 | **CR-186 위젯 답 읽어 주기와 음성 대화** (§ 2-20). 필요한 연결(`tts_local`, `stt_local`), 앞단 nginx 음성 중계 경로, 런타임 설정 `widget.tts.*` 6개와 `widget.voice.*` 8개(마스터 V89), 위젯 토큰 scope `chat:tts`, `chat:voice`, 증상별 조치 |
| v3.33.0 | 2026-11-13 | **CR-181 위젯 옆 창 문서 고치기** (§ 2-19). 고칠 수 있는 문서 조건, 버전 보관(테넌트 V84), 프롬프트 템플릿 `widget.document-edit.*` 4개, 증상별 조치 |
| v3.32.0 | 2026-11-13 | **CR-179 위젯 사용자 선호 기억** (§ 2-18). 런타임 설정 `widget.memory-*` 5개와 `widget.preferences-max-chars`, 프롬프트 틀 `widget.memory-extract`, `widget.user-memory`, 사람 구분은 위젯 토큰 `user_ref` |
| v3.31.0 | 2026-11-13 | **CR-182 위젯 파일 만들기, 저장, 내보내기, 공유 링크** (§ 2-17). api 이미지 `fonts-nanum` 과 환경변수 `AIMBASE_DOCUMENT_PDF_FONT_DIR`, 런타임 설정 `chat.file-create.*`, `chat.export.*`, `chat.share.*`, 앞단 nginx `location /share/`, 프롬프트 틀 `tool.create-file.description` |
| v3.30.0 | 2026-11-13 | **CR-184 위젯 그림 만들기** (§ 2-16). 연결 편집 「그림 모델」, 「그림 품질」, 「그림 연결」, 런타임 설정 `widget.image.*`, 환경변수 `AIMBASE_IMAGE_OPENAI_BASE_URL`, 증상과 조치 |
| v3.29.0 | 2026-11-13 | **CR-180 위젯 옆 창 문서 미리보기** (§ 2-15). api 컨테이너 LibreOffice 변환기와 환경변수 `AIMBASE_PREVIEW_SOFFICE_PATH`, 런타임 설정 `widget.preview-*` 8개(마스터 V83), 증상별 조치 |
| v3.28.0 | 2026-11-13 | **CR-177 위젯 영어 화면** (§ 2-14). 런타임 설정 `widget.feedback-reasons` 항목에 화면 언어별 이름 `labels`. 처음 값 그대로인 곳은 V80 이 영어 이름을 더한다 |
| v3.27.0 | 2026-11-11 | **CR-175 채팅 위젯 대화 기본기** (§ 2-14). 연결 「허용 모델」, 깊게 생각하기 처음 상태, 런타임 설정 `llm.default-model` 과 `widget.feedback-*`, `widget.follow-ups-*`, 프롬프트 틀 `widget.follow-ups`, 「응답 평가」 화면, CLI 연결의 모델 바꾸기와 장애 대응 |
| v3.26.1 | 2026-11-11 | **CR-174 수리 실행기 프로세스 상한** (§ 2-13). 운영 chaws 의 `aimbase-agent-3plgw` 에 `AIMBASE_RUNNER_MAX_PROCESSES` 4, 줄 대기 600초, `mem_limit` 3g. 수리 지시에 변환표 정규화 규칙(배송 속성 세 구분, 기존 구분 우선 매핑) |
| v3.26.0 | 2026-11-10 | **CR-176 같은 글 다른 차례** (§ 2-12). 설정 `aimbase.tts.max-take`(기본 10). 생성기와 api 를 함께 바꿀 때는 생성기를 먼저 올린다 |
| v3.25.0 | 2026-11-09 | **CR-174 bp-3plgw 품고 수리 실행기** (§ 2-13). 전용 실행기 `aimbase-agent-3plgw`, 비밀값 자리, 설치 단계(`bootstrap <단계> 3plgw`), 회신 재시도와 승인 시한 감시 설정, 장애 대응 |
| v3.24.0 | 2026-11-09 | **CR-173 CS 실행기 프로세스 상한** (§ 2-10). `AIMBASE_RUNNER_MAX_PROCESSES`, `AIMBASE_RUNNER_PROCESS_QUEUE_TIMEOUT_SECONDS`, 줄서기와 자리 내기 기록, 59 의 `./deploy.sh agent-wes-cs` |
| v3.23.1 | 2026-11-09 | **CR-173 위젯 공개 주소 정정** (§ 2-10). 운영은 `ai.banpoom.co.kr`, 서버 nginx 설정 파일과 인증서 갱신 |
| v3.23.0 | 2026-11-09 | **CR-173 운영 chaws bp-wes CS 실행기와 위젯 공개 주소** (§ 2-10). 실행기 `aimbase-agent-wes-cs`, `./deploy.sh chaws-agent-wes-cs`, `chaws-bootstrap`, 설치 스크립트 대상 `wes-cs` 와 단계 `widget`, 위젯 통과 경로와 nginx 설정 |
| v3.22.3 | 2026-11-08 | **CR-172 위젯 파일 교차 출처 허용** (§ 2-5). `widget.allowed-origins` 가 위젯 파일 읽기에도 적용된다고 적는다 |
| v3.22.2 | 2026-11-08 | **CR-171 음성 생성기 무음 기준** (§ 2-12). 설정 `aimbase.tts.min-reusable-duration-sec` 과 음색 칸 `silent_peak_db` 를 더했다 |
| v3.22.1 | 2026-11-08 | **CR-170 텍스트 인제스션과 sync** (§ 3-6). `ingest-text` 가 같은 소스의 다른 문서를 지우던 결함을 고쳤다. 이 용도의 소스는 `api` 유형으로 만들고, `api` 소스는 sync 해도 지우지 않는다고 적는다 |
| v3.22.0 | 2026-11-04 | **CR-169 분당 요청 한도 변경** (§ 2-2, § 2-12). 「구독 관리」 화면과 구독 변경 API 로 바꾼다. 0 은 무제한 |
| v3.21.3 | 2026-11-04 | **CR-168 실행기 연결 신호 전용 상한** (§ 2-12). 테넌트마다 분당 60번, 설정 `ratelimit.agent-signal-max-per-minute` |
| v3.21.2 | 2026-11-03 | **CR-168 실행기 연결 신호 요청 한도 제외** (§ 2-12). 실행기 등록과 상태 알림은 테넌트 분당 요청 한도에 세지 않는다 |
| v3.21.1 | 2026-11-03 | **CR-167 운영 요청 한도** (§ 2-12). 운영 chaws `bp_wms` 분당 한도 600, 한도가 실행기 연결 신호에도 걸리는 것 |
| v3.21.0 | 2026-11-03 | **CR-167 필요할 때만 싣기, 운영 chaws 반영** (§ 2-12). 모델을 첫 문장에 싣고 일이 없으면 내린다. `TTS_IDLE_UNLOAD_SECONDS`, `TTS_LOAD_RETRY_SECONDS`, `/health` 의 `model`, `backoff`. `./deploy.sh chaws-tts` |
| v3.20.1 | 2026-10-31 | **CR-165 맥 엔진 포트 확인** (§ 2-11). 공유기 포트 전달 8391 이 적용됐는지 보는 법, 연결에 응답이 없을 때 `TIMEOUT` 으로 남고 요청마다 15초 늦어지는 것 |
| v3.20.0 | 2026-10-31 | **CR-166 같은 목소리 음성 생성기** (§ 2-12). 컨테이너 `tts-sidecar` 설치(`./deploy.sh tts`), 모델 볼륨, 자원 상한, `aimbase.tts.*` 설정, 음색 늘리기, 장애 대응 |
| v3.19.0 | 2026-10-31 | **CR-165 음성 합성 맥 엔진** (§ 2-11). 목소리 목록의 목소리는 맥 엔진(Qwen3-TTS 복제 목소리)이 만들고 실패하면 OpenAI 로 전환한다. 설치, `tts_local` 연결, `tts.*` 설정, 목소리 바꾸기, 장애 대응 |
| v3.18.0 | 2026-10-30 | **CR-165 키를 서버 환경변수에 두는 LLM 연결** (§ 3-1). `config.apiKey_env` 에 변수 이름만 둔다. 음성 합성이 OpenAI LLM 연결에서 키를 찾는 순서. 관리 화면이 저장하는 `OpenAI Compatible` 이 OpenAI 로 잘못 분류되던 것을 바로잡음 |
| v3.18.0 | 2026-10-28 | **CR-164 개발 작업 상태 알림 구성** (§ 4 시나리오 K). 상태 변경 이벤트 트리거 워크플로우와 받는 쪽 토큰을 환경변수로 둔 HTTP 연결로 보내는 순서, 장애 대응 |
| v3.17.1 | 2026-10-27 | **CR-162 계정 늘리기** (§ 2-10). 설치 스크립트가 로그인된 계정 폴더를 세어 커넥션과 묶음 구성원을 맞춘다. 계정 늘리는 순서 |
| v3.17.0 | 2026-10-27 | **CR-162 운영 3PL 서버의 회사용 Aimbase** (§ 2-10). chaws 의 컨테이너와 메모리 한도, 관리 API 는 SSH 터널, 소비앱은 망 `aimbase-apps`, 처음 세우는 순서와 계정 로그인, 고치기와 되돌리기 |
| v3.16.0 | 2026-10-27 | **CR-161 CLI 계정 여러 개 나눠 쓰기** (시나리오 P). 계정별 로그인 폴더와 커넥션(`config_dir`), 커넥션 그룹 `ROUND_ROBIN`, 단계와 채팅의 `connection_group_id`. 한도에 걸린 계정은 풀리는 시각까지 빠짐, 계정 추가와 되돌리기, 점검 |
| v3.15.0 | 2026-10-26 | **CR-159 워크플로우 단계 첨부**. LLM_CALL `attachments` 의 운영 점검(실패 조건, 실행 기록의 `[첨부]` 줄, 사진 축소 설정) |
| v3.14.0 | 2026-10-26 | **CR-158 bp-office 실행기** (§ 2-9). bp-office 실행기 키 `BP_OFFICE_SERVER_MCP_API_KEY` 추가. 테넌트 실행기를 새로 붙이는 순서 |
| v3.13.0 | 2026-10-25 | **CR-156 실행기 등록 인증** (§ 2-9). 실행기 등록 키를 따로 두지 않고 실행기 테넌트 키 하나로 등록과 서버 MCP 접속. AXOPM, WorkMap 실행기 키 추가. 실행기 재등록과 등록 실패 확인법 |
| v3.12.0 | 2026-10-25 | **CR-155 운영 서버 비밀값** (§ 2-9). 키와 서명값을 둘 곳, 짝이 되는 곳, 바꾸는 순서. 운영 compose 의 실행기 키 기본값 제거 |
| v3.11.0 | 2026-10-25 | **CR-153 CLI 로 나가는 도구 결과 크기** (§ 3-7). 8,000자 고정 자르기를 없애고 런타임 설정 `orchestrator.mcp-tool-result-max-chars`(기본 200000) 추가 |
| v3.10.0 | 2026-10-14 | **CR-151 AWS 서버 배포** (§ 2-8). 우진비드 AWS 서버 순서: `sandbox.env` 열쇠, `./deploy.sh wjbid`, 되돌리기. § 2-8 증상 표의 어긋난 두 줄 바로잡음 |
| v3.9.0 | 2026-10-13 | **CR-147 스킬 묶음** (§ 2-8, § 3-17). 플랫폼 공용 스킬 화면과 런타임 설정 Skills 카드, 스크립트 실행 컨테이너 첫 배포 순서(서버 `.env` 의 SKILL_SANDBOX_API_KEY, sandbox, be, fe, agents)와 패키지 추가 절차, 테넌트 스킬 화면 묶음형 탭, 워크플로우 단계 스킬 지정 |
| v3.8.0 | 2026-10-11 | **CR-145 — MCP 서버 등록 머리글** (§ 3-7). 등록 config `headers` 를 모든 MCP 요청에 싣고, 조회 응답에서 값을 `****` 로 가림. 수정 시 `****` 는 저장값 유지 |
| v3.7.0 | 2026-06-18 | **현행화 — 헤더 동기화 + CR-105/107/109/110/111/114/116 운영분 누락 보강**. 헤더를 v1.7.0(2026-04-10, v6.4.0) → v3.7.0(2026-06-18, v8.18.0)로 정정(변경이력은 v3.6.0까지 갱신돼 있었으나 헤더가 stale). **§ 3-5 워크플로우 관리**: ① 실행 중지·재실행 운영(`POST /workflows/runs/{runId}/cancel` 협조적 + `?force=true` CLI worker 즉시 kill, `/rerun` 새 run 실행 — CR-105/116) + 소비앱 UI 권장 패턴 + 멀티노드 주의, API 표에 cancel/rerun 2행 추가. ② run별 격리 workspace(CR-107) — agent 컨테이너 동일 volume 마운트(`./workspace:/data/workspace`) 필수, 누락 시 turn timeout. ③ CLI worker 좀비 누수 점검(CR-109/114) — `ps -ef \| grep claude` 누적 확인 + 응급 pkill 후 force-cancel/rerun. **§ 3-13 Native Tool 관리**: CLI/API 도구 노출 목록 런타임 외부화(CR-110) — `global_config.mcp.cli-exposed-tools` CSV 단일 소스(V66 master seed 42개), 제거=런타임 즉시/추가=재기동, parse_document+내부 6개 제외. **시나리오 H**: 장기 AGENT_CALL turn timeout 정렬(CR-111/106) — agent `spring.mvc.async.request-timeout`(600s, `AIMBASE_AGENT_ASYNC_TIMEOUT_MS`) + BE `anthropic-cli.http-timeout-seconds`(`ANTHROPIC_CLI_HTTP_TIMEOUT_SECONDS`) 3겹 정렬, retry 멱등 안전망. 코드 실측 기반(`WorkflowController`/`WorkflowEngine`/`docker-compose.prod.yml`/`application.yml`/V66 SQL). 신규 코드 없음 — 문서만 |
| v3.6.0 | 2026-06-12 | **CR-102 2차 — 내부 도구 루프 가시화** (§ 3-5 보강). 실행 내역 타임라인에 AGENT_CALL 서브에이전트 도구 루프 + CLI 어댑터 내부 관찰 이벤트 추가 표시. 이벤트량 증가 — 용량 모니터링 항목 갱신 |
| v3.5.0 | 2026-06-12 | **CR-102 — 실행 내역 화면 + 본문 전문 적재** (§ 3-5). FE 사이드바 "실행 내역" 신설 — 전체 워크플로우 횡단 run 목록(필터+페이지네이션) → 실행 상세(이벤트 타임라인 + 행 클릭 본문 전문 펼침). `workflow_run_events` 본문 4컬럼(V66 tenant) 무조건 적재 — 용량 모니터링 항목 추가, TTL 후속 CR |
| v3.4.0 | 2026-06-03 | **CR-092 — 전통적 OCR (Tesseract)** 운영 시나리오 O 추가. 사이드카 `tesseract-ocr-kor` 한국어 언어팩 설치 확인 / `global_config` 4 키 (`aimbase.ocr.*` V65 seed) / 페이지 상한 (BIZ-105 50p) / 언어 화이트리스트 (BIZ-106) / fallback 임계 (BIZ-107 50자) 운영 절차. `PdfTextExtractor` 자동 fallback 로그 모니터링 + `ocr_image` Built-in Tool 감사 로그. Vision 모델(CR-061)과 선택 기준 정리 |
| v3.3.0 | 2026-05-18 | **CR-085 — State 채널 reducer + 중첩 경로 + 노드 토큰 스트리밍**. § 3-5 워크플로우 관리에 CR-085 운영 점검표 추가. 중첩 경로 참조(자동, 폴백 빈 문자열) / 채널 reducer(`output_channel`+`reduce`, opt-in, `append` 채널 비대 방어 — `workflow_runs.step_results` JSONB 크기 모니터링) / 노드 토큰 스트리밍(`stream_tokens:true`, `response_schema` 없을 때만, SSE `step_token`, 내부 300초 상한). 세 기능 모두 opt-in — 미지정 시 기존 동작 100% 보존. 신규 마이그레이션 없음(StepContext/이벤트 계약 확장만). platform-core 653 회귀 GREEN |
| v3.2.0 | 2026-05-16 | **CR-084 — 워크플로우 그래프 모드 + ROUTER**. § 3-5 워크플로우 관리에 `graphMode`(dag 기본 / cyclic) 표 + 운영 점검 항목 추가. 신규 노드 타입 `ROUTER`(N-way 동적 라우팅). cyclic 모드 운영 가이드: step budget(기본 50/절대 200, `triggerConfig.max_total_steps` 조정, `step_budget_exceeded` 진단), HUMAN_INPUT 재개 시 `workflow_runs.pending_worklist` 자동 복원, ROUTER 종료 경로(`__end__`/onSuccess 미지정 수렴) 필수, SSE `iterationIndex` 모니터링. **기존 DAG 워크플로우 무변경(하위호환)**. Flyway tenant V62(workflows.graph_mode) + V63(workflow_runs.pending_worklist) 자동 적용 |
| v3.1.0 | 2026-04-29 | **CR-074 — TURN-TCP (RFC 6062) NAT 우회**. agent 부팅 시 `AgentConfig.turnEnabled=true` 면 coturn(`59.8.160.12:3478`)에 **TCP Allocate** → relay 주소를 `metadata.runnerEndpoint = "http://<relay-ip>:<relay-port>"` 로 등록 → BE `ClaudeCliRunnerClient` 가 그대로 HTTP TCP connect. agent 사이드는 `TurnConnectionBindHandler` 가 control connection 위 ConnectionAttempt indication 수신 → 새 TCP socket → ConnectionBind 송신, 성공 후 `TurnLoopbackBridge` 가 외부 socket ↔ `localhost:8290` Tomcat 양방향 byte pump (RunnerController 무수정). **coturn 측 요건**: `static-auth-secret` + `realm` 기존 자료 그대로, **TCP listen 활성화 필수** (`no-tcp=false`, `listening-port=3478`). **운영 변경**: agent 호스트 application 에서 `AgentConfig` 생성 시 `turnEnabled=true` + `turnTransport=TCP` 명시. 기본값 false 라 후방호환 (기존 공인 IP 직접 등록 환경 그대로 동작). `flowguard_dev` 테넌트 connection 시드 (`claude-cli-flowguard`) + `widget.allowed-origins` 에 FlowGuard FE Origin 2개 추가 (`http://localhost:3180`, `http://59.8.160.12:3180`) 동시 적용. UDP 전용 `TurnRelayClient` `@Deprecated`. 단위 테스트 10 신규 PASS / 백엔드 회귀 646 PASS. 실측 e2e 다음 턴 (coturn TCP listen 검증 후) |
| v3.0.0 | 2026-04-28 | **CR-072 + CR-073 — 서버 도구 MCP endpoint 노출 + agent Spring Boot 통합**. (1) `/mcp/sse` 가 서버 도구 26개를 MCP 채널로 노출 — 화이트리스트는 `McpExposurePolicy` (CLI 26 / NONE 6). 인증: `X-API-Key` (tenant 자동) + `X-Aimbase-Agent-Id` (선택). 거버넌스: PRE/POST_TOOL_USE Hook + Rate Limit (테넌트 단위, 분당 60) ✓ 적용. PolicyEngine / max_iter / 풀세트 Hook ✗ (CR-050 트레이드오프 계승). (2) `application.yml mcp.server-exposure.enabled` (기본 true) + `mcp.rate-limit.requests-per-minute` (기본 60). (3) **`--runner-mode` 플래그 폐지** (BREAKING) — `aimbase-agent` 는 `--mcp-stdio` 외 모든 진입에서 SERVLET 단일 컨텍스트. 후방 호환: 플래그 박혀있어도 무시. (4) `RunnerProperties` 에 `serverMcpBaseUrl/ApiKey/AgentId` 3종 추가 — 사용자 PC agent 가 mcpServers 에 `aimbase-server` 항목을 박아 CLI 가 직접 호출 |
| v2.9.0 | 2026-04-27 | **CR-071 ClaudeCliAdapter 운영 — 3경로 통일** (BREAKING). 기존 v2.6.0 의 `application.yml platform.llm.anthropic-cli.*` 5 설정과 in-process Worker Pool 운영 절차는 **모두 제거**. ClaudeCli 호출은 별도 프로세스 `aimbase-agent --runner-mode` (HTTP 서버, `aimbase.runner.*` 5 설정) 로 옮겨감. 운영 절차 변경: (1) **각 사용자 PC 또는 사내 서버에 aimbase-agent 설치 + `--runner-mode` 기동** (`--runner-api-key`, `--max-workers`, `--claude-binary` 옵션), (2) **agent 등록 시 metadata 에 `runnerEndpoint` + `runnerApiKeyHash` 포함** → `runner_capability=true` 자동 마킹 (V60 tenant 마이그레이션 자동 적용), (3) Connection `adapter=anthropic-cli` 사용 시 `tool_mode`(AIMBASE/NATIVE/HYBRID) 명시. 호출 시 `X-Aimbase-Agent-Id` 헤더로 라우팅, 누락 시 400. 테넌트 피처 플래그 `global_config.llm.anthropic-cli.enabled-tenants` 는 라우팅 정책 게이트로 의미 변경 (값 형식은 동일). BIZ-099 의미 변경(ToS 경계는 Runner 위치로 자연 해결), BIZ-100 (워커 5개 상한)은 Runner 내부에서 동일 적용 |
| v2.8.0 | 2026-04-24 | CR-066 Tenant Flyway 자동 재실행 — § 2-5 수동 절차 → Admin API 기반 자동 절차로 개정. `POST /api/v1/platform/tenants/migrate` (body 생략 시 활성 테넌트 전체, `tenantIds` / `dryRun` 지원) + `GET /api/v1/platform/tenants/{id}/migrations` (적용/대기 버전 조회). opt-in 기동 훅 `platform.tenant.migration.auto-migrate-on-startup` (기본 false, 실패 격리로 기동 차단 없음). 레거시 수동 스크립트는 폴백으로 접기 처리 유지 |
| v2.7.0 | 2026-04-24 | CR-060 위젯 STT 운영 — § 2-7 신설: V19 master 마이그레이션(`widget.stt.*` 5설정 seed + `widget.allowed-scopes` 에 `chat:stt` append), 사용량 모니터링 SQL(audit_logs `action=stt_transcribe`, 텍스트 본문 미저장), Redis rate-limit 카운터 확인, fail-open 경고, 마이크 권한 FAQ. `copyWidgetBundle` 최신 번들 33KB+ 확인. 테넌트 OpenAI Connection 공유(신규 키 불필요) |
| v2.6.0 | 2026-04-24 | CR-050 Claude CLI LLM 어댑터 운영 — `application.yml platform.llm.anthropic-cli.*` (enabled/timeout-seconds/max-workers-per-run/acquire-timeout-seconds/cli-binary-path) 5설정, 테넌트 피처 플래그 = `global_config.llm.anthropic-cli.enabled-tenants`(기본 빈 값=차단, `*`=전체, 쉼표 구분=선택). 사전 조건: 각 노드에 `claude` CLI 설치 + OAuth 로그인 또는 `claude_config_dir` 지정. BIZ-099 ToS 경계상 상용 외부 테넌트 비활성 유지. BIZ-100 run당 워커 5개 상한(큐잉). 프로세스 누수 감시: 정상 시 `ps -ef \| grep 'claude -p'` 는 run 종료 후 빈 결과 |
| v2.5.0 | 2026-04-24 | CR-061 위젯 파일 첨부 운영 — § 2-5 V58 수동 마이그레이션 스니펫 추가 + `widget.allowed-scopes` 기본값에 `chat:upload` 반영. § 2-6 신설: `widget.attachment.*` 설정 4종, 스토리지 사용량 모니터링 SQL, GC 스케줄러 관찰 로그 포인트, 장애 대응 가이드, 배포 전 체크리스트 |
| v2.4.0 | 2026-04-24 | CR-058 임베드 위젯(Chat Widget) 운영 — § 2-5 `widget.*` 설정 4종(allowed-origins/allowed-scopes/token-ttl-seconds/token-max-ttl-seconds), § 4 시나리오 N(위젯 SDK 온보딩 — API Key 발급 + Origin 화이트리스트 + 검증 체크리스트) |
| v2.3.0 | 2026-04-24 | CR-055 평가-최적화 루프 노드 (§ 3-5) — `EVALUATOR_LOOP` StepType, pass_criteria 3종(SCORE_THRESHOLD/JSONPATH_MATCH/LLM_JUDGE), evaluator 프롬프트 seed 3종, `{{loop.*}}` 변수 규약 |
| v2.2.0 | 2026-04-22 | CR-054 HTTP Connection 등록 절차 § 3-1 보강 — `type=HTTP` 신설, 인증 4종(API_KEY/BEARER/BASIC/NONE), `value_env` 환경변수 참조 권장, DomainFilterPolicy 연계 체크리스트 |
| v2.1.0 | 2026-04-16 | CR-049 세션 복원·지침 체계 운영 시나리오 K(테넌트/프로젝트 지침)·L(세션 재개 + Compact Boundary)·M(Stop Hook 검증 게이트) 추가 |
| v2.0.0 | 2026-04-16 | CR-048 컨텍스트·토큰 효율 운영 항목 추가 — SessionToolRegistry / Tool Result Storage TTL / Adaptive Thinking 설정 |
| v1.9.0 | 2026-04-16 | CR-043 ClaudeCodeTool 다중계정 운영 시나리오 J 추가 — 호출중 자동 재시도·페일오버·runbook |
| v1.8.0 | 2026-04-16 | CR-046 채팅 세션 운영 시나리오 I 추가 — 중지·자동 끼어들기·Soft Delete |
| v1.7.0 | 2026-04-10 | CR-042 독립 실행형 Agent 시나리오 H 추가 (§ 4) |
| v1.6.0 | 2026-04-10 | CR-041 원격 에이전트 관리 시나리오 G 추가 (§ 4) |
| v1.5.0 | 2026-04-08 | 에이전트 자율성 도구 4종 추가: ListMcpResourcesTool, ReadMcpResourceTool, RemoteTriggerTool, BriefTool. 세션 브리핑 패널 추가 (CR-038) |
| v1.4.0 | 2026-04-08 | 네이티브 도구 4종 추가: BashTool, FileWriteTool, WebSearchTool, SuggestBackgroundPRTool. ToolRegistry 자동 등록으로 도구 목록 자동 노출 (CR-037) |
| v1.3.0 | 2026-04-08 | 스케줄 관리(Cron 작업), 스킬 관리, Firecrawl 크롤링 모드, 도메인 필터링 정책 추가 (CR-035) |
| v1.2.0 | 2026-04-07 | 서브에이전트 관리(§ 3-16), 시나리오 F(멀티에이전트 워크플로우) 추가 (CR-030) |
| v1.1.0 | 2026-04-05 | Native Tool 관리(9종 도구, contract, 직접 실행, Workspace Policy), Context Recipe 설정, Domain Config 관리, 시나리오 D 추가 (CR-029) |
| v1.0.1 | 2026-03-28 | 접속 정보(포트 매핑) 섹션 추가 |
| v1.0.0 | 2026-03-28 | 초판 작성. 플랫폼 관리(테넌트/구독/API Key), 테넌트 관리(Connection~프로젝트), 운영 시나리오 4건 포함 |
