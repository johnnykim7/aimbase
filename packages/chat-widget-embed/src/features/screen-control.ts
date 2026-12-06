import type { ToolLabel, WidgetContext, WidgetFeature } from "../frame/context";
import { defineStrings } from "../frame/i18n";
import { SCREEN_ACTIONS, type ScreenActionName, type ScreenOutcome } from "../frame/screen-agent";

/**
 * 화면 조작(CR-230, PRD-680 ~ PRD-684). 대화 스트림의 screen_action 을 화면 쪽 실행에 넘기고 결과를 서버에 돌려준다.
 * 실행은 위젯 틀(ctx.screen)이 한다. 위젯이 붙은 문서에서 돌거나, iframe 방식이면 부모 화면의 붙이는 쪽 스크립트가 돈다.
 * 기다림과 마감, 승인은 서버가 정한다. 이 기능은 실행하고 알릴 뿐이다(T3-2 화면 조작 결과).
 */

const S = defineStrings({
  ko: {
    running: "화면 조작 중",
    read: "화면 읽기",
    click: "누르기",
    type: "입력",
    press: "키",
    highlight: "위치 안내",
  },
  en: {
    running: "Using the page",
    read: "Read page",
    click: "Click",
    type: "Type",
    press: "Key",
    highlight: "Point out",
  },
});

type Texts = (typeof S)["ko"];

const EVENT_SCREEN_ACTION = "screen_action";
/** 화면 조작 턴이 끝난 뒤에도 마지막 누르기, 입력, 키에서 이만큼 안에 화면 키가 바뀌면 AI 가 옮긴 것으로 본다(BIZ-336) */
export const AI_NAV_GRACE_MS = 5_000;
/** 결과 보내기가 네트워크 오류일 때 다시 보내는 횟수(BIZ-332) */
export const RESULT_RETRIES = 1;
const HTTP_CONFLICT = 409;

const TOOL_ACTIONS: Record<string, ScreenActionName> = {
  screen_read: "read",
  screen_click: "click",
  screen_type: "type",
  screen_press: "press",
  screen_highlight: "highlight",
};

/** 화면을 옮길 수 있는 동작. 이 동작 뒤 잠깐은 화면 키가 바뀌어도 대화를 이어 간다 */
const MOVING: ReadonlySet<ScreenActionName> = new Set<ScreenActionName>(["click", "type", "press"]);

/** 대화 스트림 screen_action 의 data(T3-2 대화 스트림 이벤트) */
interface ActionData {
  action_id: string;
  action: ScreenActionName;
  args: Record<string, unknown>;
  approved: boolean;
  max_items: number;
  expires_at?: string;
}

function asAction(data: unknown): ActionData | null {
  const d = data as Partial<ActionData> | null;
  if (!d || typeof d.action_id !== "string" || !d.action_id) return null;
  if (typeof d.action !== "string" || !(SCREEN_ACTIONS as readonly string[]).includes(d.action)) return null;
  if (typeof d.max_items !== "number" || !(d.max_items > 0)) return null;
  const args = d.args && typeof d.args === "object" && !Array.isArray(d.args) ? d.args : {};
  return {
    action_id: d.action_id,
    action: d.action,
    args,
    approved: d.approved === true,
    max_items: d.max_items,
    expires_at: d.expires_at,
  };
}

/** 접두어(mcp__aimbase-data__ 등)를 떼고 화면 조작 도구면 그 동작 */
export function toolAction(name: string): ScreenActionName | null {
  const parts = name.split("__");
  return TOOL_ACTIONS[parts[parts.length - 1]] ?? null;
}

/** 결과 API 본문(T3-2 화면 조작 결과) */
export function resultBody(outcome: ScreenOutcome): Record<string, unknown> {
  switch (outcome.status) {
    case "done":
      return { status: "done", result: outcome.result };
    case "needs_approval":
      return { status: "needs_approval", label: outcome.label };
    case "failed":
      return { status: "failed", error: { code: outcome.code, ...(outcome.message ? { message: outcome.message } : {}) } };
  }
}

function httpStatus(e: unknown): number | null {
  const s = (e as { status?: unknown } | null)?.status;
  return typeof s === "number" ? s : null;
}

function expired(expiresAt: string | undefined, now: number): boolean {
  if (!expiresAt) return false;
  const at = Date.parse(expiresAt);
  return Number.isFinite(at) && now >= at;
}

export class ScreenControl {
  /** 결과의 화면 상태에서 모은 요소 이름. 도구 줄이 번호 대신 이름을 보인다 */
  private readonly labels = new Map<string, string>();
  private lastMoveAt = Number.NEGATIVE_INFINITY;
  private seq = 0;
  /** 지금 도는 응답의 번호. 끝나거나 멈춘 응답의 결과는 보내지 않는다 */
  private live: number | null = null;
  private tagged = false;

  constructor(
    private readonly ctx: WidgetContext,
    private readonly now: () => number = () => Date.now(),
  ) {
    ctx.chat.addRequestFields(() => (ctx.screen.enabled() ? { screen_actions: true } : {}));
    ctx.ui.answer.addToolLabel((name, input) => this.toolLabel(name, input));
    ctx.screen.holdScreenKey(() => ctx.isBusy() || this.now() - this.lastMoveAt < AI_NAV_GRACE_MS);

    ctx.on("answerStart", () => {
      // 위치 안내는 사용자의 다음 질문에서 지운다(BIZ-337)
      ctx.screen.clearHighlight();
      this.live = ++this.seq;
    });
    ctx.on("answerDone", () => {
      this.live = null;
      this.untag();
    });
    ctx.on("streamEvent", (ev) => {
      if (ev.name !== EVENT_SCREEN_ACTION || ev.answer.stopped) return;
      const data = asAction(ev.data);
      if (data) void this.run(data);
    });
    ctx.on("newConversation", () => {
      ctx.screen.clearHighlight();
      this.untag();
    });
    ctx.on("localeChange", () => {
      if (this.tagged) this.tag();
    });
    ctx.on("destroy", () => ctx.screen.clearHighlight());
  }

  private t(): Texts {
    return this.ctx.strings(S);
  }

  private async run(data: ActionData): Promise<void> {
    const mine = this.live;
    if (mine === null || expired(data.expires_at, this.now())) return;
    // 응답 도중 붙이는 앱이 화면 조작을 껐으면 실행하지 않고 바로 알린다. 그냥 두면 AI 가 서버 마감까지 기다린다
    if (!this.ctx.screen.enabled()) {
      await this.send(data.action_id, resultBody({ status: "failed", code: "not_allowed" }));
      return;
    }
    this.tag();
    const moving = MOVING.has(data.action);
    if (moving) this.lastMoveAt = this.now();
    const outcome = await this.ctx.screen.run({
      action: data.action,
      args: data.args,
      approved: data.approved,
      maxItems: data.max_items,
    });
    if (moving) this.lastMoveAt = this.now();
    this.remember(outcome);
    // 응답이 끝났거나 멈췄으면 서버가 이미 기다림을 닫았다(BIZ-333)
    if (this.live !== mine) return;
    await this.send(data.action_id, resultBody(outcome));
  }

  private async send(actionId: string, body: Record<string, unknown>): Promise<void> {
    const path = `/api/v1/chat/screen-actions/${encodeURIComponent(actionId)}`;
    for (let attempt = 0; attempt <= RESULT_RETRIES; attempt++) {
      try {
        await this.ctx.api.request("POST", path, body);
        return;
      } catch (e) {
        const status = httpStatus(e);
        // 서버가 답했으면 다시 보내도 같다. 409 는 마감이 지났거나 이미 받은 결과다
        if (status !== null) {
          if (status !== HTTP_CONFLICT) console.warn("[aimbase-chat] screen action result rejected", status);
          return;
        }
      }
    }
  }

  private remember(outcome: ScreenOutcome): void {
    if (outcome.status !== "done") return;
    const items = (outcome.result as { items?: unknown }).items;
    if (!Array.isArray(items)) return;
    for (const item of items) {
      const { ref, label } = (item ?? {}) as { ref?: unknown; label?: unknown };
      if (typeof ref === "string" && typeof label === "string" && label) this.labels.set(ref, label);
    }
  }

  private toolLabel(name: string, input: Record<string, unknown> | undefined): ToolLabel | null {
    const action = toolAction(name);
    if (!action) return null;
    const t = this.t();
    const ref = typeof input?.ref === "string" ? input.ref : "";
    const target = ref ? (this.labels.get(ref) ?? ref) : "";
    switch (action) {
      case "read":
        return { name: t.read, arg: "", hideOutput: true };
      case "click":
        return { name: t.click, arg: target, hideOutput: true };
      case "type":
        return { name: t.type, arg: target, hideOutput: true };
      case "press":
        return { name: t.press, arg: typeof input?.key === "string" ? input.key : "", hideOutput: true };
      case "highlight":
        return { name: t.highlight, arg: target, hideOutput: true };
    }
  }

  private tag(): void {
    this.tagged = true;
    this.ctx.ui.header.setStatusTag({ text: this.t().running });
  }

  private untag(): void {
    if (!this.tagged) return;
    this.tagged = false;
    this.ctx.ui.header.setStatusTag(null);
  }
}

export const screenControl: WidgetFeature = {
  id: "screen-control",
  install(ctx) {
    new ScreenControl(ctx);
  },
};
