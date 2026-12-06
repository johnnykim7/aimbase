// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import { seal, unseal, type FrameMessage } from "../frame/frame-protocol";
import type { FrameBridge } from "../types";

// 위젯 본체 대신 빈 요소를 띄운다. 이 시험은 전용 페이지가 요소에 넘기는 속성과 길만 본다
vi.mock("../web-component", () => ({ defineAimbaseChat: () => {} }));

const APP = "https://app.example";

/** 시험 환경의 window 는 jsdom 창을 감싼 것이다. 전용 페이지의 부모는 jsdom 창 자신이다 */
function jsdomWindow(): Window {
  return (globalThis as unknown as { jsdom: { window: Window } }).jsdom.window;
}

let child: Window;
let toParent: FrameMessage[];
let restore: () => void;

async function start(init: FrameMessage): Promise<HTMLElement & { frameBridge?: FrameBridge }> {
  const { startFramePage } = await import("./main");
  startFramePage(child);
  child.dispatchEvent(new (child as unknown as typeof globalThis).MessageEvent("message", { data: seal(init), origin: APP, source: child.parent }));
  for (let i = 0; i < 100; i++) {
    const chat = child.document.querySelector("aimbase-chat");
    if (chat) return chat as HTMLElement & { frameBridge?: FrameBridge };
    await new Promise((r) => setTimeout(r, 5));
  }
  throw new Error("chat not mounted");
}

function fromParent(m: FrameMessage): void {
  child.dispatchEvent(new (child as unknown as typeof globalThis).MessageEvent("message", { data: seal(m), origin: APP, source: child.parent }));
}

// 읽을 때 이 창에서 한 번 뜨며 문서 본문을 안내로 바꾼다. 시험 iframe 을 붙이기 전에 읽어 둔다
beforeAll(async () => {
  await import("./main");
});

beforeEach(() => {
  document.body.innerHTML = "";
  const iframe = document.createElement("iframe");
  document.body.append(iframe);
  child = iframe.contentWindow as Window;
  toParent = [];
  const parent = jsdomWindow() as unknown as { postMessage: (m: unknown, o: string) => void };
  const saved = parent.postMessage;
  parent.postMessage = (m: unknown) => {
    const msg = unseal(m);
    if (msg) toParent.push(msg);
  };
  restore = () => {
    parent.postMessage = saved;
  };
});
afterEach(() => restore());

describe("TC-CHT-205 iframe 메시지 (전용 페이지)", () => {
  it("init 에 screen 이 있고 속성이 on 이면 화면 조작을 켜고, screen:request 를 보내 screen:reply 로 결과를 받는다", async () => {
    const chat = await start({ type: "init", attrs: { display: "bubble", "screen-actions": "on" }, display: "bubble", screen: true });
    expect(chat.getAttribute("screen-actions")).toBe("on");
    const screen = chat.frameBridge?.screen;
    expect(screen).toBeDefined();

    const pending = screen!.run({ action: "read", args: {}, approved: false, maxItems: 300 });
    const request = toParent.find((m) => m.type === "screen:request") as Extract<FrameMessage, { type: "screen:request" }>;
    expect(request).toMatchObject({ action: "read", maxItems: 300, approved: false });
    fromParent({ type: "screen:reply", id: request.id, result: { status: "done", result: { items: [] } } });
    await expect(pending).resolves.toEqual({ status: "done", result: { items: [] } });

    screen!.clearHighlight();
    expect(toParent.some((m) => m.type === "screen:clear")).toBe(true);
  });

  it("옛 붙이는 쪽 스크립트(init 에 screen 없음)면 속성이 on 이어도 켜지 않는다", async () => {
    const chat = await start({ type: "init", attrs: { display: "bubble", "screen-actions": "on" }, display: "bubble" });
    expect(chat.getAttribute("screen-actions")).toBeNull();
    expect(chat.frameBridge?.screen).toBeUndefined();
    fromParent({ type: "attr", name: "screen-actions", value: "on" });
    expect(chat.getAttribute("screen-actions")).toBeNull();
  });

  it("화면 키 attr 은 위젯 요소 속성으로 넘긴다. 이어 갈지는 위젯 요소가 같은 규칙으로 정한다", async () => {
    const chat = await start({ type: "init", attrs: { display: "bubble", "screen-key": "orders" }, display: "bubble", screen: true });
    fromParent({ type: "attr", name: "screen-key", value: "errors" });
    expect(chat.getAttribute("screen-key")).toBe("errors");
  });
});
