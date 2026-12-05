# T3-7 | CR-055 Evaluator-Optimizer 워크플로우 노드 상세 설계서

> 설계 버전: 1.3 | 최종 수정: 2026-12-05 | 관련 CR: CR-055, CR-193, CR-214, CR-199

**문서 번호**: T3-7
**관련 CR**: CR-055, CR-193(16절 코드 대조), CR-214(17절 작성과 검사의 대화 분리), CR-199(18절 스킬 스크립트 단계)
**작성일**: 2026-04-23
**상태**: 작성 완료 — 구현 착수 대기
**원본 요구사항**: [docs/origins/원본_요구사항_CR055_EvaluatorOptimizer_20260423.md](origins/원본_요구사항_CR055_EvaluatorOptimizer_20260423.md)

---

## 1. 목적과 범위

### 1.1 목적
Anthropic "Building Effective Agents" 6패턴 중 유일한 미구현 패턴인 **Evaluator-Optimizer**를 Aimbase 워크플로우 스튜디오에서 시각적으로 설계·실행할 수 있도록 한다. 생성 → 평가 → 재생성 피드백 루프를 하나의 워크플로우 노드로 캡슐화한다.

### 1.2 범위 — 포함
- `WorkflowStep.StepType` enum에 `EVALUATOR_LOOP` 1종 추가
- 노드 내부 실행기 `EvaluatorLoopStepExecutor` 신규 구현
- `StepContext`의 `{{loop.*}}` 변수 namespace 추가 (iteration 내부 컨텍스트)
- `workflow_runs.step_results` JSONB 내 `iterations[]` 필드 규약 확정 (테이블 스키마 변경 없음)
- WorkflowStudio 노드 팔레트에 신규 노드 1종 + 속성 패널
- 기본 evaluator 프롬프트 템플릿 3종 seed (`prompt_templates` 테이블, CR-036 경로)
- 단위 테스트 (executor 10+ 케이스) + 통합 테스트 (엔진 3 케이스)

### 1.3 범위 — 제외
- `LOOP_BACK` 엣지 / 임의 노드로 되돌아가는 일반화된 제어 흐름 → 옵션 B, 별도 CR
- DAG → 일반 그래프 전환, 사이클 감지, max_hops 런타임 로직
- Chat API에서의 루프 사용 (현재 `ToolCallHandler.executeLoop`가 담당, 본 CR은 워크플로우 한정)
- 다단계 루프(3-노드 이상) 전용 노드 타입 → `SUB_WORKFLOW` + `EVALUATOR_LOOP` 조합으로 커버

### 1.4 선행 의존성
- CR-032 멀티 프로바이더 LLM 어댑터 (generator/evaluator 각각 다른 connection_id 지정 가능)
- CR-036 `prompt_templates` 테이블 (기본 evaluator 프롬프트 seed 경로)
- CR-016 LLM Judge 인프라 — **재사용하지 않음** (Judge는 정책용). evaluator는 `LlmCallStepExecutor`와 동일 계열의 일반 LLM 호출로 구현하여 복잡도 최소화.

---

## 2. 데이터 모델 변경

### 2.1 Enum 확장 — WorkflowStepType
[backend/platform-core/src/main/java/com/platform/workflow/model/WorkflowStep.java:17-19](../backend/platform-core/src/main/java/com/platform/workflow/model/WorkflowStep.java#L17-L19)

```java
public enum StepType {
    LLM_CALL, TOOL_CALL, ACTION, CONDITION, PARALLEL,
    HUMAN_INPUT, SUB_WORKFLOW, AGENT_CALL,
    EVALUATOR_LOOP  // CR-055 신규
}
```

T3-1 업데이트: `WorkflowStepType` 표에 한 행 추가.

| 값 | 설명 |
|----|------|
| EVALUATOR_LOOP | 생성-평가-재생성 루프 (한 노드 내부에서 반복) [v7.10, CR-055] |

### 2.2 테이블 스키마 변경 — 없음
`workflow_runs.step_results` JSONB를 그대로 사용. iteration 이력은 해당 스텝의 결과 Map 안에 `iterations[]` 배열로 누적 저장한다. 별도 테이블/컬럼 추가 없음 → **마이그레이션 SQL 없음**.

### 2.3 `step_results` 내부 EVALUATOR_LOOP 결과 스키마

`workflow_runs.step_results[<stepId>]`에 저장되는 구조:

```json
{
  "output": "<최종 generator 출력 (raw text 또는 structured JSON)>",
  "structured_data": { "...": "..." },
  "iterations": [
    {
      "index": 0,
      "generator_output": "...",
      "evaluator_verdict": {
        "score": 7.2,
        "passed": false,
        "feedback": "원문의 은유가 평이하게 직역됨. 문장 리듬 부족."
      },
      "generator_ms": 3240,
      "evaluator_ms": 1180,
      "input_tokens": 524,
      "output_tokens": 312
    },
    {
      "index": 1,
      "generator_output": "...",
      "evaluator_verdict": { "score": 8.9, "passed": true, "feedback": "..." },
      "generator_ms": 3510,
      "evaluator_ms": 1050,
      "input_tokens": 612,
      "output_tokens": 340
    }
  ],
  "final_iteration": 1,
  "loop_exhausted": false,
  "pass_criteria_type": "SCORE_THRESHOLD",
  "total_duration_ms": 9080,
  "total_input_tokens": 1136,
  "total_output_tokens": 652
}
```

**설계 근거**
- `output` 필드는 최종 generator 출력 — 후속 스텝에서 `{{<stepId>.output}}`으로 동일 접근 규약 유지
- `iterations[]`는 감사/디버깅용 전체 이력 — UI에서 "반복 보기" 탐색에 사용
- `loop_exhausted: true`는 max_iterations 소진으로 종료된 경우 (품질 미달 상태 반환)
- 토큰 합산은 비용 집계 용이하게 상위에 집계

---

## 3. StepConfig JSONB 스펙

워크플로우 정의 JSON의 `steps[]` 배열 내 EVALUATOR_LOOP 스텝 형식:

```json
{
  "id": "translate-and-refine",
  "name": "문학 번역 개선 루프",
  "type": "EVALUATOR_LOOP",
  "dependsOn": ["extract-source-text"],
  "config": {
    "max_iterations": 3,

    "generator": {
      "model": "auto",
      "connection_id": null,
      "system": "당신은 한국어-영어 문학 번역가입니다. 원문의 은유와 리듬을 최대한 살려 번역하세요.",
      "prompt": "원문:\n{{extract-source-text.output}}\n\n{{#if loop.iteration > 0}}직전 번역:\n{{loop.previous_output}}\n\n평론가 피드백:\n{{loop.feedback}}\n\n위 피드백을 반영해 다시 번역해주세요.{{/if}}",
      "max_tokens": 4096
    },

    "evaluator": {
      "model": "auto",
      "connection_id": null,
      "prompt_template_key": "evaluator_literary_critic",
      "max_tokens": 1024,
      "response_format": {
        "type": "json_schema",
        "schema": {
          "type": "object",
          "required": ["score", "passed", "feedback"],
          "properties": {
            "score":   { "type": "number", "minimum": 0, "maximum": 10 },
            "passed":  { "type": "boolean" },
            "feedback":{ "type": "string", "maxLength": 2000 }
          }
        }
      }
    },

    "pass_criteria": {
      "type": "SCORE_THRESHOLD",
      "field": "score",
      "threshold": 8.5,
      "operator": "GTE"
    }
  },
  "timeoutMs": 120000
}
```

### 3.1 필드 정의

| 필드 | 타입 | 필수 | 기본값 | 설명 |
|------|------|------|--------|------|
| `max_iterations` | int | ✅ | 3 | 최대 반복. **상한 10** (BIZ-110, [§ 5.1](#51-새로-정의하는-비즈니스-규칙) 참조) |
| `generator.model` | string | ✅ | "auto" | `LLM_CALL`과 동일 규약 |
| `generator.connection_id` | string | ❌ | null | Connection ID (없으면 ModelRouter 폴백) |
| `generator.system` | string | ❌ | null | 시스템 프롬프트 (변수 치환 지원) |
| `generator.prompt` | string | ✅ | - | 유저 프롬프트 (변수 치환 지원, `{{loop.*}}` 포함) |
| `generator.max_tokens` | int | ❌ | 4096 | LLM_CALL과 동일 |
| `evaluator.model` | string | ✅ | "auto" | generator와 **다른 모델 권장** (비대칭성 원칙) |
| `evaluator.connection_id` | string | ❌ | null | - |
| `evaluator.prompt_template_key` | string | ❌ | - | prompt_templates 테이블 참조 (아래 3종 seed 중 택1) |
| `evaluator.prompt` | string | ❌ | - | `prompt_template_key` 대안, 인라인 프롬프트. 둘 중 하나 필수 |
| `evaluator.response_format` | object | ✅ | - | **JSON 강제 필수** — pass_criteria가 구조화 필드를 읽기 때문 |
| `pass_criteria.type` | enum | ✅ | - | `SCORE_THRESHOLD` / `JSONPATH_MATCH` / `LLM_JUDGE` |
| `pass_criteria.field` | string | ✅* | - | (SCORE_THRESHOLD) evaluator 출력 JSON 필드 경로 |
| `pass_criteria.threshold` | number | ✅* | - | (SCORE_THRESHOLD) 통과 임계값 |
| `pass_criteria.operator` | enum | ❌ | `GTE` | `GTE` / `GT` / `LTE` / `LT` / `EQ` |

### 3.2 `pass_criteria.type` 3종 상세

**SCORE_THRESHOLD** (기본, 권장)
- evaluator 응답 JSON의 `field` 경로 값을 숫자로 해석
- `operator`에 따라 `threshold`와 비교 → 통과 여부 결정
- 예: `{type, field: "score", threshold: 8.5, operator: "GTE"}` → evaluator가 score≥8.5 반환 시 루프 종료

**JSONPATH_MATCH**
- evaluator 응답에 대해 JSONPath 평가 → 결과가 true/비어있지 않음이면 통과
- 예: `{type, jsonpath: "$.passed", expected: true}` → evaluator가 `{"passed": true, ...}` 반환 시 종료

**LLM_JUDGE**
- evaluator의 응답 `passed` 필드를 그대로 사용 (가장 단순, 평가 로직을 evaluator 프롬프트에 위임)
- `pass_criteria: {type: "LLM_JUDGE"}` 한 줄로 설정 끝 — MVP에서 UI 기본값으로 제안
- `response_format.schema.properties.passed: boolean` 필수

**결정**: 초기 출시는 **SCORE_THRESHOLD를 UI 기본값**으로. 이유는 임계값이라는 단일 다이얼로 직관적 튜닝 가능 + 감사 로그에 숫자 점수가 누적되어 워크플로우 품질 회고가 쉬움.

---

## 4. 실행기 설계 — EvaluatorLoopStepExecutor

### 4.1 클래스 위치 및 인터페이스

[backend/platform-core/src/main/java/com/platform/workflow/step/EvaluatorLoopStepExecutor.java](../backend/platform-core/src/main/java/com/platform/workflow/step/EvaluatorLoopStepExecutor.java) (신규)

기존 `StepExecutor` 인터페이스 준수:

```java
@Component
public class EvaluatorLoopStepExecutor implements StepExecutor {
    @Override public WorkflowStep.StepType supports() { return StepType.EVALUATOR_LOOP; }
    @Override public Map<String, Object> execute(WorkflowStep step, StepContext context);
}
```

### 4.2 의존성

- `LlmCallStepExecutor` — **재사용**. generator/evaluator 모두 내부적으로 LLM 호출 1회이므로, 가상의 `WorkflowStep`을 조립해서 `LlmCallStepExecutor.execute()`를 그대로 호출. 코드 중복 및 LLM 호출 규약 분기 방지.
- `PromptTemplateService` — `evaluator.prompt_template_key` 지정 시 템플릿 본문 로드
- `ObjectMapper` — evaluator 응답 JSON 파싱
- (선택) `JsonPath` 라이브러리 — `JSONPATH_MATCH` 지원. 이미 `build.gradle.kts`에 포함된 Jayway JsonPath 활용

### 4.3 실행 흐름 (의사 코드)

```
execute(step, ctx):
    cfg = step.config()
    maxIter = min(cfg.max_iterations ?: 3, 10)  // BIZ-110 상한

    iterations = []
    prevOutput = null
    prevFeedback = null
    finalVerdict = null

    for i in 0 until maxIter:
        // 1) Generator 실행
        loopVars = {iteration: i, previous_output: prevOutput ?: "", feedback: prevFeedback ?: ""}
        genCtx = ctx.withLoopVars(loopVars)
        genStep = buildVirtualLlmStep("<stepId>.gen." + i, cfg.generator)
        genResult = llmExecutor.execute(genStep, genCtx)
        genOutput = genResult.output

        // 2) Evaluator 실행 (generator 출력을 evaluator 입력으로 주입)
        evalVars = {iteration: i, generator_output: genOutput, previous_feedback: prevFeedback ?: ""}
        evalCtx = ctx.withLoopVars(evalVars)
        evalStep = buildVirtualLlmStep("<stepId>.eval." + i, cfg.evaluator)
        evalResult = llmExecutor.execute(evalStep, evalCtx)
        verdict = parseJson(evalResult.output)  // {score, passed, feedback, ...}

        // 3) 기록
        iterations.add({index: i, generator_output: genOutput, evaluator_verdict: verdict, ...})

        // 4) pass_criteria 평가
        if evaluatePassCriteria(cfg.pass_criteria, verdict):
            return buildResult(output=genOutput, iterations, final_iteration=i, loop_exhausted=false)

        prevOutput = genOutput
        prevFeedback = verdict.feedback

    // 루프 소진
    lastGen = iterations.last().generator_output
    return buildResult(output=lastGen, iterations, final_iteration=maxIter-1, loop_exhausted=true)
```

### 4.4 실패 처리

| 실패 지점 | 처리 |
|----------|------|
| Generator LLM 호출 실패 (네트워크/토큰) | 해당 iteration 실패 기록 후 다음 iteration 진행 (`max_iterations` 소진 시 종료). 단, 연속 3회 실패 시 전체 스텝 FAIL 반환 |
| Evaluator LLM 호출 실패 | 동일 (연속 3회 실패 시 FAIL) |
| Evaluator JSON 파싱 실패 | 해당 iteration을 `verdict=null`로 기록, pass 실패로 간주하고 다음 iteration 진행 |
| pass_criteria 평가 중 스키마 불일치 (필드 없음 등) | 스텝 FAIL 반환 (설정 오류는 감춰선 안 됨) |
| `timeoutMs` 초과 | WorkflowEngine의 기존 timeout 로직에 따라 스텝 FAIL |

### 4.5 로깅 및 감사

- iteration 시작/종료마다 `log.info("EVALUATOR_LOOP [{}] iter {}/{} score={} passed={}", stepId, i, maxIter-1, score, passed)`
- `workflow_runs.step_results`에 전체 `iterations[]` 누적 → 기존 감사 로깅 인프라 자동 수혜
- LLM 호출별 `platformMetrics.recordLlmCall(...)` 자동 호출 (LlmCallStepExecutor 재사용 효과)

---

## 5. 비즈니스 규칙 변경

### 5.1 새로 정의하는 비즈니스 규칙

**BIZ-110 (신규)**: EVALUATOR_LOOP 노드의 `max_iterations`는 **런타임 상한 10**으로 하드 제한한다.
- 이유: 폭주 방지 + 비용 예측 가능성. 사용자가 50 같은 값을 넣어도 서버에서 10으로 clamp
- 적용: `EvaluatorLoopStepExecutor.execute()` 진입 시 `Math.min(userValue, 10)`
- UI: 슬라이더 max=10으로 표기

**BIZ-009 (기존 보존)**: 워크플로우 DAG는 Kahn 위상 정렬 가능해야 한다 (비순환성).
- EVALUATOR_LOOP는 노드 **내부**에서 루프 완결 → DAG 외부 불변식 유지. 본 CR은 BIZ-009에 영향 없음.

### 5.2 기존 규칙 영향 점검

| 규칙 | 영향 여부 | 비고 |
|------|----------|------|
| BIZ-001 도구 호출 루프 최대 5회 | 무영향 | Chat API 한정 |
| BIZ-009 워크플로우 DAG 위상 정렬 | 보존 | 노드 내부 캡슐화 |
| BIZ-020 감사 로깅 필수 | 준수 | iteration별 기록 |
| BIZ-028 (CR-028) LLM_CALL 토큰 초과 자동처리 | 자동 상속 | LlmCallStepExecutor 재사용 효과 |

---

## 6. API 설계

**신규 엔드포인트 없음**. 기존 `/api/v1/workflows` 엔드포인트가 JSONB로 steps 스펙을 받는 구조이므로, 노드 타입 `EVALUATOR_LOOP`는 스펙 수준 확장만으로 전달 가능.

### 6.1 검증 추가 (`WorkflowService.validate()` 수정)

워크플로우 저장 시 유효성 검증에 EVALUATOR_LOOP 규칙 추가:

- `config.max_iterations`: 1 ≤ N ≤ 10 (초과 시 `VALIDATION_ERROR` 반환)
- `config.generator.prompt`: 비어있지 않음
- `config.evaluator.prompt_template_key` XOR `config.evaluator.prompt`: 정확히 하나
- `config.evaluator.response_format.type`: `json_schema` 필수
- `config.pass_criteria.type`: 3종 enum 중 하나
- `SCORE_THRESHOLD`일 때: `field` + `threshold` 필수

[backend/platform-core/src/main/java/com/platform/service/WorkflowService.java] (기존 파일 수정)

### 6.2 OpenAPI / T3-2 문서 반영

T3-2 `WorkflowStepType` 테이블과 "워크플로우 생성" 요청 예시에 EVALUATOR_LOOP 케이스 추가 (1 블록).

---

## 7. 프론트엔드 설계

### 7.1 파일 구조

| 파일 | 변경 유형 | 내용 |
|------|----------|------|
| [frontend/src/types/workflow.ts] | 수정 | `StepType` 유니온에 `'EVALUATOR_LOOP'` 추가 + `EvaluatorLoopConfig` 인터페이스 |
| [frontend/src/components/workflow/nodes/EvaluatorLoopNode.tsx] | **신규** | React Flow 커스텀 노드 컴포넌트 |
| [frontend/src/components/workflow/NodePalette.tsx] | 수정 | 팔레트에 "평가-최적화 루프" 항목 추가 |
| [frontend/src/components/workflow/StepConfigPanel.tsx] | 수정 | EVALUATOR_LOOP 전용 속성 편집 섹션 분기 |
| [frontend/src/components/workflow/panels/EvaluatorLoopPanel.tsx] | **신규** | 전용 속성 패널 (generator/evaluator/pass_criteria 3 탭) |
| [frontend/src/pages/WorkflowRunDetail.tsx] | 수정 | iteration 이력 확장 뷰 ("반복 N회 펼쳐보기") |

### 7.2 노드 시각화

- **아이콘**: Lucide `RefreshCw` (화살표 원) — 루프 의미 즉시 전달
- **기본 색상**: 보라 계열 (`bg-purple-500/10 border-purple-500`) — 기존 LLM_CALL(파랑)/PARALLEL(초록)과 구분
- **노드 본문 표시**:
  - 상단: "평가-최적화 루프"
  - 중앙: generator 모델 / evaluator 모델 2줄
  - 하단: `max_iter: 3 · score≥8.5` 같은 요약 배지

### 7.3 속성 패널 UX (EvaluatorLoopPanel)

3개 탭 구조:

**탭 1: Generator**
- 모델 선택 (Select: auto/haiku/sonnet/opus/connection)
- 시스템 프롬프트 (Textarea, 변수 치환 힌트 표시)
- 유저 프롬프트 (Textarea, `{{loop.previous_output}}` `{{loop.feedback}}` 자동완성 버튼)
- max_tokens (슬라이더 1K-16K)

**탭 2: Evaluator**
- 모델 선택 (기본값 Generator와 다른 모델 권장 배너 표시)
- 프롬프트 모드 토글: **[템플릿 사용 | 직접 작성]**
  - 템플릿: 드롭다운에 3종 seed (`evaluator_literary_critic`, `evaluator_code_reviewer`, `evaluator_persona_copy`) + 미리보기 패널
  - 직접 작성: Textarea + response_format JSON 에디터
- "비대칭 원칙" 툴팁: "Generator와 같은 모델을 쓰면 자기 출력을 평가하게 되어 개선폭이 작아집니다"

**탭 3: 종료 조건**
- pass_criteria.type 라디오 (SCORE_THRESHOLD / JSONPATH_MATCH / LLM_JUDGE)
- SCORE_THRESHOLD 선택 시:
  - field 입력 (기본값 "score")
  - threshold 숫자 입력
  - operator 선택 (GTE 기본)
- max_iterations 슬라이더 (1-10, 기본 3)

### 7.4 실행 결과 뷰 (WorkflowRunDetail)

기존 스텝 결과 카드에 EVALUATOR_LOOP 한정 확장 뷰:
- "총 3회 중 2회차에 통과 (8.9점)" 요약 배지
- "반복 이력 펼쳐보기" 클릭 시 각 iteration의 generator 출력 + evaluator verdict을 아코디언으로 표시
- 각 iteration의 토큰/소요시간도 표기 (비용 회고용)

---

## 8. 프롬프트 템플릿 Seed

CR-036 `prompt_templates` 테이블에 3종 추가. Flyway 마이그레이션 1건:
`backend/platform-core/src/main/resources/db/migration/tenant/V{next}__cr055_evaluator_prompts.sql`

### 8.1 `evaluator_literary_critic` (문학/번역 비평)

```
당신은 까다로운 문학 평론가입니다.
아래 생성물을 원문의 의도·은유·리듬 보존 관점에서 평가하세요.

원문: {{loop.source}}
생성물: {{loop.generator_output}}
{{#if loop.previous_feedback}}직전 피드백: {{loop.previous_feedback}}{{/if}}

JSON으로만 응답:
{
  "score":   0~10 점수 (10이 완벽),
  "passed":  score >= 8.5 여부,
  "feedback":"구체적인 개선 방향 (2-3문장)"
}
```

### 8.2 `evaluator_code_reviewer` (코드 리뷰)

```
당신은 엄격한 시니어 엔지니어입니다. 아래 코드를 다음 기준으로 평가하세요:
- 정확성 (요구사항 충족)
- 가독성 (명명, 구조)
- 에러 처리
- 테스트 가능성

요구사항: {{loop.requirement}}
제출된 코드:
```
{{loop.generator_output}}
```

JSON으로만 응답:
{"score": 0~10, "passed": score >= 8, "feedback": "..."}
```

### 8.3 `evaluator_persona_copy` (마케팅 카피 페르소나 평가)

```
당신은 다음 페르소나입니다: {{loop.persona}}
아래 마케팅 카피가 당신에게 얼마나 매력적인지 평가하세요.
매력도(관심 유발), 신뢰도(과장 없음), 명확도(가치 전달) 3가지 기준.

카피: {{loop.generator_output}}

JSON으로만 응답:
{"score": 0~10, "passed": score >= 7.5, "feedback": "어떤 부분이 약한지"}
```

**언어 정책**: 각 템플릿은 영문 버전도 함께 seed (CR-036의 `locale` 컬럼). 기본 `locale=ko_KR`, 영문은 `en_US`.

---

## 9. StepContext 확장

### 9.1 `{{loop.*}}` 네임스페이스 추가

[backend/platform-core/src/main/java/com/platform/workflow/StepContext.java](../backend/platform-core/src/main/java/com/platform/workflow/StepContext.java) 수정:

- `resolveRef()`의 namespace 분기에 `"loop"` 추가
- EvaluatorLoopStepExecutor가 iteration 진입 전 `ctx.withLoopVars({iteration, previous_output, feedback, ...})`로 컨텍스트를 복사해 전달
- 루프 외부에서 `{{loop.*}}` 참조 시 빈 문자열 (기존 누락 변수 처리 규약과 동일)

### 9.2 새 메서드

```java
public StepContext withLoopVars(Map<String, Object> loopVars) {
    // inputData를 건드리지 않고 별도 loopData 필드로 주입
    return new StepContext(workflowRunId, workflowId, sessionId, inputData, stepResults, loopVars);
}
```

record 필드에 `Map<String, Object> loopData` 1개 추가 (nullable). 루프 외부 기존 사용처는 `null`로 호출되므로 영향 없음.

---

## 10. 테스트 명세

### 10.1 단위 테스트 — `EvaluatorLoopStepExecutorTest` (신규 10 케이스)

| # | 케이스 | 검증 포인트 |
|---|--------|------------|
| 1 | SCORE_THRESHOLD 1회차 통과 | iterations.length=1, loop_exhausted=false |
| 2 | SCORE_THRESHOLD 3회 소진 후 종료 | loop_exhausted=true, output=마지막 gen |
| 3 | SCORE_THRESHOLD 2회차 통과 | previous_output/feedback이 2회차 generator에 주입 |
| 4 | JSONPATH_MATCH 통과 조건 | `$.passed=true` 만족 시 종료 |
| 5 | LLM_JUDGE `passed` 필드 기반 | evaluator 응답의 passed 그대로 사용 |
| 6 | Generator 호출 1회 실패 후 다음 iter 성공 | iteration 실패 기록 + 다음 정상 진행 |
| 7 | Evaluator JSON 파싱 실패 | verdict=null, 계속 진행, 최종 loop_exhausted 체크 |
| 8 | max_iterations=15 입력 시 clamp=10 | 실제 실행 iteration 상한 10 |
| 9 | operator=GT 경계값 | threshold 정확히 같을 때 통과 안 됨 |
| 10 | generator/evaluator 같은 model 경고 로그 | WARN 레벨 로그 1건 |

### 10.2 통합 테스트 — `WorkflowEngineEvaluatorLoopIT` (신규 3 케이스)

| # | 케이스 | 검증 포인트 |
|---|--------|------------|
| 1 | LLM_CALL → EVALUATOR_LOOP → LLM_CALL 체인 | dependsOn 정상 동작, `{{evalStep.output}}` 후속에서 참조 |
| 2 | PARALLEL 내부 EVALUATOR_LOOP 여러 개 | 병렬 실행 + 각각 독립 iteration |
| 3 | EVALUATOR_LOOP 실패 후 onFailure 라우팅 | 연속 3회 Gen 실패 → 스텝 FAIL → onFailure 스텝 실행 |

### 10.3 FE 단위 테스트 (신규 3 케이스)

- `EvaluatorLoopPanel.test.tsx` — 탭 전환 + 프롬프트 템플릿 드롭다운 로드
- `EvaluatorLoopNode.test.tsx` — 노드 렌더링 + dependsOn 엣지 연결
- `useWorkflows.test.ts` (기존 확장) — EVALUATOR_LOOP 포함 워크플로우 POST/PUT 라운드트립

### 10.4 커버리지 목표
- `EvaluatorLoopStepExecutor` 라인 커버리지 85%+
- 전체 CR-055 범위 신규 라인 기준 80%+

---

## 11. 마이그레이션 및 배포

### 11.1 DB 마이그레이션
- **Master DB**: 없음
- **Tenant DB**: `V{next}__cr055_evaluator_prompts.sql` — prompt_templates seed 3종 × 2 locale = 6 rows INSERT

### 11.2 배포 순서
1. BE 배포 (StepType enum 확장 + EvaluatorLoopStepExecutor) — 기존 워크플로우 무영향
2. Flyway 마이그레이션 자동 적용 (prompt_templates seed)
3. FE 배포 (WorkflowStudio 노드 팔레트 확장)

### 11.3 호환성
- **하위 호환**: 기존 워크플로우 100% 영향 없음. `EVALUATOR_LOOP`는 신규 enum 값이므로 기존 JSONB 데이터에 존재하지 않음.
- **롤백**: BE만 롤백해도 기존 스텝들은 정상 동작. EVALUATOR_LOOP 스텝 포함 신규 워크플로우만 실행 실패 (명시적 에러: `StepExecutor not found`).

---

## 12. 구현 순서 (Sprint 52 계획)

| Phase | 작업 | 산출물 | 예상 공수 |
|-------|------|--------|----------|
| 1 | BE: StepType enum 확장 + StepContext.loopVars | 1 commit | 0.5일 |
| 2 | BE: EvaluatorLoopStepExecutor 구현 + pass_criteria 3종 | 1 commit | 1.5일 |
| 3 | BE: WorkflowService.validate() 규칙 추가 | 1 commit | 0.5일 |
| 4 | BE: 단위 + 통합 테스트 | 1 commit | 1일 |
| 5 | DB: Flyway 마이그레이션 (prompt_templates seed 3종) | 1 commit | 0.5일 |
| 6 | FE: 타입 + 팔레트 + 커스텀 노드 컴포넌트 | 1 commit | 1일 |
| 7 | FE: EvaluatorLoopPanel 속성 편집 UX | 1 commit | 1.5일 |
| 8 | FE: WorkflowRunDetail iteration 확장 뷰 | 1 commit | 0.5일 |
| 9 | 문서: T3-1/T3-2/운영 가이드 반영 | 1 commit | 0.5일 |
| 10 | E2E: 문학 번역 시나리오 데모 워크플로우 시드 | 1 commit | 0.5일 |

**합계**: 약 8일 (1.5 스프린트 분량)

---

## 13. 결정 완료 사항 (2026-04-23 승인)

### Q1. Evaluator 실패 재시도 정책 — ✅ 확정
**결정**: Evaluator 호출만 **1회 재시도**. 재시도 후에도 실패 시 해당 iteration을 `verdict=null`로 기록하고 다음 iteration 진행.

**근거**: Generator 출력은 이미 생성된 비싼 자산. Evaluator 네트워크 일시 장애로 버리는 건 낭비. 재시도 1회는 지연·비용 영향 미미(evaluator 호출은 max_tokens 1K 수준).

**구현 반영**:
- `EvaluatorLoopStepExecutor`의 의사 코드 수정: evaluator 호출을 `try(1회) → catch → retry(1회)` 래퍼로 감싼다
- 재시도 트리거 조건: 네트워크 타임아웃 / 5xx / JSON 파싱 실패 ❌ (파싱 실패는 재시도해도 동일 결과, 즉시 verdict=null)
- 재시도 경로는 `iterations[i].evaluator_retried: true` 플래그로 감사 로그 구분
- Generator 실패 재시도 정책은 § 4.4 원안 유지 (연속 3회 실패 시 전체 스텝 FAIL)

**의사 코드 갱신** (§ 4.3 evaluator 호출 구간):
```
evalResult = null
try:
    evalResult = llmExecutor.execute(evalStep, evalCtx)
except TransientException:
    log.warn("Evaluator transient failure, retrying once...")
    try:
        evalResult = llmExecutor.execute(evalStep, evalCtx)
        iterRecord.evaluator_retried = true
    except:
        verdict = null  # 포기, 다음 iteration으로
```

### Q2. iteration 이력 저장 방식 — ✅ 확정
**결정**: `workflow_runs.step_results` JSONB 내부 `iterations[]` 배열 누적 (§ 2.3 원안 유지). 별도 테이블 신설하지 않음.

**근거**: BIZ-110으로 max_iterations 상한 10 확정 → JSONB 크기 예측 가능(1 iteration ≈ 5KB, 최대 50KB). 별도 테이블은 YAGNI. 감사/검색 요구가 강해지면 후속 CR에서 분리 고려.

**구현 반영**: § 2.3, § 4.3, § 10.1 모두 원안 그대로 진행. DB 마이그레이션 영향 없음 재확인.

**향후 분리 트리거 (참고용)**:
- iteration 단위로 SQL 검색/집계 요구가 발생
- iteration 하나가 10KB를 초과하는 케이스가 반복 발생
- 감사 규정상 iteration별 독립 감사 레코드 요구

위 중 하나가 실무에서 확인되면 `workflow_run_iterations` 테이블 분리 CR 신규 발행.

---

## 14. 최종 승인 체크리스트

- [x] Q1 Evaluator 실패 재시도 정책 확정 (1회 재시도, verdict=null fallback)
- [x] Q2 iteration 이력 저장 방식 확정 (JSONB 유지)
- [x] 최종 승인 — **Sprint 52 착수 가능** (Phase 1부터 순차)

**작성**: Claude (CR-055 설계 담당)
**검토 요청자**: sykim1850
**승인일**: 2026-04-23
**승인 상태**: ✅ 최종 승인 완료 — 구현 착수 대기

---

## 15. 구현 중 설계 보정 이력 (Sprint 52, 2026-04-23 ~ 2026-04-24)

구현 Phase 6~8 진행 중 기존 FE 구조 조사 과정에서 세 가지 축소 결정이 내려졌다. 모두 **MVP 범위 유지 + 과설계 회피** 관점에서 타당하며, 실사용 피드백 후 확장 여지는 열어둔다.

### 15.1 FE 노드 컴포넌트 — 별도 `EvaluatorLoopNode.tsx` 미채택
- **원안(§ 7.1)**: React Flow 커스텀 노드 `EvaluatorLoopNode.tsx` 신규 컴포넌트
- **실제**: 기존 [WorkflowNode.tsx](../frontend/src/components/workflow/nodes/WorkflowNode.tsx)의 `TYPE_STYLES` 맵에 `evaluator_loop`/`EVALUATOR_LOOP` 스타일 2줄 추가로 해결
- **사유**: 기존 `WorkflowNode`가 모든 노드 타입을 스타일 맵으로 처리하는 구조라 별도 컴포넌트는 코드 중복. 고유 시각화(예: 루프 영역 강조)가 필요해지면 그때 분리

### 15.2 FE 속성 패널 — 3탭 UI → 3 JSON 필드
- **원안(§ 7.3)**: Generator / Evaluator / 종료 조건 3개 탭 + 프롬프트 템플릿 드롭다운 + 슬라이더 등
- **실제**: 기존 `ConfigPanel`의 `getConfigFields()` switch에 `EVALUATOR_LOOP` 케이스 추가 → 4개 필드(`max_iterations` + `generator`/`evaluator`/`pass_criteria` 3개 multiline JSON). `JSON_CONFIG_KEYS`에 3개 키 추가해 저장/로드 자동 직렬화
- **사유**: 기존 패널이 **타입별 flat 필드 리스트** 구조라 3탭 UI는 패널 전체 구조 변경이 필요. placeholder에 완전한 JSON 예시를 넣어 UX 손실 최소화. 실사용 피드백으로 JSON 편집 불편함이 누적되면 전용 패널로 업그레이드

### 15.3 프롬프트 seed — 한/영 2 locale → 영문 3종만
- **원안(§ 8)**: `locale=ko_KR` / `en_US` 각 3종 = 6 rows
- **실제**: V53 마이그레이션에서 `language='en'` 3 rows만 seed ([V53__cr055_evaluator_prompts.sql](../backend/platform-core/src/main/resources/db/migration/tenant/V53__cr055_evaluator_prompts.sql))
- **사유**: 기존 V47 seed가 CR-036 정책에 따라 영문만 저장하는 관례. 한국어 버전이 필요한 테넌트는 `version=2`로 운영 UI에서 추가하거나, 테넌트별 커스터마이징 경로로 관리. 초기 seed는 영문을 "single source of truth"로 유지
- **실제 컬럼**: `language` VARCHAR(10) (기존 테이블 스펙), `locale` 아님

### 15.4 영향 없는 부분 (원안 그대로 구현)
- StepType enum 확장 + StepContext.loopVars (Phase 1)
- EvaluatorLoopStepExecutor의 실행 흐름, pass_criteria 3종, 재시도 정책 (Phase 2)
- WorkflowValidator의 검증 규칙 7가지 (Phase 3)
- WorkflowRunDetail iteration 확장 뷰 (Phase 8) — `EvaluatorLoopDetail` 내장 컴포넌트로 구현

---

## 16. 코드 대조 (code_check) [CR-193, 2026-11-15]

### 16.1 목적과 범위

검사 LLM 이 글자 대조(예: 작성 결과의 법조문이 사건자료에 글자 그대로 있는가)를 놓치는 문제를 코드로 막는다. 회차마다 작성 결과에 스킬 묶음의 대조 스크립트를 돌리고, 그 결과를 회차 판정과 다음 작성 지적에 더한다. LLM 검사는 그대로 둔다. 요청과 결정은 [CR-193](CR-193_검사_반복에_코드_대조_결과를_더하는_기능.md), 규칙은 BIZ-195, 기능은 PRD-377.

포함: 설정 묶음 `code_check`, 회차 흐름, 스크립트 입출력 규약, 회차 기록, 저장 검증, 편집 화면과 실행 상세의 표시.
제외: 대조 스크립트 자체(쓰는 쪽 몫), 검사 LLM 에 대조 결과를 따로 넘기는 변수, 실패 시 재시도.

### 16.2 설정

```json
"code_check": {
  "skill": "lexflow-draft-checks",
  "version": 1,
  "script": "scripts/check_laws.py",
  "timeout_seconds": 30,
  "input": {
    "case": "{{input.case}}",
    "docType": "{{input.docType}}",
    "guide": "{{guide.output}}"
  }
}
```

| 칸 | 형식 | 필수 | 뜻 |
|---|---|---|---|
| `skill` | 글 | 예 | 스킬 묶음 이름. 테넌트 전용이 먼저다(BIZ-120) |
| `version` | 정수 1 이상 | 아니오 | 묶음 판. 없으면 단계가 시작할 때의 최신 판으로 한 번 고정한다 |
| `script` | 글 | 예 | 묶음 안 경로. 확장자는 `skills.runnable-extensions` 중 하나 |
| `timeout_seconds` | 정수 1 이상 | 아니오 | 회차당 실행 시간 한도. 없으면 `skills.script-timeout-seconds`, `skills.script-timeout-max-seconds` 를 넘으면 그 값 |
| `input` | 객체 | 아니오 | 스크립트에 넘길 값. 값마다 틀을 푼다. `{{참조}}` 하나뿐인 글은 참조한 값을 객체 그대로(`StepContext.resolveObject`), 그 밖의 글은 글로 푼다(`StepContext.resolve`). 객체와 배열 안의 글도 같은 규칙. `{{loop.*}}` 도 쓸 수 있다(검사 LLM 이 보는 것과 같은 값) |

### 16.3 회차 흐름

```
단계 시작
  code_check 가 있으면 준비한다(여기서 실패하면 단계 실패, 작성 호출 없음)
    스킬 해석: SkillCatalog.resolve(skill, version) 로 판 고정
    작업장: StepContext.workspacePath 가 없으면 실패(BIZ-122)
    묶음 풀기: SkillWorkspaceInstaller.install, script 가 묶음 안의 파일인지, 확장자가 실행 가능한지
    시간 한도 결정
회차 i
  1) 작성 (지금과 같다. 실패하면 코드 대조도 검사도 하지 않는다)
  2) 코드 대조: 입력 파일을 쓰고 스크립트를 돌려 결과를 회차 기록 code_check 에 넣는다
  3) 검사 LLM (지금과 같다. 코드 대조가 위반을 찾아도 돈다)
  4) 판정: 검사 결과가 통과 기준을 통과하고, 코드 대조가 passed true 일 때만 통과
  5) 미통과면 다음 작성 지적 = 코드 대조 feedback(위반일 때) 다음 줄에 검사 feedback. 빈 쪽은 뺀다
```

- 코드 대조가 오류인 회차는 통과가 아니다. 다음 작성 지적에는 검사 feedback 만 넘긴다.
- 검사 LLM 의 `{{loop.previous_feedback}}` 에는 5) 에서 만든 합친 지적이 들어간다. 두 번째 검사가 코드 지적이 고쳐졌는지도 본다.
- 통과한 회차의 `final_verdict` 는 지금처럼 검사 결과다. 결과의 다른 칸(`output`, `structured_data`, `final_iteration`, `loop_exhausted`)의 뜻은 그대로다.

### 16.4 대조 스크립트 입출력 규약

| 항목 | 규약 |
|---|---|
| 작업 폴더 | run 작업장 |
| 인자 | 입력 파일의 작업장 기준 상대 경로 하나. 파일은 `.code-check/` 아래 회차마다 새 이름으로 쓰고, 실행이 끝나면 지운다 |
| 입력 파일 | UTF-8 JSON `{"step_id", "iteration", "output", "output_text", "input"}`. `iteration` 은 0 부터. `output` 은 작성 결과의 구조화 출력(없으면 null), `output_text` 는 작성 결과 글, `input` 은 16.2 의 `input` 을 푼 값(없으면 빈 객체) |
| 출력 | stdout 전체가 JSON 객체 하나(뒤에 다른 글이 붙으면 규약 밖). `passed` boolean 필수. `feedback` 은 있으면 글이고, `passed` 가 false 면 비지 않은 글이어야 한다. `issues` 는 선택이며 있으면 배열 |
| 종료 코드 | 0. 위반도 0 으로 끝내고 `passed: false` 로 알린다 |
| 시간 | `timeout_seconds`. 넘으면 실행 컨테이너가 프로세스를 죽인다 |
| 출력 상한 | stdout, stderr 각각 `skills.script-output-max-bytes`. 잘린 stdout 은 규약 밖 출력이다 |
| 환경 | 실행 컨테이너(BIZ-122). Python 3.12(python-docx, openpyxl, pillow, pyhwp, playwright), Node.js(docx), bash. 인터넷과 비밀값 없음, 표준 입력 없음, 환경 변수는 PATH, HOME, LANG 뿐 |

### 16.5 회차 기록

`iterations[i].code_check` 를 더한다. `code_check` 설정이 없거나 작성이 실패한 회차에는 없다.

```json
"code_check": {
  "passed": false,
  "feedback": "민법 제598조가 사건자료와 작성법에 없다. [확인 필요]로 바꾼다",
  "issues": [ { "rule": 1, "where": "민법 제598조", "fix": "[확인 필요]" } ],
  "exit_code": 0,
  "timed_out": false,
  "duration_ms": 412,
  "error": null
}
```

- 오류 회차는 `passed` 가 null, `error` 에 까닭(`exit code 1`, `timed out after 30s`, `stdout is not a JSON object`, `passed must be a boolean`, `feedback must be a string`, `feedback is required when passed is false`, `issues must be an array`, 실행 컨테이너 문구), `stderr` 에 실행 컨테이너가 돌려준 stderr 를 남긴다.
- 실행 컨테이너에 닿지 못한 오류는 `exit_code`, `timed_out`, `duration_ms` 가 없다.

### 16.6 실패 처리

| 상황 | 언제 알 수 있나 | 처리 |
|---|---|---|
| 칸 누락, 칸 형식 | 저장 | 400 (16.7) |
| 없는 스킬이나 판, 묶음 밖이거나 없는 스크립트, 실행할 수 없는 확장자, 작업장 없음 | 단계 시작 | 단계 실패. 작성 호출 없음 |
| 종료 코드 0 아님, 시간 초과, 규약 밖 출력, 실행 컨테이너 오류 | 회차 | 그 회차 미통과, 오류 기록, WARN 로그, 다음 회차. 재시도 없음. 단계는 실패하지 않는다 |

### 16.7 저장 검증 (WorkflowValidator)

`config.code_check` 가 있으면 객체이고, `skill`, `script` 는 비지 않은 글, `version`, `timeout_seconds` 는 있으면 1 이상 정수, `input` 은 있으면 객체다. 스킬과 판이 있는지, 확장자가 실행 가능한지는 저장 때 보지 않는다(판은 저장 뒤에 올라올 수 있고, 실행 가능한 확장자는 운영 설정이다). 문구는 `step '<id>': code_check.<칸> ...`.

### 16.8 구성 요소

| 부품 | 변경 | 내용 |
|---|---|---|
| `skill/SkillScriptRunner` | 신규 | 묶음을 작업장에 풀고 스크립트 경로가 묶음 안인지 확인, 시간 한도 계산, 실행 컨테이너 호출. `SkillRunTool` 과 코드 대조가 같이 쓴다 |
| `tool/builtin/SkillRunTool` | 수정 | 위 세 가지를 `SkillScriptRunner` 로 옮긴다. 동작과 문구는 그대로 |
| `workflow/step/CodeCheckRunner` | 신규 | 16.3 의 준비, 입력 파일 쓰기와 지우기, 출력 해석, 회차 기록 만들기 |
| `workflow/step/EvaluatorLoopStepExecutor` | 수정 | 단계 시작 때 준비, 회차마다 코드 대조, 판정과 지적 합치기 |
| `workflow/WorkflowValidator` | 수정 | 16.7 |

### 16.9 화면

| 화면 | 변경 |
|---|---|
| 워크플로우 편집 속성 패널(`ConfigPanel`) | 검사 반복에 「코드 대조 (JSON, 선택)」 칸. `JSON_CONFIG_KEYS` 에 `code_check` 를 넣어 객체로 저장한다. 비우면 칸을 지운다. 지금은 모르는 객체 칸을 열었다 저장하면 글로 바뀌어 저장 검증에 걸린다 |
| 실행 상세 반복 이력(`WorkflowDetail`) | 회차 머리에 「코드 대조 통과」, 「코드 대조 위반」, 「코드 대조 오류」 표시. 펼치면 지적, issues, 오류와 stderr |

### 16.10 호환과 영향 없음

- `code_check` 가 없는 단계는 동작과 결과가 같다.
- 테이블, API, 상태, 이벤트는 바뀌지 않는다. 회차 기록은 `workflow_runs.step_results` JSONB 안에 칸이 더해질 뿐이다.
- 실행 컨테이너 동시 실행 수(`SANDBOX_MAX_CONCURRENCY`, 기본 2)를 `skill_run` 과 나눠 쓴다. 자리를 기다리는 시간은 `aimbase.skill-sandbox.response-grace-seconds` 안에서 기다린다.

### 16.11 시험

- 단위: T3-5 「검사 반복 코드 대조 (CR-193)」 TC-ECK-001 ~ 015
- 통합: 시험항목 IT-23-001 ~ 007

## 17. 작성과 검사의 대화 분리 [CR-214, 2026-12-04]

Claude CLI, Codex CLI 연결에서 작성과 검사가 실행 번호 하나의 대화를 이어 써서, 검사 요청에 검사 지시문이 빠지고 검사가 작성 대화에 남은 작성 지시문으로 판단하던 결함을 고친다.

- 회차의 작성, 검사, 검사 재시도는 LLM_CALL 실행부를 부르므로 BIZ-314 가 그대로 걸린다. 각자 새 대화에서 돌고 끝나면 닫는다. 이 실행부는 고치지 않는다
- 검사 LLM 은 `evaluator.system` 과 `evaluator.prompt` 만 받는다. 작성 지시문과 작성 과정은 보지 않는다. 검사에 필요한 것은 `loop.generator_output`, `loop.previous_feedback` 과 단계 틀 변수로 넘긴다
- 2회차 작성도 새 대화다. 작성 지시문, 직전 초안(`loop.previous_output`), 지적(`loop.feedback`)을 받는다
- `{{input.case}}` 같은 객체 값은 JSON 으로 들어간다(BIZ-315)
- 회차 기록(`iterations`), 결과 자리, 최대 반복 횟수, 코드 대조(16절)는 바뀌지 않는다
- 시험: T3-5 TC-LLMCONV-005, 시험항목 IT-36-001

## 18. 스킬 스크립트 단계 (SKILL_SCRIPT) [CR-199, 2026-11-16]

### 18.1 목적과 범위

워크플로우 단계 하나로 스킬 묶음의 스크립트를 돌려 앞 단계 값을 가공하고, 그 결과를 다음 단계가 객체로 참조하게 한다. 개인정보 거르기처럼 AI 지시로 대신하면 안 되는 일을 코드로 한다. 요청과 결정은 [CR-199](CR-199_워크플로우_단계에서_스킬_스크립트로_값_가공.md), 규칙은 BIZ-285, 기능은 PRD-642.

포함: 단계 종류 `SKILL_SCRIPT`, 설정, 스크립트 입출력 규약, 단계 결과와 참조, 실패, 실행 기록, 저장 검증, 편집 화면, 코드 대조(16절)와 나눠 쓰는 공통 부품.
제외: 스크립트 자체(쓰는 쪽 몫), 글 자리에 든 객체 값의 JSON 직렬화, TOOL_CALL 입력의 목록 치환, FOREACH 몸통 편집 칸.

### 18.2 설정

```json
{
  "id": "query",
  "type": "SKILL_SCRIPT",
  "config": {
    "skill": "lexflow-law-research",
    "version": 1,
    "script": "scripts/filter_queries.py",
    "timeout_seconds": 30,
    "input": { "plan": "{{plan.structured_data}}", "note": "사건 {{input.docType}}" }
  }
}
```

칸의 형식과 뜻은 16.2 의 `code_check` 와 같다(`skill`, `version`, `script`, `timeout_seconds`, `input`). `{{loop.*}}` 는 없다. 단계 하나라 회차가 없다.

### 18.3 실행 흐름

```
단계 시작
  1) 칸 읽기(형식이 틀리면 단계 실패)
  2) 작업장: StepContext.workspacePath 가 없으면 실패(BIZ-122)
  3) 스킬 해석과 묶음 풀기, 스크립트 파일과 확장자 확인, 시간 한도 결정(16.3 과 같다)
  4) input 풀기(16.2 규칙)
  5) 도구 사용 사건 TOOL_USE(skill_script)
  6) 입력 파일을 쓰고 실행 컨테이너로 스크립트를 돌린 뒤 입력 파일을 지운다
  7) 결과 해석(18.4). 성공이면 도구 결과 사건 TOOL_RESULT(성공, 본문 stdout) 뒤 단계 결과(18.5)
     실패면 도구 결과 사건 TOOL_RESULT(실패, 본문 실패 문구와 stderr) 뒤 예외
```

### 18.4 스크립트 입출력 규약

| 항목 | 규약 |
|---|---|
| 작업 폴더 | run 작업장 |
| 인자 | 입력 파일의 작업장 기준 상대 경로 하나. 파일은 `.skill-script/` 아래 실행마다 새 이름으로 쓰고, 끝나면 지운다 |
| 입력 파일 | UTF-8 JSON `{"step_id", "input"}`. `input` 은 18.2 의 `input` 을 푼 값(없으면 빈 객체) |
| 출력 | stdout 전체가 JSON 객체 하나. 뒤에 다른 글이 붙으면 규약 밖이다. 칸은 쓰는 쪽이 정한다 |
| 종료 코드 | 0 |
| 시간, 출력 상한, 환경 | 16.4 와 같다 |

성공은 종료 코드 0, 시간 안, stdout 이 잘리지 않음, stdout 전체가 JSON 객체 하나일 때뿐이다(BIZ-285).

### 18.5 단계 결과와 참조

```json
{
  "output": { "laws": [ { "law": "민법", "article": "059800" } ], "summary": "..." },
  "skill": "lexflow-law-research",
  "version": 1,
  "script": "scripts/filter_queries.py",
  "exit_code": 0,
  "duration_ms": 412,
  "stderr": "..."
}
```

| 참조 | 값 | 쓰는 자리 |
|---|---|---|
| `{{query.output.laws}}` | 목록 그대로(`StepContext.resolveObject`) | FOREACH `items`, 다른 스크립트 단계나 코드 대조의 `input` |
| `{{query.output.summary}}` | 글 | LLM 요청문, 도구 입력의 글 자리 |

- `stderr` 는 비지 않았을 때만 둔다. `version` 은 실제로 돈 판이다
- 엔진이 붙이는 `_durationMs` 는 단계 전체 시간이다
- 글 자리에 객체(`{{query.output}}` 등)를 넣으면 지금처럼 Java 문자열 꼴이다. 글이 필요하면 스크립트가 글 칸을 만든다

### 18.6 실패

| 상황 | 언제 | 처리 |
|---|---|---|
| 칸 누락, 칸 형식 | 저장 | 400 (18.8) |
| 없는 스킬이나 판, 묶음 밖이거나 없는 스크립트, 실행할 수 없는 확장자, 작업장 없음 | 단계 시작 | 단계 실패. 실행 컨테이너 호출 없음, 사건 없음 |
| 종료 코드 0 아님, 시간 초과, 잘린 stdout, JSON 객체 아닌 stdout, 실행 컨테이너 오류 | 실행 뒤 | 단계 실패 |

- 문구: `SKILL_SCRIPT step '<id>': <까닭>`. 까닭은 `exit code N`, `timed out after Ns`, `stdout is not a JSON object`, `stdout is not a JSON object (truncated at N bytes)`, 실행 컨테이너 문구다. stderr 가 있으면 `: ` 뒤에 앞 1000자를 붙인다
- 실패는 다른 단계와 같이 워크플로우 오류 처리(재시도, `on_failure`)를 탄다

### 18.7 실행 기록

| 사건 | 도구 이름 | 내용 |
|---|---|---|
| TOOL_USE | `skill_script` | 입력 `{skill, version, script, input}`(푼 값, 실제 판) |
| TOOL_RESULT | `skill_script` | 시간(ms), 성공 여부, 실패 문구, 본문(성공이면 stdout, 실패면 실패 문구 다음 줄에 stderr) |

### 18.8 저장 검증 (WorkflowValidator)

`type` 이 `SKILL_SCRIPT` 면 `config` 가 객체이고, `skill`, `script` 는 비지 않은 글, `version`, `timeout_seconds` 는 있으면 1 이상 정수, `input` 은 있으면 객체다. FOREACH `body` 가 이 종류여도 같게 본다. 스킬, 판, 확장자는 16.7 과 같은 까닭으로 단계 시작 때 본다. 문구는 `step '<id>': config.<칸> ...`, 몸통이면 `step '<id>' body: config.<칸> ...`.

### 18.9 구성 요소

| 부품 | 변경 | 내용 |
|---|---|---|
| `workflow/step/SkillScriptSupport` | 신규 | 16절과 17절이 같이 쓰는 것. 칸 읽기, 스킬 해석과 묶음 풀기, 스크립트 파일과 확장자 확인, 시간 한도, 입력 파일 쓰기와 실행과 지우기, stdout JSON 객체 읽기, input 풀기 |
| `workflow/step/CodeCheckRunner` | 수정 | 위 부품을 쓴다. 동작과 문구는 그대로 |
| `workflow/step/SkillScriptStepExecutor` | 신규 | 18.3 |
| `workflow/model/WorkflowStep.StepType` | 수정 | `SKILL_SCRIPT` |
| `workflow/WorkflowValidator` | 수정 | 18.8. 16.7 과 칸 검사를 나눠 쓴다 |

### 18.10 화면

| 화면 | 변경 |
|---|---|
| 워크플로우 편집 단계 목록(`NodePalette`), 노드(`WorkflowNode`), 종류 맞춤(`flowToWorkflow`, `workflowToFlow`) | 「스킬 스크립트」(`skill_script` 와 `SKILL_SCRIPT`) |
| 편집 속성 패널(`ConfigPanel`) | 스킬, 판(숫자), 스크립트, 시간 한도 초(숫자), 입력(JSON). 입력은 `JSON_CONFIG_KEYS` 의 `input` 으로 객체 저장, 숫자 칸은 숫자로 저장 |
| 실행 상세 | 바꾸지 않는다. 단계 결과와 도구 사건을 지금 꼴로 보여 준다 |

### 18.11 호환과 영향 없음

- 새 단계 종류라 기존 워크플로우의 동작과 결과는 같다. `skill_run` 도구와 TOOL_CALL 은 바뀌지 않는다
- 테이블, API 꼴은 바뀌지 않는다. 단계 결과는 `workflow_runs.step_results` JSONB 에 실린다
- 실행 컨테이너 동시 실행 수를 `skill_run`, 코드 대조와 나눠 쓴다(16.10)

### 18.12 시험

- 단위: T3-5 「스킬 스크립트 단계 (CR-199)」 TC-SKS-001 ~ 012
- 통합: 시험항목 IT-25-001 ~ 004
