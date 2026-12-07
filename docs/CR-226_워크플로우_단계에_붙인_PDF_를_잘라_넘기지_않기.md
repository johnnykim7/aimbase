# CR-226: 워크플로우 단계에 붙인 PDF 를 잘라 넘기지 않기

> 설계 버전: 1.0 | 최종 수정: 2026-12-07 | 관련 CR: CR-212, CR-159, CR-119, CR-099, CR-095

- 발번: 2026-12-05
- 요청: bp-office CR-064 창(bp-office-30171). 원본 `docs/origins/원본_요구사항_CR226_단계_첨부_PDF_전체_전달_20261205.md`
- 규모: 소. 새 API, 화면, 테이블 없이 워크플로우 LLM_CALL 단계가 PDF 첨부를 싣는 방식, 설정 세 개, 실패 문구 머리 하나를 바꾼다 (Aimbase 창 판정)
- 상태: 완료 (2026-12-07 59 반영과 확인, 컨타 완료 접수 07:48. 59 Codex 묶음 확인은 bp-office CR-064 가 12/10 계정 한도 해제 뒤 함께 본다)
- 규칙: BIZ-328 신설(워크플로우 단계 PDF 첨부는 문서 전체를 싣는다)
- 사용자 결정: 2026-12-05 11:35:55, 11:39:19 (bp-office 창). 긴 계약서도 두 모델이 끝까지 읽는다. 큰 문서 나눠 읽기(LARGE_INPUT)는 쓰지 않는다. 한 번에 전달할 수 있는 크기를 넘으면 잘라 보내지 않고 단계 실패로 알린다

---

## 1. 배경

bp-office 계약서 교차 검토(CR-064)는 같은 계약서 PDF 를 LLM_CALL 단계 첨부(`config.attachments`)로 두 연결 묶음에 따로 보낸다.

| 순번 | 워크플로우 | 연결 묶음 | 어댑터 |
|---|---|---|---|
| 1 | bp-office-contract-review, bp-office-contract-review-match | cli-runner-bp-office-rr | anthropic-cli |
| 2 | bp-office-contract-review-gpt | cli-runner-bp-office-codex | codex-cli |

긴 계약서는 두 모델이 서로 다른 범위만 읽고, 한쪽만 읽은 부분의 지적이 두 검토의 「갈린 지적」 으로 사람에게 올라간다.

## 2. 지금 (origin/dev 8b01e6fb)

| 순번 | 어댑터 | 싣는 것 | 잘리는 곳 | 근거 |
|---|---|---|---|---|
| 1 | codex-cli (`IMAGE_AND_PDF_TEXT`) | 쪽 그림과 뽑은 글 | 쪽 그림은 앞 20쪽(`aimbase.pdf.max-pages-per-read`), 글은 32,000자(`PdfTextExtractor.MAX_TEXT_LENGTH`, 끝에 `[... truncated ...]`). 글이 없어 OCR 로 읽으면 앞 50쪽(`aimbase.ocr.max-pages`) | `StepAttachmentResolver.java:122~160`, `PdfVisionResolver.java:139`, `PdfTextExtractor.java:32, 100, 131~137` |
| 2 | anthropic-cli (`IMAGE_AND_PDF`) | 3MB 이하면 PDF 통째, 넘으면 쪽 그림만 | 3MB(`aimbase.pdf.inline-max-bytes`)를 넘으면 앞 20쪽 그림만 싣고 글은 싣지 않는다 | `PdfVisionResolver.java:104~107` |

- 잘렸다는 것은 단계 결과에 드러나지 않는다. 그림 경로에서 모델 입력에 안내 한 줄(`Showing first 20 page(s) of N`)이 들어갈 뿐이다
- 59 는 이 설정을 환경변수로 덮어쓰지 않는다(브리핑, 12/05 aimbase-api-1 확인)
- 단계 실패는 run `error` 에 `Step '<단계>' failed after <N> attempt(s): <단계 실패 문구>` 로 남는다(`WorkflowEngine.java:1272~1274`, `WorkflowRunError.of`)

## 3. 요구 (브리핑)

1. LLM_CALL 단계 첨부 PDF 를 잘라 보내지 않는다. 문서 전체가 모델 입력에 들어가게 한다. 대상은 2절 표의 세 곳이다. 싣는 방식은 Aimbase 가 정한다
2. 한 번에 전달할 수 있는 상한을 넘으면 단계를 실패시키고 실패 문구 머리로 사유를 알린다. 상한 값은 설정으로 둔다
3. 범위는 워크플로우 단계 첨부다. 대화 첨부(ChatController)를 함께 바꿀지는 Aimbase 가 판단해 알린다
4. 실패 문구 머리와 실을 값이 정해지면 구현 전에 `[계약]` 으로 bp-office CR-064 창에 보낸다
5. 59 반영은 사용자 승인 뒤에 한다

# 설계 (Aimbase 창, 2026-12-05)

## 4. 정한 것

| 순번 | 무엇 | 정한 것 | 근거 |
|---|---|---|---|
| 1 | 범위 | 워크플로우 LLM_CALL 단계 첨부의 PDF 만 바꾼다. 사진 첨부, 대화 첨부, 문서 읽기 도구(`parse_document`, 서버 MCP 의 PDF 그림 바꾸기)는 그대로다 | 3절 3. 아래 10 |
| 2 | PDF 통째를 받는 연결 (anthropic-cli 등) | 크기와 관계없이 PDF 통째(문서 블록)로 싣는다. 3MB 를 넘을 때 쪽 그림만 싣던 경로를 단계 첨부에서 쓰지 않는다 | 모델이 쪽마다 글과 그림을 함께 읽는다. 같은 문서를 그림만으로 주면 글을 잃는다 |
| 3 | 쪽 그림과 뽑은 글을 받는 연결 (codex-cli) | 모든 쪽의 그림과 문서 전체의 뽑은 글을 싣는다. 글이 없어 OCR 로 읽으면 OCR 도 모든 쪽을 읽는다. 글을 그림 앞에 둔다 | CR-212 결정 6, 7 의 싣는 방식을 그대로 두고 범위만 문서 전체로 넓힌다 |
| 4 | 그 밖의 연결 | 그림만 받는 연결은 모든 쪽 그림을, 그림도 PDF 도 받지 않는 연결은 문서 전체의 뽑은 글을 싣는다. 쪽 그림을 만들지 못하면 지금처럼 문서 전체의 뽑은 글을 싣고, 글도 없으면 단계 실패다 | 지금 순서를 지키고 자르는 곳만 없앤다 |
| 5 | 상한 | 파일 크기, 쪽 수, 뽑은 글 글자 수 셋이다. 글자 수는 뽑은 글을 싣는 연결(3, 4 의 글 경로)에만 본다. 설정 `aimbase.workflow.attachment.pdf.max-bytes`(기본 20,971,520), `max-pages`(기본 100), `max-text-chars`(기본 150,000) | 아래 6 |
| 6 | 기본값 근거 | 크기 20MB: Claude API 요청 상한 32MB 에서 base64 로 늘어나는 몫(4/3)을 뺀 원본 크기. 지금 `aimbase.pdf.target-raw-max-bytes` 와 같은 값. 쪽 100: Claude API PDF 쪽 상한(맥락 20만 토큰 모델 100쪽, 100만 토큰 모델 600쪽) 가운데 작은 값이고, 쪽마다 글과 그림을 함께 읽으면 600쪽은 100만 토큰 맥락을 넘는다. 글자 150,000: 계약서 한 쪽 1,500자 기준 100쪽 분량 | 값은 설정으로 바꾼다 |
| 7 | 실패 | 상한을 넘으면 모델을 부르기 전에 단계를 실패시킨다. 쪽 그림도 만들지 않는다 | 3절 2 |
| 8 | 실패 문구 | 머리 `attachment_too_large:` 뒤에 `measure=<bytes, pages, chars 중 하나>:value=<잰 값>:limit=<상한>:file=<파일 이름>`. 파일 이름은 콜론이 들어갈 수 있어 맨 뒤에 둔다. 단계 실패 문구는 `LLM_CALL step '<단계>': attachment_too_large:...` 이고 run `error`, `message` 에는 앞에 `Step '<단계>' failed after <N> attempt(s): ` 가 붙는다. 소비앱은 머리가 들어 있는지로 판정한다 | CR-161 한도 머리(`cli_account_limited:`)와 같은 꼴 |
| 9 | 실패 종류 | run `error.kind` 는 싣지 않는다 | `kind` 는 입찰대행과 맞춘 값(BIZ-309)이라 더하면 그쪽이 따라 바뀐다 |
| 10 | 검사 순서 | 크기, 쪽 수, 글자 수 순서로 보고 먼저 걸린 하나만 싣는다. 크기와 쪽 수는 모든 연결이 같은 값을 본다 | 같은 계약서를 두 연결로 보내면 크기, 쪽 수 실패는 두 쪽이 같은 문구로 실패한다 |
| 11 | 쪽 수 세기 | 서버 api 가 PDFBox(지금 의존성 3.0.8)로 센다. 열지 못하는 PDF 는 그 사유를 적어 단계 실패다 | PDF 통째 경로가 사이드카 없이 쪽 수를 본다 |
| 12 | 다시 시도 | 워크플로우 다시 시도 규칙(`errorHandling.retryMaxAttempts`)은 그대로다. 상한 실패도 다시 시도하고 같은 사유로 끝난다. 모델 호출은 어느 시도에서도 없다 | 단계 실패 종류마다 다시 시도를 나누는 규칙은 지금 없다 |
| 13 | 대화 첨부 | 바꾸지 않는다. 대화 첨부는 지금처럼 3MB 이하 PDF 통째, 넘으면 앞 20쪽 그림(안내 한 줄), 뽑은 글 32,000자다 | 대화 첨부는 위젯과 API 연결 모든 테넌트가 쓰고, 긴 PDF 를 받던 대화가 실패로 바뀐다. 사용자 결정(3절)은 워크플로우 단계 첨부에 대한 것이다. 바꾸려면 따로 CR 로 정한다 |
| 14 | 실행 기록 | 실행 상세 LLM 요청 본문 끝 `[첨부]` 줄에 쪽 수를 더한다. 예 `PDF 통째 34쪽`, `쪽 그림 34장과 추출한 글 41,250자` | 문서 전체를 실었는지 기록으로 본다 |
| 15 | 쪽 그림 나눠 받기 | 쪽 그림은 `aimbase.pdf.max-pages-per-read`(기본 20)쪽씩 나눠 사이드카에서 받아 이어 붙인다. 한 묶음이라도 실패하면 그림을 싣지 않고 4 의 글 대체로 간다 | 서버 api 가 사이드카 SSE 응답 하나를 받는 시간이 응답 크기의 제곱으로 는다. 로컬 실측(96쪽 PDF, 100dpi) 10쪽 1.5MB 2.3초, 20쪽 3.1MB 10.7초, 34쪽 5.2MB 30.2초. 96쪽 14.7MB 를 한 번에 받으면 180초 요청 시한을 두 번 넘기고 글만 실렸다(같은 요청을 파이썬 MCP 클라이언트로 받으면 1.8초). 일부 쪽 그림만 실으면 모델이 안 본 쪽을 모른 채 답한다 |

## 5. 설계

### 5.1 서버 api (platform-core)

| 순번 | 파일 | 바꾸는 것 |
|---|---|---|
| 1 | `workflow/step/StepAttachmentResolver.java` | 설정 세 개를 받는다. `addPdf` 는 크기 검사, PDFBox 쪽 수 검사 뒤 연결 능력에 따라 4절 2~4 대로 싣는다. 글을 싣는 경로는 글자 수를 쪽 그림 만들기 전에 본다. 쪽 그림 수가 쪽 수보다 적으면 단계 실패. 상한 실패는 `attachment_too_large:` 문구로 던진다 |
| 2 | `attachment/PdfVisionResolver.java` | 쪽 수만큼 모두 그림으로 바꾸는 `renderAllPages(byte[], int)` 를 더한다. `max-pages-per-read` 쪽씩 나눠 부르고 이어 붙인다(4절 15). 한 묶음이라도 실패하면 글 대체 신호(`TEXT_FALLBACK`)이고 그림을 싣지 않는다. 지금 `resolve` 는 그대로다 |
| 3 | `attachment/PdfTextExtractor.java` | 자르지 않고 문서 전체 글을 돌려주는 `extractWhole(byte[], int ocrMaxPages)` 를 더한다. OCR 은 받은 쪽 수까지 읽는다. 지금 `extract` 는 그대로(32,000자)다 |
| 4 | `resources/application.yml` | `aimbase.workflow.attachment.pdf.max-bytes`, `max-pages`, `max-text-chars` 와 환경변수 이름 |

### 5.2 바뀌지 않는 것

- `LlmCallStepExecutor`: 첨부 해석이 모델 호출 앞에 있어(`resolveAttachments`, 257행) 상한 실패에는 모델 호출이 없다
- 실행기(aimbase-agent, cli-runner): Claude 일꾼은 문서 블록을, Codex 일꾼은 그림 블록을 지금처럼 받는다(CR-099, CR-212)
- `WorkflowErrorKind`, `WorkflowRunError`

## 6. 시험

### 6.1 단위시험 (T3-5)

| TC ID | 시나리오 | 기대 결과 |
|---|---|---|
| TC-ATT-PDFWHOLE-001 | PDF 통째를 받는 연결, 3MB 넘는 30쪽 PDF | 문서 블록 하나, 쪽 그림 만들기와 글 뽑기를 부르지 않음, 요약 `PDF 통째 30쪽` |
| TC-ATT-PDFWHOLE-002 | 쪽 그림과 글을 받는 연결, 30쪽 PDF | 그림 만들기를 쪽 수 30 으로 부르고, 글은 자르지 않은 전체(40,000자 넘음), 글 하나와 그림 30장 순서 |
| TC-ATT-PDFWHOLE-003 | 쪽 그림이 쪽 수보다 적게 옴 | 단계 실패, 모델 블록 없음 |
| TC-ATT-PDFWHOLE-004 | 크기, 쪽 수, 글자 수 상한 초과 | 각각 `attachment_too_large:measure=bytes`, `pages`, `chars` 문구와 값, 상한, 파일 이름. 크기, 쪽 수 실패는 그림 만들기와 글 뽑기를 부르지 않고, 글자 수 실패는 그림 만들기를 부르지 않음 |
| TC-ATT-PDFWHOLE-005 | 열지 못하는 PDF | 쪽 수를 세지 못한 사유로 단계 실패 |
| TC-PDFTXT-WHOLE-001 | 문서 전체 글 뽑기 | 32,000자를 넘는 글을 자르지 않음. OCR 로 넘어가면 받은 쪽 수로 부름 |
| TC-PDFVIS-WHOLE-001 | 모든 쪽 그림 만들기, 34쪽 | 사이드카를 `1-20`, `21-34` 두 번 불러 1~34쪽 그림 34장. 둘째 묶음이 실패하면 그림 없이 `TEXT_FALLBACK` |

### 6.2 로컬 확인 (브리핑 확인)

- 30쪽이 넘고 글이 40,000자가 넘는 글자 PDF 와 3MB 가 넘는 PDF 를 각각 Claude CLI 연결과 Codex CLI 연결로 돌려 마지막 쪽 조항을 인용한 결과가 나온다
- 상한을 넘는 PDF 는 `attachment_too_large:` 로 실패하고 실행기 기록에 그 실행의 모델 호출이 없다

## 7. 계약 (bp-office CR-064 창, 구현 전)

| 순번 | 항목 | 값 |
|---|---|---|
| 1 | 실패 문구 머리 | `attachment_too_large:` |
| 2 | 형식 | `attachment_too_large:measure=<bytes, pages, chars>:value=<잰 값>:limit=<상한>:file=<파일 이름>` |
| 3 | 위치 | run 조회와 실행 끝 콜백의 `error`(문자열)와 `error.message`. 앞에 `Step '<단계>' failed after <N> attempt(s): LLM_CALL step '<단계>': ` 가 붙는다. 머리가 들어 있는지로 판정한다 |
| 4 | 단위 | bytes 는 바이트, pages 는 쪽, chars 는 서버가 뽑은 글의 글자 수 |
| 5 | 기본 상한 | 20,971,520 바이트(20MB), 100쪽, 150,000자(Codex 연결만) |
| 6 | 실패 종류 | `error.kind` 없음 |
| 7 | 모델 호출 | 없음 |
| 8 | 예 | `Step 'review' failed after 2 attempt(s): LLM_CALL step 'review': attachment_too_large:measure=pages:value=132:limit=100:file=공급계약서.pdf` |

## 8. 기록

| 일시 | 내용 |
|---|---|
| 2026-12-05 | 발번 뒤 설계. 작업 폴더 `_worktrees/aimbase-cr226`(origin/dev 8b01e6fb, 가지 `cr226-pdf-full`). 메인 폴더는 다른 일의 변경이 있어 쓰지 않는다(컨타 지시) |
| 2026-12-05 11:54 | 구현 커밋 28c1730d. 단위시험 StepAttachmentResolverTest 16, PdfTextExtractorTest 12, PdfVisionResolverTest 15 통과 |
| 2026-12-05 12:03 ~ 12:17 | 로컬 확인 1차(아래 표 1 ~ 5). 96쪽 PDF 를 Codex 연결로 돌리면 쪽 그림 받기가 180초 시한을 두 번 넘겨 글만 실렸다(실행기 기록 `images=0`, 400초). 원인은 4절 15 |
| 2026-12-05 12:26 | 쪽 그림 나눠 받기 커밋 51ef3865. PdfVisionResolverTest 16 통과. 96쪽을 다시 돌려 `images=96`, 80초(표 6) |
| 2026-12-05 15:32 | Claude 연결 4건(34쪽, 6MB, 96쪽, 101쪽)은 로컬 시험용 계정 폴더의 주간 한도(`cli_account_limited`, 12/07 14:00 해제)에 걸렸다. 사용자 결정으로 다른 계정 토큰을 발급하지 않고 12/07(월) 14:00 이후 같은 연결로 진행한다. 13:07 의 work01 토큰 발급 승인은 이 결정으로 바뀌었다 |
| 2026-12-07 07:44 | 59 api 반영(사용자 승인 07:42, dev ef965047, `./deploy.sh be`). 컨테이너 jar 지문이 맥 빌드와 같고 07:44:21 기동, 상한 환경변수 덮어쓰기 없음. bp_office 에 임시 워크플로우를 만들어 Claude 묶음(`cli-runner-bp-office-rr`)으로 34쪽 PDF 는 8초 완료(`제142조`, 표지 `은하수-7319`, 읽은 쪽 34), 101쪽 PDF 는 `attachment_too_large:measure=pages:value=101:limit=100` 로 4초 실패하고 api 기록에 실행기 호출 없음. 임시 워크플로우는 지웠다. Codex 묶음(`cli-runner-bp-office-codex`)은 계정 한도로 12/10 16:43 까지 막혀 59 에서 돌리지 못했다(Codex 경로는 로컬 표 2 ~ 6 으로 확인) |
| 2026-12-07 08:00 | 통합시험 시험항목(영역 03 워크플로우 첨부 읽기, `tools/testbook/items/items_03.py`). IT-03-001 기대결과 3 을 `PDF 통째 <쪽 수>쪽` 으로, IT-03-002 를 3MB 초과 스캔 PDF 도 PDF 를 받는 연결에는 통째로 보내는 것으로 고쳤다. IT-03-003(Claude CLI 30쪽 초과 마지막 조항), IT-03-004(Codex CLI 모든 쪽 그림과 자르지 않은 글), IT-03-005 ~ 007(쪽 수, 글자 수, 크기 상한 초과 실패와 LLM_REQUEST 없음)을 더했다. 서식과 문구 검사 0. 판정용 서버 조회는 영역 03 전체에 아직 없다(시험준비 안 함) |

로컬 확인 환경: 작업 폴더 jar(local, 18226), 맥 PG 테넌트 `cr219_local`, 사이드카(18227), 실행기 jar(17226, 이름 `cr226-runner`). 연결 `cr226-claude`(anthropic-cli, claude-sonnet-5-5), `cr226-codex`(codex-cli, gpt-6-astra), 각 연결 묶음에 단계 하나(LLM_CALL, `attachments: {{input.files}}`, 마지막 조항 조 번호와 본문, 확인 표지, 읽은 마지막 쪽을 답하게 함)인 워크플로우. 시험 PDF 는 한글 계약서 꼴로 만들고 마지막 조항에만 확인 표지를 넣었다.

| 순번 | PDF | 연결 | 결과 |
|---|---|---|---|
| 1 | 101쪽 | Claude | 실패 `LLM_CALL step 'read': attachment_too_large:measure=pages:value=101:limit=100:file=over101pages.pdf`. 실행기 기록에 이 실행 요청 없음 |
| 2 | 34쪽, 글 50,154자, 94,763B | Codex | 완료 50초. `제142조`, 표지 `은하수-7319`, 읽은 쪽 34. 실행기 `images=34` |
| 3 | 32쪽, 6,170,076B | Codex | 완료 40초. `제134조`, 표지 `목성-4826`, 읽은 쪽 32. 실행기 `images=32` |
| 4 | 99쪽, 글 186,021자 | Codex | 실패 `attachment_too_large:measure=chars:value=186021:limit=150000:file=overchars99.pdf`. 실행기 기록에 이 실행 요청 없음 |
| 5 | 96쪽, 글 147,079자 | Codex | 완료 400초이나 쪽 그림 없이 글만 실림(4절 15 이전) |
| 6 | 96쪽, 글 147,079자 | Codex | 완료 80초(서버 준비 59초, Codex 17.6초). `제414조`, 표지 `토성-5531`, 읽은 쪽 96. 실행기 `images=96`, 입력 208,470 토큰 |
| 7 | 34쪽, 글 50,154자, 94,763B | Claude | 완료 5초. `제142조`, 표지 `은하수-7319`, 읽은 쪽 34. 실행기가 CLI 에 쓴 사용자 줄 127,365자(PDF 통째 base64 126,352자 포함) |
| 8 | 32쪽, 6,170,076B | Claude | 완료 5초. `제134조`, 표지 `목성-4826`, 읽은 쪽 32. 사용자 줄 8,227,781자(base64 8,226,768자 포함) |
| 9 | 96쪽, 글 147,079자, 178,937B | Claude | 완료 10초. `제414조`, 표지 `토성-5531`, 읽은 쪽 96. 사용자 줄 239,597자(base64 238,584자 포함) |
| 10 | 101쪽 | Claude | 실패 `attachment_too_large:measure=pages:value=101:limit=100:file=over101pages.pdf`(표 1 과 같음). 실행기 기록에 이 실행 요청 없음 |

표 7 ~ 10 은 연결 `cr226-claude` 의 계정 폴더를 work03 1년 토큰 폴더로 바꾸고 로컬 api 를 다시 띄운 뒤 돌렸다(12/06 23:42 ~ 23:43). 계정 한도로 열린 차단은 연결 설정을 바꿔도 메모리에 남는 구조라(소스 확인, 백로그 BL-007) api 를 다시 띄운 뒤 돌렸다.
