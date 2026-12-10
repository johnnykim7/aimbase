-- CR-235 BIZ-353, BIZ-354: 실행 스레드는 실행을 시작한 api 안에만 있어 api 가 내려가면 진행 중 실행이 끝 상태로 바뀌지 않았다.
-- 실행을 돌리는 서버가 이 칸을 주기적으로 고치고, 감시기는 이 칸(비었으면 started_at)이 오래된 진행 중 실행을 실패로 닫는다.
ALTER TABLE workflow_runs ADD COLUMN IF NOT EXISTS heartbeat_at TIMESTAMPTZ;

-- 감시기가 주기마다 진행 중 실행만 찾는다. 끝난 실행이 대부분이라 진행 중 상태만 담는다.
CREATE INDEX IF NOT EXISTS idx_workflow_runs_live ON workflow_runs (status) WHERE status IN ('running', 'RUNNING');
