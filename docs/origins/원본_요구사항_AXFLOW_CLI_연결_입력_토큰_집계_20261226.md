# 요청: Claude CLI 연결의 입력 토큰 집계

- **보내는 쪽**: AXFLOW(D-03, AXF-COM-014)
- **받는 쪽**: aimbase
- **작성**: 2026-12-26

## 배경

AXFLOW 는 교육 참가자 한 명의 하루 AI 사용량을 호출 수와 토큰 수로 제한합니다. 토큰 수는 Aimbase 응답의 `usage` 로 셉니다. AXFLOW 는 Claude CLI 연결(`anthropic-cli`)을 사용합니다.

## 현상

- 2026-12-26 AXOPM AWS 서버의 테넌트 `axflow_dev` 에서 `POST /api/v1/chat/completions` 를 형식 응답으로 2건 호출했습니다. 두 건 모두 `input_tokens` 가 2 였습니다(`output_tokens` 는 258, 270).
- 같은 테넌트 DB 의 `usage_logs` 에도 `input_tokens` 가 2 로 저장됐습니다.
- 응답에 `cache_creation_input_tokens`, `cache_read_input_tokens` 항목이 없습니다.

## 확인한 원인

CLI 는 입력 토큰을 새 입력, 캐시 쓰기, 캐시 읽기로 나누어 알려 줍니다. 실행기는 세 값을 모두 읽지만 api 로 전달할 때 캐시 두 값을 싣지 않습니다(main 9cb344dd 기준).

| 순번 | 위치 | 내용 |
|---|---|---|
| 1 | cli-runner `ClaudeCliWorker.parseUsage` | 캐시 쓰기와 읽기까지 읽음(정상) |
| 2 | aimbase-agent `RunnerController` | 일반 응답과 스트림 응답 두 곳 모두 `input_tokens`, `output_tokens` 만 전달 |
| 3 | platform-core `ClaudeCliRunnerClient.parseUsage` | `input_tokens`, `output_tokens` 만 읽음 |
| 4 | platform-core `ChatController` | 캐시 값이 0 보다 크면 응답에 싣는 처리가 이미 있음(정상) |

## 요청

1. 실행기가 캐시 쓰기와 캐시 읽기 토큰을 api 로 전달하고 api 가 이를 읽도록 수정해 주십시오. 응답 항목 이름은 지금 `ChatController` 가 쓰는 `cache_creation_input_tokens`, `cache_read_input_tokens` 를 그대로 사용하면 됩니다. `input_tokens` 의 뜻은 바꾸지 않아도 됩니다.
2. 일반 응답과 스트림 응답에 모두 적용해 주십시오. 워크플로우 실행 결과에서도 같은 값을 받을 수 있는지 알려 주십시오. AXFLOW 는 에이전트 시험 실행의 토큰도 한도에 포함합니다.
3. 같은 실행기 경로를 쓰는 Codex 연결도 같은 영향을 받는지 확인해 주십시오. 실행기의 `CodexEventReader` 는 캐시 토큰을 `input_tokens` 에서 빼고 따로 담습니다.

## 완료 기준

- `axflow_dev` 에서 형식 응답을 호출했을 때 `input_tokens`, `cache_creation_input_tokens`, `cache_read_input_tokens` 의 합이 CLI 가 알려 준 입력 토큰 합과 같습니다.
- AXOPM AWS 서버의 api 와 실행기에 반영됩니다. 실행기를 재시작하므로 AXOPM 사용 시간을 피해 주십시오.

## 기한

AXFLOW 가 AI 사용량 한도를 구현하기 전에 필요합니다. 그 전까지 AXFLOW 의 토큰 수 한도는 정확하지 않습니다.
