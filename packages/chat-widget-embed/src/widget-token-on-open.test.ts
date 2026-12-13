// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { WidgetHandle, WidgetOptions } from "./types";
import { createWidget } from "./widget";

const BASE = "https://aimbase.example";

let requested: string[];
let tokenFails: boolean;
let handle: WidgetHandle | null;

function fakeFetch(input: RequestInfo | URL, init?: RequestInit): Promise<Response> {
  const url = String(input);
  requested.push(url);
  if (url.includes("/api/v1/chat/widget-settings")) {
    return Promise.resolve(
      Response.json({
        success: true,
        data: { models: [], default_model: "auto", thinking_supported: false, feedback_reasons: [], feedback_comment_max_chars: 500, follow_ups_enabled: false },
      }),
    );
  }
  if (url.endsWith("/api/v1/chat/completions") && init?.method === "POST") {
    const body = new ReadableStream<Uint8Array>({
      start(c) {
        c.enqueue(new TextEncoder().encode('event: delta\ndata: {"delta":"ok"}\n\nevent: done\ndata: {}\n\n'));
        c.close();
      },
    });
    return Promise.resolve(new Response(body, { status: 200, headers: { "Content-Type": "text/event-stream" } }));
  }
  return Promise.resolve(Response.json({ success: true, data: [] }));
}

const authResolver = vi.fn(async () => {
  if (tokenFails) throw new Error("token endpoint 503");
  return { token: "a.e30.c", expires_at: Date.now() + 3_600_000, refresh_after: 3_000 };
});

function mount(over: Partial<WidgetOptions> = {}): WidgetHandle {
  handle = createWidget({ baseUrl: BASE, authResolver, display: "bubble", tokenOnOpen: true, ...over });
  return handle;
}

function settingsCalls(): string[] {
  return requested.filter((u) => u.includes("/api/v1/chat/widget-settings"));
}

async function settle(): Promise<void> {
  for (let i = 0; i < 20; i++) await new Promise((r) => setTimeout(r, 0));
}

async function until(cond: () => boolean): Promise<void> {
  for (let i = 0; i < 200 && !cond(); i++) await new Promise((r) => setTimeout(r, 5));
  if (!cond()) throw new Error("timed out");
}

function bubble(): HTMLButtonElement {
  const host = document.querySelector("[data-aimbase-widget]") as HTMLElement;
  return host.shadowRoot!.querySelector(".bubble-btn") as HTMLButtonElement;
}

beforeEach(() => {
  requested = [];
  tokenFails = false;
  handle = null;
  document.body.innerHTML = "";
  authResolver.mockClear();
  vi.stubGlobal("fetch", vi.fn(fakeFetch));
});
afterEach(() => {
  handle?.destroy();
  vi.unstubAllGlobals();
});

describe("TC-CHT-233 위젯이 처음 열 때 받기", () => {
  it("열기 전에는 토큰도 서버 호출도 없고, 단추를 눌러 처음 열 때 한 번 받는다", async () => {
    const h = mount();
    await settle();
    expect(authResolver).not.toHaveBeenCalled();
    expect(requested).toEqual([]);
    expect(h.hasStarted()).toBe(false);
    expect(bubble().hidden).toBe(false);

    bubble().click();
    await until(() => settingsCalls().length === 1);
    expect(authResolver).toHaveBeenCalledTimes(1);
    expect(h.hasStarted()).toBe(true);
    expect(h.isOpen()).toBe(true);
  });

  it("열기 전에 바꾼 연결과 화면 언어는 값만 바꾸고, 처음 열 때 바뀐 연결로 설정을 읽는다", async () => {
    const h = mount({ connectionId: "conn-a" });
    h.update({ connectionId: "conn-b" });
    await settle();
    expect(authResolver).not.toHaveBeenCalled();
    expect(requested).toEqual([]);

    h.open();
    await until(() => settingsCalls().length === 1);
    expect(settingsCalls()[0]).toContain("connection_id=conn-b");
  });

  it("open() 을 거듭 부르거나 닫았다 다시 열어도 받기는 한 번이다", async () => {
    const h = mount();
    h.open();
    h.open();
    await until(() => settingsCalls().length === 1);
    h.close();
    h.open();
    await settle();
    expect(authResolver).toHaveBeenCalledTimes(1);
    expect(settingsCalls()).toHaveLength(1);
  });

  it("처음 열 때 토큰을 받지 못하면 닫았다 다시 열 때 다시 받는다", async () => {
    tokenFails = true;
    const h = mount();
    h.open();
    await until(() => !h.hasStarted());
    const failed = authResolver.mock.calls.length;
    expect(failed).toBeGreaterThan(0);

    tokenFails = false;
    h.close();
    h.open();
    await until(() => settingsCalls().length === 1);
    expect(authResolver.mock.calls.length).toBeGreaterThan(failed);
    expect(h.hasStarted()).toBe(true);
  });

  it("열기 전에 보낸 질문은 그때 받기 시작해 받은 뒤 나간다", async () => {
    const h = mount();
    await h.sendMessage("주문 현황");
    expect(authResolver).toHaveBeenCalled();
    expect(settingsCalls()).toHaveLength(1);
    const completions = requested.filter((u) => u.endsWith("/api/v1/chat/completions"));
    expect(completions).toHaveLength(1);
    expect(requested.indexOf(settingsCalls()[0])).toBeLessThan(requested.indexOf(completions[0]));
  });

  it("붙을 때 열려 있는 옆 칸 위젯은 붙을 때 받는다", async () => {
    const target = document.createElement("div");
    document.body.append(target);
    mount({ display: "panel", target });
    await until(() => settingsCalls().length === 1);
    expect(authResolver).toHaveBeenCalledTimes(1);
  });

  it("tokenOnOpen 이 없으면 지금처럼 붙을 때 받는다", async () => {
    const h = mount({ tokenOnOpen: undefined });
    await until(() => settingsCalls().length === 1);
    expect(authResolver).toHaveBeenCalledTimes(1);
    expect(h.isOpen()).toBe(false);
    expect(h.hasStarted()).toBe(true);
  });
});
