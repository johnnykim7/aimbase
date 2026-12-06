// @vitest-environment jsdom
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { seal, unseal, type FrameMessage } from "../frame/frame-protocol";
import { defineAimbaseChatFrame } from "./element";

const FRAME = "https://aimbase.example";
const original = Element.prototype.getBoundingClientRect;

beforeAll(() => {
  Element.prototype.getBoundingClientRect = function () {
    return { left: 10, top: 10, width: 80, height: 24, right: 90, bottom: 34, x: 10, y: 10, toJSON: () => ({}) } as DOMRect;
  };
  defineAimbaseChatFrame();
});
afterAll(() => {
  Element.prototype.getBoundingClientRect = original;
});

let el: HTMLElement;
let frameWin: Window;
let posted: FrameMessage[];

function deliver(m: FrameMessage, origin = FRAME, source: unknown = frameWin): void {
  window.dispatchEvent(new MessageEvent("message", { data: seal(m), origin, source: source as Window }));
}

async function reply(id: string): Promise<FrameMessage | undefined> {
  for (let i = 0; i < 100; i++) {
    const found = posted.find((m) => m.type === "screen:reply" && m.id === id);
    if (found) return found;
    await new Promise((r) => setTimeout(r, 5));
  }
  return undefined;
}

beforeEach(() => {
  document.body.innerHTML = "<main><button>조회</button></main>";
  el = document.createElement("aimbase-chat-frame");
  el.setAttribute("base-url", FRAME);
  el.setAttribute("token-endpoint", "/api/aimbase/token");
  el.setAttribute("screen-actions", "on");
  document.body.append(el);
  const iframe = el.shadowRoot!.querySelector("iframe") as HTMLIFrameElement;
  // jsdom 은 그림자 안 iframe 에 창을 만들지 않는다. 문서에 붙인 다른 iframe 의 창을 전용 페이지 창으로 쓴다
  const stand = document.createElement("iframe");
  document.body.append(stand);
  frameWin = stand.contentWindow as Window;
  Object.defineProperty(iframe, "contentWindow", { configurable: true, get: () => frameWin });
  posted = [];
  (frameWin as unknown as { postMessage: (m: unknown) => void }).postMessage = (m: unknown) => {
    const msg = unseal(m);
    if (msg) posted.push(msg);
  };
  deliver({ type: "ready" });
});

describe("TC-CHT-205 iframe 메시지 (붙이는 쪽 스크립트)", () => {
  it("init 에 화면 조작을 받을 수 있다는 표시를 싣는다", () => {
    const init = posted.find((m) => m.type === "init");
    expect(init).toMatchObject({ type: "init", screen: true });
    expect((init as { attrs: Record<string, string> }).attrs["screen-actions"]).toBe("on");
  });

  it("screen:request 를 이 화면에서 실행해 screen:reply 로 결과를 준다. 채팅창 상자는 읽지 않는다", async () => {
    deliver({ type: "screen:request", id: "r1", action: "read", args: {}, approved: false, maxItems: 50 });
    const m = await reply("r1");
    expect(m).toMatchObject({ type: "screen:reply", id: "r1", result: { status: "done" } });
    const items = (m as unknown as { result: { result: { items: Array<{ label: string }> } } }).result.result.items.map((i) => i.label);
    expect(items).toEqual(["조회"]);
  });

  it("요청을 받기 전에 속성을 끈 화면에서는 실행하지 않고 not_allowed 로 답한다", async () => {
    el.setAttribute("screen-actions", "off");
    deliver({ type: "screen:request", id: "r2", action: "read", args: {}, approved: false, maxItems: 50 });
    expect(await reply("r2")).toEqual({ type: "screen:reply", id: "r2", result: { status: "failed", code: "not_allowed" } });
  });

  it("다른 출처의 screen:request 는 버린다", async () => {
    deliver({ type: "screen:request", id: "r3", action: "read", args: {}, approved: false, maxItems: 50 }, "https://evil.example");
    expect(await reply("r3")).toBeUndefined();
  });
});
