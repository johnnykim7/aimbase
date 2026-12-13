# CR-240: 운영 chaws 문서 검색 켜기(bp-office CR-074 요청)

- 유형: 변경 (운영 설정, 도구 노출 판정 한 곳)
- 규모: 소. 노출 판정 한 곳(ToolRegistry)과 MCPRagClient 호출 한 줄, 운영 compose 와 배포 서버 파일, 운용 가이드
- 요청: bp-office CR-074(법무팀 첫 가동) 창 bp-office-56703, 2026-12-12 06:42. 요청서 `bp-office/docs/협업/aimbase_요청_CR-074_운영_문서_검색.md`
- 원본: docs/origins/원본_요구사항_CR240_운영_chaws_문서_검색_켜기_20261212.md
- 앞 건: CR-162(운영 chaws 회사용 Aimbase, 문서 검색 서버를 두지 않음), CR-110·CR-121(도구 노출 허용 목록), CR-142(사이드카 테넌트 DB 라우팅)
- 상태: 완료 (2026-12-13 06:57 운영 반영과 실측 끝)

## 1. 지금 (2026-12-12 06:45 부터 07:05, 59 와 chaws)

| 순번 | 본 것 | 결과 |
|---|---|---|
| 1 | 운영 chaws api 의 문서 검색 연결 | `RAG_MCP_ENABLED=false`, rag-pipeline 컨테이너 없음. 글 넣기 창구는 503 「RAG sidecar is not available」 로 거절한다(KnowledgeController ingestText) |
| 2 | 운영 chaws 서버 자원 | 8코어, 메모리 30GB 중 여유 13GB, 도커 디스크(/var/lib/docker, 별도 99GB) 여유 32GB, 루트 디스크 29GB 중 여유 3.7GB. 이미지와 모델은 도커 디스크에 든다. 바깥(huggingface.co) 접속 된다 |
| 3 | 개발기 59 | 켜져 있다. `RAG_MCP_ENABLED=true`, rag-pipeline 10일째 떠 있음, 이미지 8.4GB, 모델 캐시 4.4GB(bge-m3 와 재순위 모델), 쉬는 메모리 1.5GB. 16코어, torch 스레드 8 |
| 4 | 59 에서 사이드카 도구가 AI 실행에 붙는가 | 붙는다. api 기동 기록에 사이드카 도구 42개가 등록되고 그중 search_hybrid, self_rag_search, parent_child_search, ingest_document, run_python, scrape_url, parse_document, generate_document 가 CLI 창구(/mcp/sse)에 「tool exposed」 로 올라 있다. 노출 판정(ToolRegistry.isCliExposed)이 내장 도구만 허용 목록으로 거르고 그 밖은 소비앱 원격 도구로 보아 전부 통과시키는데, 사이드카 도구가 그 밖으로 분류되기 때문이다. 운영에 그대로 켜면 요청서 3절 2번 우려가 그대로 일어난다 |
| 5 | 59 30일 기록의 사이드카 도구 호출 | 없다. 도구 이름이 나오는 줄은 노출 기록 한 줄씩이다. 허용 목록으로 거르더라도 59 의 쓰임이 끊기지 않는다 |
| 6 | 운영 chaws 연결의 도구 목록 | bp_office CLI 연결 3개는 exposed_tools 가 없어 노출 전체를 받고, AI 도우미 연결은 `["http_request"]`. bp_wms, bp_wes, bp_3plgw 연결은 exposed_tools 로 좁혀져 있다. 플랫폼 허용 목록 `mcp.cli-exposed-tools` 는 기본 목록과 같고 사이드카 도구가 없다 |
| 7 | 59 실측(bp-office 와 같은 API 키 호출, 테넌트 bp_office, 소스 기본값 고정 512자 겹침 50) | 소스 만들기 0.01초. 3만 자(60조각) 33.6초. 30만 자는 api 의 사이드카 대기 180초를 넘겨 360초 뒤 500 으로 끝났고 사이드카는 계속 돌아 360조각까지 넣었다. 찾기 2.3초, 글 삭제 0.05초, 소스 삭제 0.04초. 사이드카 최대 CPU 13.5코어, 메모리 2.2GB |
| 8 | 운영 배포 길 | 운영에는 origin/main 에 병합된 커밋만 올린다(deploy/release.sh). compose 의 build context 가 `./build/<폴더>` 면 그 커밋의 폴더를 서버 build/ 로 보내 이미지를 만든다. 대상 이름은 compose 서비스 이름 그대로 쓸 수 있다 |
| 9 | 운영 첫 반영 뒤 실측(2026-12-13 00:21, 아래 5절 4) | 검색 서버 기동 뒤 첫 글 넣기(3천 자)가 조각 0건으로 끝났다. 사이드카 기록: `Security Violation [pathsec.open]: refusing multiply-linked file .../llama_index/core/_static/nltk_cache/corpora/stopwords/english (st_nlink=2)`. 59 기록에도 같은 실패가 11-29, 12-02(기동 뒤 첫 호출) 에 있다. 원인은 둘이다. ① 이미지를 만들 때 uv 가 설치 캐시(`/root/.cache/uv`)를 이미지에 남기고 site-packages 파일을 그 캐시와 하드링크로 묶는다(같은 inode 가 두 경로). ② nltk 3.10.4 의 경로 보안 검사(pathsec)가 하드링크된 데이터 파일 열기를 거절한다. llama_index 의 문장 분할기가 처음 쓰일 때 punkt 분할기를 먼저 만들고 stopwords 를 읽는데, stopwords 읽기가 거절돼 그 호출은 실패하고 분할기는 남아 다음 호출부터는 stopwords 를 읽지 않아 성공한다. 로컬 도커 소형 이미지로 재현했다(캐시를 남기면 st_nlink 2 와 거절, `--no-cache` 면 st_nlink 1 과 성공) |
| 10 | 운영 재배포 중 디스크(2026-12-13 06:51) | 도커 디스크 99GB 가 100% 찼다. 빌드 캐시 39.9GB(검색 서버 이미지 두 번 빌드), 배포가 남긴 백업 이미지(`pre-<시각>` 태그, api 4GB 씩 3개, rag-pipeline 12.4GB, 실행기 2.6~3.5GB 씩)가 쌓인 탓이다. release.sh 는 백업 태그를 지우지 않았다(그 뒤 CR-242 로 고침, 6절). 운영 DB(aimbase-db-1)가 21:53:53Z 부터 「No space left on device」 PANIC 으로 연결을 거절했고, 빌드 캐시를 지운 뒤 21:54:07Z 에 스스로 복구했다(14초). api 의 테넌트 DB 연결 오류는 21:52~21:56Z 에 나고 그 뒤 없다 |

## 2. 변경

| 순번 | 대상 | 바꾼 것 |
|---|---|---|
| 1 | ToolRegistry | `registerPlatformTool` 추가. aimbase 가 띄우는 사이드카 도구를 내장 도구와 같이 허용 목록(`mcp.cli-exposed-tools`)으로 거른다. 목록에 없으면 AI 실행(CLI, API 경로)에 실리지 않고 워크플로우 TOOL_CALL 처럼 이름으로 바로 부르는 길에는 그대로 있다 |
| 2 | MCPRagClient | 사이드카 도구를 1 의 방법으로 등록한다 |
| 3 | ToolRegistryExposureFilterTest | `platform_sidecar_tool_is_gated_by_whitelist` 추가 |
| 4 | docker-compose.chaws.yml | api 에 `RAG_MCP_ENABLED=true`, `RAG_MCP_URL=http://rag-pipeline:8000`, 대기 180초. rag-pipeline 서비스 추가: 코어 4개(`cpus`), 운영 3PL 보다 늦게 CPU 를 받음(`cpu_shares 256`), 메모리 4GB, torch 스레드 4, 모델 볼륨 `rag-models`, 모델을 먼저 받은 뒤 창구를 열고 healthy 가 되게 함, 테넌트 없는 호출의 폴백 DB 는 임베딩 표가 없는 `aimbase_master` |
| 5 | deploy/servers/chaws.sh, deploy/release.sh | rag-pipeline 을 올리기 전에 `rag.env`(DB_USER, DB_PASSWORD)를 db.env 에서 만든다. rag-pipeline 은 모델을 받는 동안 900초까지 기다린다 |
| 6 | 운용 가이드 § 2-10 | 문서 검색 서버 항목 |
| 7 | python-sidecar/Dockerfile | `uv pip install` 에 `--no-cache`. 설치 캐시를 이미지에 남기지 않아 하드링크가 생기지 않는다(1절 9). 59 와 운영 이미지를 다시 만든다 |
| 8 | docker-compose.chaws.yml | rag-pipeline 메모리 한도 4GB 를 6GB 로. 운영 실측 3.2GB(3만 자 넣기와 찾기의 재순위 모델 포함) 라 4GB 는 여유 0.8GB |

api 가 사이드카에 붙는 것은 기동 때 한 번이다. 그래서 운영 반영 순서는 rag-pipeline 을 먼저 올려 healthy 를 본 뒤 api 를 다시 만든다.

## 3. 요청서 3절의 답

| 순번 | 요청 | 답 |
|---|---|---|
| 1 | 운영에 문서 검색 서버를 띄우고 연결을 켠다 | 됐다(5절 4, 6). 네 창구 모두 운영 bp_office 테넌트에서 돌았다. 기동 뒤 첫 글 넣기가 실패하던 결함(1절 9)은 2절 7 로 고쳐 재배포했고 첫 글 넣기가 성공했다 |
| 2 | AI 실행에 문서 검색 도구가 새로 붙지 않게 한다 | 그대로 켜면 붙는다(1절 4). 2절 1, 2 로 막는다. 운영 허용 목록에 사이드카 도구가 없으므로(1절 6) 켠 뒤에도 AI 실행의 도구 집합은 지금과 같다. 반영 뒤 api 기동 기록의 노출 목록으로 확인한다 |
| 3 | 30만 자 글 하나를 넣는 시간 | 운영(코어 4개) 실측: 3천 자(6조각) 기동 뒤 첫 호출 25초(모델 올리기 포함), 3만 자(60조각) 39~48초. 조각(512자) 하나에 0.65초쯤이라 30만 자(600조각)는 약 390초로 api 의 사이드카 대기 180초를 넘겨 실패한다(59 에서도 같았다, 1절 7). bp-office 가 60초 안에 받으려면 글 하나를 2만 자 안(약 26초)으로 나누고, 한 번에 하나씩 보낸다. 사이드카는 한 호출을 4코어로 다 쓰므로 5건을 동시에 보내면 서로 기다려 60초를 넘긴다 |
| 4 | 1,190만 자를 넣을 수 있는가, 다른 실행기가 느려지는가 | 넣을 수 있다. 1,190만 자는 약 2만 4천 조각, 조각 0.65초로 약 4.3시간을 한 번에 하나씩 보내면 된다. 메모리는 사이드카 최대 3.2GB(한도 6GB, 2절 8)로 서버 여유 13GB 안에 든다. CPU 는 코어 4개 상한(8코어 중)과 낮은 우선순위(`cpu_shares 256`)로 묶어 실행기와 운영 3PL 이 먼저 받는다. 넣는 동안 실행기 5개는 CPU 2~3% 로 평소와 같았다(5절 4). 디스크는 조각 수에 비례해 임베딩 표가 늘지만(조각당 4KB 안팎, 2만 4천 조각이면 100MB 안) 도커 디스크 여유 22GB 안에 든다 |
| 5 | 개발기 59 에서 같은 설정으로 확인 | 했다(5절 2, 3, 5). 59 는 같은 설정(연결 켜짐, bge-m3)이고 노출 목록에서 사이드카 도구가 빠진 것과 네 창구, 재빌드 뒤 첫 글 넣기까지 봤다 |

## 4. 반영 순서

1. origin/dev 에 커밋하고 59 api 를 올린다. 기동 기록의 노출 목록에 사이드카 도구가 없고 네 창구가 도는 것을 본다.
2. main 에 병합한다(cr240-release, PR).
3. `CHAWS_COMMIT=origin/main ./deploy.sh chaws-rag-pipeline` 으로 문서 검색 서버를 올린다. 처음에는 모델 2.3GB 를 받는다.
4. `CHAWS_COMMIT=origin/main ./deploy.sh chaws-be` 로 api 를 다시 만든다. 기동 기록에 「Connected to RAG Pipeline」 과 노출 목록을 본다.
5. 운영 bp_office 테넌트에 시험 소스를 만들어 짧은 글과 3만 자 글을 넣고 찾은 뒤 글과 소스를 지운다. 시간, CPU, 메모리를 재서 5절에 적는다.

3, 4 는 사용자 승인 뒤에 한다.

실제로는 5 에서 첫 글 넣기 실패(1절 9)가 나와 2절 7, 8 을 dev 와 main(PR #26)에 올리고 3 을 다시 했다. api 는 사이드카가 다시 뜨면 스스로 다시 붙어(`MCP server 'rag-pipeline' reconnected`) 4 를 다시 할 필요가 없었다. 다시 한 4 는 이미지 빌드 중 디스크 부족으로 실패했고(1절 10) api 는 그대로 떠 있다.

이미지를 다시 만들 때의 도커 디스크 확인은 CR-242 부터 배포 스크립트가 한다. 빌드 뒤 예상 사용률이 85% 를 넘으면 빌드 캐시를 지우고 다시 보고, 그래도 넘으면 만들지 않으며, 빌드 중 95% 를 넘으면 끊는다(기준값은 환경변수 `BUILD_DISK_MAX_PCT`, `BUILD_DISK_STOP_PCT`, 기록은 서버 `deploy-backup/build-disk.log`). 검색 서버 이미지는 12GB, 빌드가 그만큼 더 쓴다.

## 5. 확인

| 순번 | 확인 | 결과 |
|---|---|---|
| 1 | 단위시험 ToolRegistryExposureFilterTest (2026-12-12 07:08, 맥) | 8건 통과(새 1건 포함) |
| 2 | 59 api 반영(커밋 2437abd2, 07:15) 뒤 기동 기록 | 사이드카 도구 42개 등록, CLI 창구 노출 62개 가운데 사이드카 도구 0개. 반영 전에는 노출 102개에 search_hybrid 등 사이드카 도구가 들어 있었다 |
| 3 | 59 네 창구(API 키 호출, 07:16) | 소스 만들기 201, 3천 자 넣기 202(6조각, 3.0초), 찾기 200(0.27초), 글 삭제 200, 소스 삭제 204 |
| 4 | 운영 chaws 1차 반영(PR #25, 00:09~00:21) | rag-pipeline 모델 받기 포함 healthy, api 기동 기록 「Connected to RAG Pipeline」 「Registered 42 MCP tool(s)」, CLI 창구 노출 54개 가운데 사이드카 도구 0개, torch 스레드 4. bp_office 테넌트 API 키 호출: 소스 만들기 201, 3천 자 넣기 202 이나 조각 0건(1절 9), 3만 자 39.3초(60조각), 찾기 12.7초(첫 호출, 재순위 모델 올리기 포함), 글 삭제·소스 삭제 성공. 넣는 동안 사이드카 CPU 400%, 메모리 최대 3.2GB, 실행기 5개 CPU 2~3% |
| 5 | 59 재빌드(2절 7, 00:31~00:35) | 이미지 8.2GB, stopwords 파일 하드링크 수 1, 설치 캐시 없음. api 재생성 뒤 기동 첫 글 넣기 3천 자 202(6조각, 모델 올리기 포함 42초), 찾기 200, 삭제 성공, 사이드카 기록에 pathsec 0건 |
| 6 | 운영 chaws 재배포(PR #26, 06:44~06:57) | rag-pipeline 재빌드 뒤 healthy, 한도 6GB 적용. api 는 재기동 없이 새 사이드카에 다시 붙었다. 기동 뒤 첫 글 넣기 3천 자 202(6조각, 25.3초), 3만 자 202(60조각, 47.6초), 찾기 200(7.1초), 글 삭제 200, 소스 삭제 204, pathsec 0건 |
| 7 | 장애와 조치(06:51~06:56) | 1절 10. 빌드 캐시 39.9GB 삭제로 도커 디스크 여유 22GB. DB 는 스스로 복구, api 는 그 뒤 DB 오류 없음. 백업 이미지 태그는 지우지 않았다(아래 남은 일) |
| 8 | 백업 이미지와 디스크 재확인(2026-12-14 05:05, chaws) | 옛 `pre-<시각>` 백업 태그는 12-13 07:05 정리로 이미 없었다(CR-242 문서 1절 2). 지금 되돌리기 사본은 `aimbase-api:pre-api-20261213-154724` 하나(CR-242 방식, 서비스마다 하나)로 이 창에서 지운 것은 없다. 도커 디스크는 148GB 로 늘어 61GB 사용, 여유 81GB(이미지 44.8GB, 볼륨 33.7GB, 빌드 캐시 4.4GB). 12-13 09:34 와 15:47 의 api 배포가 빌드 전 디스크 확인을 거쳤다(`build-disk.log` rc=0, 빌드 전 여유 85.6GB, 83.1GB) |

## 6. 남은 일

없다. 아래는 2026-12-13 에 남겼던 일과 그 뒤 처리다.

- release.sh 가 `pre-<시각>` 백업 이미지를 쌓기만 하고 지우지 않던 것은 CR-242(main PR #27, 2026-12-13)가 고쳤다. 되돌리기 사본을 서비스마다 `pre-<서비스>-<시각>` 하나만 남기고 이미지를 만들기 전에 옛 것을 지우며, 빌드 전과 빌드 중 도커 디스크를 본다(4절). 쌓여 있던 옛 백업 태그는 12-13 07:05 에 정리됐고, 2026-12-14 운영 확인은 5절 8 이다.
