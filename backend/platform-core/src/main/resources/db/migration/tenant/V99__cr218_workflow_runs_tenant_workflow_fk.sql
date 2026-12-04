-- CR-218 BIZ-325: 실행 기록의 workflow_id 에는 테넌트 워크플로우 번호, 공용 워크플로우 실행 번호(platform:<공용 번호>),
-- 대화 실행의 빈 값이 함께 들어간다. 공용 워크플로우는 Master DB 에 있어 테넌트 workflows 를 가리키는 외래키가
-- platform: 번호를 거절했고, 공용 워크플로우를 바로 실행하거나 하위로 부르면 실행 기록이 저장되지 않았다.
-- 외래키를 테넌트 워크플로우 번호만 담는 계산 칸으로 옮긴다. 접두사 'platform:' 은 WorkflowEngine.PLATFORM_WORKFLOW_ID_PREFIX 와 같아야 한다.
-- 지금 있는 행은 모두 통과한다. 테넌트 번호 행은 원래 외래키를 지켰고, platform: 번호 행과 빈 값 행은 계산 칸이 비어 외래키를 보지 않는다.

ALTER TABLE workflow_runs DROP CONSTRAINT IF EXISTS workflow_runs_workflow_id_fkey;

ALTER TABLE workflow_runs ADD COLUMN IF NOT EXISTS tenant_workflow_id VARCHAR(100)
    GENERATED ALWAYS AS (CASE WHEN workflow_id LIKE 'platform:%' THEN NULL ELSE workflow_id END) STORED;

ALTER TABLE workflow_runs DROP CONSTRAINT IF EXISTS fk_workflow_runs_tenant_workflow;
ALTER TABLE workflow_runs ADD CONSTRAINT fk_workflow_runs_tenant_workflow
    FOREIGN KEY (tenant_workflow_id) REFERENCES workflows(id);
