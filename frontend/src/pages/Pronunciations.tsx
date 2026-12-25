import { useState, type FormEvent } from "react";
import { ActionButton } from "../components/common/ActionButton";
import { DataTable, type Column } from "../components/common/DataTable";
import { EmptyState } from "../components/common/EmptyState";
import { FormField } from "../components/common/FormField";
import { Modal } from "../components/common/Modal";
import { Page } from "../components/layout/Page";
import { Input } from "../components/ui/input";
import {
  useCreatePronunciation,
  useDeletePronunciation,
  usePronunciations,
  useUpdatePronunciation,
} from "../hooks/usePronunciations";
import type { Pronunciation } from "../types/pronunciation";

const MAX_TERM = 50;
const MAX_SPOKEN = 100;

type FormErrors = { term?: string; spoken?: string; save?: string };

const DUPLICATE_MESSAGE = "이미 등록한 표기입니다.";

function saveErrors(err: Error): FormErrors {
  if (err.message === "pronunciation_duplicate") return { term: DUPLICATE_MESSAGE };
  if (err.message === "pronunciation_not_found") return { save: "이미 삭제된 발음입니다. 창을 닫고 다시 확인해 주세요." };
  return { save: "저장하지 못했습니다. 잠시 후 다시 시도해 주세요." };
}

export default function Pronunciations() {
  const { data: items = [], isLoading, isError } = usePronunciations();
  const create = useCreatePronunciation();
  const update = useUpdatePronunciation();
  const remove = useDeletePronunciation();

  const [editing, setEditing] = useState<{ target: Pronunciation | null } | null>(null);
  const [term, setTerm] = useState("");
  const [spoken, setSpoken] = useState("");
  const [errors, setErrors] = useState<FormErrors>({});
  const [removing, setRemoving] = useState<Pronunciation | null>(null);

  const saving = create.isPending || update.isPending;

  const openEdit = (target: Pronunciation | null) => {
    setTerm(target?.term ?? "");
    setSpoken(target?.spoken ?? "");
    setErrors({});
    setEditing({ target });
  };

  const openRemove = (target: Pronunciation) => {
    remove.reset();
    setRemoving(target);
  };

  const handleSave = (e: FormEvent) => {
    e.preventDefault();
    if (!editing || saving) return;
    const target = editing.target;
    const body = { term: term.trim(), spoken: spoken.trim() };
    const duplicated = items.some((i) => i.id !== target?.id && i.term.toLowerCase() === body.term.toLowerCase());
    const found: FormErrors = {};
    if (!body.term) found.term = "표기를 입력해 주세요.";
    else if (duplicated) found.term = DUPLICATE_MESSAGE;
    if (!body.spoken) found.spoken = "발음을 입력해 주세요.";
    setErrors(found);
    if (found.term || found.spoken) return;

    const done = { onSuccess: () => setEditing(null), onError: (err: Error) => setErrors(saveErrors(err)) };
    if (target) update.mutate({ id: target.id, data: body }, done);
    else create.mutate(body, done);
  };

  const addButton = (
    <ActionButton variant="primary" icon="+" onClick={() => openEdit(null)}>발음 추가</ActionButton>
  );

  const columns: Column<Pronunciation>[] = [
    { header: "표기", render: (p) => <span className="text-[13px] text-foreground break-all">{p.term}</span> },
    { header: "발음", render: (p) => <span className="text-[13px] text-foreground break-all">{p.spoken}</span> },
    {
      header: "수정일",
      render: (p) => (
        <span className="text-xs text-muted-foreground">{new Date(p.updated_at).toLocaleDateString("ko-KR")}</span>
      ),
      width: "140px",
    },
    {
      header: "액션",
      render: (p) => (
        <div className="flex gap-1.5">
          <ActionButton small onClick={() => openEdit(p)}>편집</ActionButton>
          <ActionButton small onClick={() => openRemove(p)}>
            <span className="text-destructive">삭제</span>
          </ActionButton>
        </div>
      ),
      width: "150px",
    },
  ];

  return (
    <Page actions={addButton}>
      {isError ? (
        <EmptyState title="발음 사전을 불러오지 못했습니다." description="잠시 후 다시 시도해 주세요." />
      ) : items.length === 0 && !isLoading ? (
        <div className="bg-card border border-border rounded-xl">
          <EmptyState
            title="등록한 발음이 없습니다."
            description="예를 들어 「3PL」을 「쓰리피엘」로 읽도록 등록할 수 있습니다."
            action={addButton}
          />
        </div>
      ) : (
        <DataTable columns={columns} data={items} keyExtractor={(p) => p.id} loading={isLoading} />
      )}

      <Modal
        open={editing !== null}
        onClose={() => setEditing(null)}
        title={editing?.target ? "발음 편집" : "발음 추가"}
      >
        <form onSubmit={handleSave} noValidate>
          <FormField label="표기" hint="글에 적힌 그대로 입력합니다. 영문 대문자와 소문자는 구분하지 않습니다." error={errors.term}>
            <Input
              aria-label="표기"
              aria-invalid={!!errors.term}
              autoFocus
              maxLength={MAX_TERM}
              value={term}
              onChange={(e) => setTerm(e.target.value)}
            />
          </FormField>
          <FormField label="발음" hint="소리 나는 대로 한글로 입력합니다." error={errors.spoken}>
            <Input
              aria-label="발음"
              aria-invalid={!!errors.spoken}
              maxLength={MAX_SPOKEN}
              value={spoken}
              onChange={(e) => setSpoken(e.target.value)}
            />
          </FormField>
          {errors.save && <div className="text-xs text-destructive mb-3">{errors.save}</div>}
          <div className="flex gap-2 justify-end">
            <ActionButton onClick={() => setEditing(null)}>취소</ActionButton>
            <ActionButton type="submit" variant="primary" disabled={saving}>저장</ActionButton>
          </div>
        </form>
      </Modal>

      <Modal open={removing !== null} onClose={() => setRemoving(null)} title="발음 삭제">
        <p className="text-sm font-semibold text-foreground mb-3 break-all">
          {removing?.term} / {removing?.spoken}
        </p>
        <p className="text-sm text-foreground mb-4">이 발음을 삭제합니다. 다음 음성부터 적용됩니다.</p>
        {remove.isError && (
          <div className="text-xs text-destructive mb-3">삭제하지 못했습니다. 잠시 후 다시 시도해 주세요.</div>
        )}
        <div className="flex gap-2 justify-end">
          <ActionButton onClick={() => setRemoving(null)}>취소</ActionButton>
          <ActionButton
            variant="danger"
            disabled={remove.isPending}
            onClick={() => removing && remove.mutate(removing.id, { onSuccess: () => setRemoving(null) })}
          >
            삭제
          </ActionButton>
        </div>
      </Modal>
    </Page>
  );
}
