// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { WidgetHandle, WidgetOptions } from "./types";
import { createWidget } from "./widget";

const BASE = "https://aimbase.example";

/** 대화 요청 하나. 끝을 시험이 정한다 */
interface Turn {
  status: number;
  close: () => void;
}

let turns: Turn[];
let nextStatus: number;
let handle: WidgetHandle | null;

function sse(): { body: ReadableStream<Uint8Array>; close: () => void } {
  let ctrl: ReadableStreamDefaultController<Uint8Array> | null = null;
  const body = new ReadableStream<Uint8Array>({
    start(c) {
      ctrl = c;
    },
  });
  const close = () => {
    const enc = new TextEncoder();
    ctrl?.enqueue(enc.encode('event: delta\ndata: {"delta":"ok"}\n\nevent: done\ndata: {}\n\n'));
    ctrl?.close();
  };
  return { body, close };
}

function fakeFetch(input: RequestInfo | URL, init?: RequestInit): Promise<Response> {
  const url = String(input);
  if (url.includes("/api/v1/chat/widget-settings")) {
    return Promise.resolve(
      Response.json({
        success: true,
        data: { models: [], default_model: "auto", thinking_supported: false, feedback_reasons: [], feedback_comment_max_chars: 500, follow_ups_enabled: false },
      }),
    );
  }
  if (url.endsWith("/api/v1/chat/completions") && init?.method === "POST") {
    if (nextStatus !== 200) {
      const status = nextStatus;
      turns.push({ status, close: () => {} });
      return Promise.resolve(new Response(JSON.stringify({ error: "forbidden" }), { status }));
    }
    const s = sse();
    turns.push({ status: 200, close: s.close });
    return Promise.resolve(new Response(s.body, { status: 200, headers: { "Content-Type": "text/event-stream" } }));
  }
  return Promise.resolve(Response.json({ success: true, data: [] }));
}

const authResolver = vi.fn(async () => ({ token: "a.b.c", expires_at: Date.now() + 3_600_000, refresh_after: 3_000 }));

function mount(over: Partial<WidgetOptions> = {}): { handle: WidgetHandle; target: HTMLElement; newConversations: unknown[] } {
  const target = document.createElement("div");
  document.body.append(target);
  const newConversations: unknown[] = [];
  handle = createWidget({
    baseUrl: BASE,
    authResolver,
    display: "inline",
    target,
    screenKey: "orders",
    screenActions: true,
    on: { onNewConversation: (ev) => newConversations.push(ev) },
    ...over,
  });
  return { handle, target, newConversations };
}

function shadowText(target: HTMLElement): string {
  const host = target.querySelector("[data-aimbase-widget]") as HTMLElement;
  return host.shadowRoot?.textContent ?? "";
}

async function until(cond: () => boolean): Promise<void> {
  for (let i = 0; i < 200 && !cond(); i++) await new Promise((r) => setTimeout(r, 5));
  if (!cond()) throw new Error("timed out");
}

beforeEach(() => {
  turns = [];
  nextStatus = 200;
  handle = null;
  document.body.innerHTML = "";
  authResolver.mockClear();
  vi.stubGlobal("fetch", vi.fn(fakeFetch));
});
afterEach(() => {
  handle?.destroy();
  vi.unstubAllGlobals();
});

describe("TC-CHT-203 화면 키 바뀜", () => {
  it("화면 조작 턴이 도는 동안 바뀐 화면 키는 다시 띄우지 않고 지금 대화를 이어 간다", async () => {
    const { handle, newConversations } = mount();
    expect(handle.keepScreenKey("errors")).toBe(false);
    const sent = handle.sendMessage("주문 조회해 주세요");
    await until(() => turns.length === 1);
    expect(handle.keepScreenKey("errors")).toBe(true);
    turns[0].close();
    await sent;
    expect(newConversations).toEqual([]);
  });

  it("화면 조작을 끈 위젯은 응답 중이어도 이어 가지 않는다(CR-194 그대로 다시 뜬다)", async () => {
    const { handle } = mount({ screenActions: false });
    const sent = handle.sendMessage("주문 조회해 주세요");
    await until(() => turns.length === 1);
    expect(handle.keepScreenKey("errors")).toBe(false);
    turns[0].close();
    await sent;
  });

  it("이어 간 뒤 그 대화의 질문이 403 이면 그 화면의 토큰과 새 대화로 다시 뜨고 안내 줄을 남긴다", async () => {
    const { handle, target, newConversations } = mount();
    const first = handle.sendMessage("주문 조회해 주세요");
    await until(() => turns.length === 1);
    expect(handle.keepScreenKey("errors")).toBe(true);
    turns[0].close();
    await first;
    const tokenCalls = authResolver.mock.calls.length;

    nextStatus = 403;
    await handle.sendMessage("이어서 취소해 주세요");
    expect(newConversations).toHaveLength(1);
    expect(shadowText(target)).toContain("화면이 바뀌어 새 대화를 시작했습니다");
    expect(shadowText(target)).not.toContain("이어서 취소해 주세요");

    nextStatus = 200;
    const third = handle.sendMessage("다시 물어봅니다");
    await until(() => turns.length === 3);
    expect(authResolver.mock.calls.length).toBe(tokenCalls + 1);
    turns[2].close();
    await third;
  });

  it("이어 가지 않은 대화의 403 은 지금처럼 오류로 남는다", async () => {
    const { handle, target, newConversations } = mount();
    nextStatus = 403;
    await handle.sendMessage("주문 조회해 주세요");
    expect(newConversations).toEqual([]);
    expect(shadowText(target)).not.toContain("화면이 바뀌어 새 대화를 시작했습니다");
  });
});
