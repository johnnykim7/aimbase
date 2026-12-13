// @vitest-environment jsdom
import { beforeAll, describe, expect, it } from "vitest";
import { seal, unseal, type FrameMessage } from "../frame/frame-protocol";
import { defineAimbaseChatFrame } from "./element";

const FRAME = "https://aimbase.example";

beforeAll(() => {
  defineAimbaseChatFrame();
});

function mounted(): { el: HTMLElement; posted: FrameMessage[] } {
  document.body.innerHTML = "";
  const el = document.createElement("aimbase-chat-frame");
  el.setAttribute("base-url", FRAME);
  el.setAttribute("token-endpoint", "/api/aimbase/token");
  el.setAttribute("display", "bubble");
  el.setAttribute("token-on-open", "on");
  document.body.append(el);
  const iframe = el.shadowRoot!.querySelector("iframe") as HTMLIFrameElement;
  // jsdom 은 그림자 안 iframe 에 창을 만들지 않는다. 문서에 붙인 다른 iframe 의 창을 전용 페이지 창으로 쓴다
  const stand = document.createElement("iframe");
  document.body.append(stand);
  const frameWin = stand.contentWindow as Window;
  Object.defineProperty(iframe, "contentWindow", { configurable: true, get: () => frameWin });
  const posted: FrameMessage[] = [];
  (frameWin as unknown as { postMessage: (m: unknown) => void }).postMessage = (m: unknown) => {
    const msg = unseal(m);
    if (msg) posted.push(msg);
  };
  window.dispatchEvent(new MessageEvent("message", { data: seal({ type: "ready" }), origin: FRAME, source: frameWin }));
  return { el, posted };
}

describe("TC-CHT-234 처음 열 때 토큰 받기 속성 (연결 요소)", () => {
  it("init 에 token-on-open 을 싣고, 붙은 뒤 바꾼 값은 전용 페이지에 넘기지 않는다", () => {
    const { el, posted } = mounted();
    const init = posted.find((m) => m.type === "init") as { attrs: Record<string, string> } | undefined;
    expect(init?.attrs["token-on-open"]).toBe("on");

    el.setAttribute("token-on-open", "off");
    el.removeAttribute("token-on-open");
    expect(posted.filter((m) => m.type === "attr")).toEqual([]);
  });
});
