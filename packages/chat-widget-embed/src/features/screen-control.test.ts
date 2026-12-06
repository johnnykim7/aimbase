import { describe, expect, it, vi } from "vitest";
import type { AnswerView, TitleTagSpec, ToolLabeler, WidgetContext } from "../frame/context";
import type { ScreenOutcome, ScreenRequest } from "../frame/screen-agent";
import { WidgetApiError } from "../widget-api";
import { AI_NAV_GRACE_MS, ScreenControl, resultBody, toolAction } from "./screen-control";

type Handler = (payload: unknown) => void;

interface Setup {
  enabled?: boolean;
  outcome?: ScreenOutcome;
  request?: (method: string, path: string, body: unknown) => Promise<unknown>;
}

function setup(opts: Setup = {}) {
  const handlers = new Map<string, Handler[]>();
  const requestFields: Array<() => Record<string, unknown>> = [];
  const labelers: ToolLabeler[] = [];
  const tags: Array<TitleTagSpec | null> = [];
  let hold: (() => boolean) | null = null;
  let busy = false;
  let now = 1_000_000;
  let enabled = opts.enabled ?? true;
  const run = vi.fn(async (_req: ScreenRequest): Promise<ScreenOutcome> => opts.outcome ?? { status: "done", result: { items: [] } });
  const clearHighlight = vi.fn();
  const request = vi.fn(opts.request ?? (async () => ({ accepted: true })));
  const ctx = {
    strings: (pack: { ko: unknown }) => pack.ko,
    isBusy: () => busy,
    on: (name: string, fn: Handler) => {
      handlers.set(name, [...(handlers.get(name) ?? []), fn]);
      return () => {};
    },
    chat: { addRequestFields: (fn: () => Record<string, unknown>) => void requestFields.push(fn) },
    ui: {
      answer: { addToolLabel: (fn: ToolLabeler) => void labelers.push(fn) },
      header: { setStatusTag: (spec: TitleTagSpec | null) => void tags.push(spec) },
    },
    screen: {
      enabled: () => enabled,
      run,
      clearHighlight,
      holdScreenKey: (fn: (() => boolean) | null) => {
        hold = fn;
      },
    },
    api: { request },
  } as unknown as WidgetContext;
  new ScreenControl(ctx, () => now);

  const emit = (name: string, payload: unknown = undefined) => {
    for (const fn of handlers.get(name) ?? []) fn(payload);
  };
  const answer = (over: Partial<AnswerView> = {}) => ({ stopped: false, ...over }) as AnswerView;
  const action = (over: Record<string, unknown> = {}) => ({
    action_id: "a1",
    action: "click",
    args: { ref: "e1" },
    approved: false,
    max_items: 300,
    expires_at: new Date(now + 15_000).toISOString(),
    ...over,
  });
  const screenAction = (data: unknown, over: Partial<AnswerView> = {}) =>
    emit("streamEvent", { name: "screen_action", data, answer: answer(over), mount: () => true });
  const flush = async () => {
    for (let i = 0; i < 10; i++) await Promise.resolve();
  };
  return {
    emit,
    screenAction,
    action,
    flush,
    run,
    request,
    clearHighlight,
    tags,
    fields: () => Object.assign({}, ...requestFields.map((fn) => fn())),
    label: (name: string, input?: Record<string, unknown>) => labelers[0](name, input),
    hold: () => hold?.() ?? false,
    setBusy: (v: boolean) => {
      busy = v;
    },
    advance: (ms: number) => {
      now += ms;
    },
    setEnabled: (v: boolean) => {
      enabled = v;
    },
  };
}

describe("TC-CHT-204 위젯 기능 켜기와 끝", () => {
  it("화면 조작을 켰으면 요청 칸 screen_actions 가 참이고, 끄면 칸이 없다", () => {
    const s = setup();
    expect(s.fields()).toEqual({ screen_actions: true });
    s.setEnabled(false);
    expect(s.fields()).toEqual({});
  });

  it("screen_action 을 실행하고 결과를 결과 API 로 보낸다. 꼬리표 「화면 조작 중」 은 응답이 끝나면 뗀다", async () => {
    const s = setup({ outcome: { status: "done", result: { url: "/orders", items: [] } } });
    s.emit("answerStart");
    s.screenAction(s.action({ action: "read", args: {} }));
    await s.flush();
    expect(s.run).toHaveBeenCalledWith({ action: "read", args: {}, approved: false, maxItems: 300 });
    expect(s.request).toHaveBeenCalledWith("POST", "/api/v1/chat/screen-actions/a1", {
      status: "done",
      result: { url: "/orders", items: [] },
    });
    expect(s.tags).toEqual([{ text: "화면 조작 중" }]);
    s.emit("answerDone");
    expect(s.tags).toEqual([{ text: "화면 조작 중" }, null]);
  });

  it("IT-42-012 3 결과 보내기가 네트워크 오류면 한 번 다시 보내 성공하고, 두 번 다 실패하면 더 보내지 않는다", async () => {
    let fails = 1;
    const once = setup({
      request: async () => {
        if (fails-- > 0) throw new TypeError("Failed to fetch");
        return { accepted: true };
      },
    });
    once.emit("answerStart");
    once.screenAction(once.action());
    await once.flush();
    expect(once.request).toHaveBeenCalledTimes(2);

    const twice = setup({
      request: async () => {
        throw new TypeError("Failed to fetch");
      },
    });
    twice.emit("answerStart");
    twice.screenAction(twice.action());
    await twice.flush();
    expect(twice.request).toHaveBeenCalledTimes(2);
  });

  it("응답 도중 화면 조작을 끄면 실행하지 않고 not_allowed 를 바로 보낸다", async () => {
    const s = setup();
    s.emit("answerStart");
    s.setEnabled(false);
    s.screenAction(s.action());
    await s.flush();
    expect(s.run).not.toHaveBeenCalled();
    expect(s.request).toHaveBeenCalledWith("POST", "/api/v1/chat/screen-actions/a1", {
      status: "failed",
      error: { code: "not_allowed" },
    });
  });

  it("결과가 409 면 버리고 다시 보내지 않는다", async () => {
    const s = setup({
      request: async () => {
        throw new WidgetApiError(409, "screen_action_closed");
      },
    });
    s.emit("answerStart");
    s.screenAction(s.action());
    await s.flush();
    expect(s.request).toHaveBeenCalledTimes(1);
  });

  it("IT-42-009 4 응답을 중지한 뒤 온 screen_action 은 실행하지 않고 결과도 보내지 않는다", async () => {
    const s = setup();
    s.emit("answerStart");
    s.screenAction(s.action(), { stopped: true });
    s.emit("answerDone");
    s.screenAction(s.action());
    await s.flush();
    expect(s.run).not.toHaveBeenCalled();
    expect(s.request).not.toHaveBeenCalled();
  });

  it("실행하는 동안 응답이 끝나면 결과를 보내지 않는다. 마감이 지난 동작은 실행하지 않는다", async () => {
    let finish: (o: ScreenOutcome) => void = () => {};
    const s = setup();
    s.run.mockImplementationOnce(() => new Promise((r) => (finish = r)));
    s.emit("answerStart");
    s.screenAction(s.action());
    s.emit("answerDone");
    finish({ status: "done", result: { items: [] } });
    await s.flush();
    expect(s.request).not.toHaveBeenCalled();

    s.emit("answerStart");
    s.screenAction(s.action({ expires_at: new Date(1_000_000 - 1).toISOString() }));
    await s.flush();
    expect(s.run).toHaveBeenCalledTimes(1);
  });

  it("다음 질문, 새 대화, 떼기에서 위치 안내를 지운다", () => {
    const s = setup();
    s.emit("answerStart");
    s.emit("newConversation", { previousSessionId: "a", sessionId: "b" });
    s.emit("destroy");
    expect(s.clearHighlight).toHaveBeenCalledTimes(3);
  });

  it("결과 본문은 상태마다 T3-2 모양이다", () => {
    expect(resultBody({ status: "needs_approval", label: "저장" })).toEqual({ status: "needs_approval", label: "저장" });
    expect(resultBody({ status: "failed", code: "not_found" })).toEqual({ status: "failed", error: { code: "not_found" } });
    expect(resultBody({ status: "failed", code: "failed", message: "x" })).toEqual({
      status: "failed",
      error: { code: "failed", message: "x" },
    });
  });
});

describe("TC-CHT-204 도구 줄 이름", () => {
  it("화면 조작 도구는 사람 말로, 요소는 앞서 읽은 이름으로 보이고 성공한 결과 글은 숨긴다", async () => {
    const s = setup({ outcome: { status: "done", result: { items: [{ ref: "e3", role: "button", label: "조회" }] } } });
    s.emit("answerStart");
    s.screenAction(s.action({ action: "read", args: {} }));
    await s.flush();
    expect(s.label("mcp__aimbase-data__screen_read", {})).toEqual({ name: "화면 읽기", arg: "", hideOutput: true });
    expect(s.label("screen_click", { ref: "e3" })).toEqual({ name: "누르기", arg: "조회", hideOutput: true });
    expect(s.label("screen_type", { ref: "e9", text: "a" })).toEqual({ name: "입력", arg: "e9", hideOutput: true });
    expect(s.label("screen_press", { key: "Enter" })).toEqual({ name: "키", arg: "Enter", hideOutput: true });
    expect(s.label("screen_highlight", { ref: "e3" })).toEqual({ name: "위치 안내", arg: "조회", hideOutput: true });
    expect(s.label("web_search", { q: "x" })).toBeNull();
    expect(toolAction("mcp__aimbase-data__screen_click")).toBe("click");
  });
});

describe("TC-CHT-203 화면 키 바뀜", () => {
  it("응답이 도는 동안은 이어 간다", () => {
    const s = setup();
    s.setBusy(true);
    expect(s.hold()).toBe(true);
  });

  it("마지막 누르기 4초 뒤는 이어 가고 6초 뒤는 이어 가지 않는다", async () => {
    const s = setup();
    expect(s.hold()).toBe(false);
    s.emit("answerStart");
    s.screenAction(s.action({ action: "click" }));
    await s.flush();
    s.emit("answerDone");
    s.advance(4_000);
    expect(s.hold()).toBe(true);
    s.advance(AI_NAV_GRACE_MS - 4_000 + 1_000);
    expect(s.hold()).toBe(false);
  });

  it("읽기와 위치 안내는 화면을 옮기지 않으므로 이어 갈 까닭이 되지 않는다", async () => {
    const s = setup();
    s.emit("answerStart");
    s.screenAction(s.action({ action: "read", args: {} }));
    await s.flush();
    s.emit("answerDone");
    expect(s.hold()).toBe(false);
  });
});
