// @vitest-environment jsdom
import { beforeEach, describe, expect, it } from "vitest";
import { BUBBLE_POSITION_STORAGE_KEY } from "../frame/bubble-place";
import { FLOAT_RECT_STORAGE_KEY } from "../frame/window-rect";
import { HostWindow } from "./host-window";

function hostWindow(): HostWindow {
  const el = document.createElement("div");
  document.body.appendChild(el);
  const shadow = el.attachShadow({ mode: "open" });
  return new HostWindow(shadow, "bubble", document.createElement("iframe"), () => {}, { right: 20, bottom: 20 }, false);
}

describe("TC-CHT-211 연결 요소 상자 끌기", () => {
  beforeEach(() => {
    document.body.innerHTML = "";
    localStorage.clear();
  });

  it("상자가 단추면 끌기로 단추 상자가 옮겨지고 손을 떼면 단추 자리만 기억한다", () => {
    const w = hostWindow();
    const vpH = window.innerHeight;
    const vpW = window.innerWidth;
    expect(w.box.style.top).toBe(`${vpH - 76}px`);
    w.drag("start", 1000, 700);
    w.drag("move", 700, 500);
    expect(w.box.style.left).toBe(`${vpW - 76 - 300}px`);
    expect(w.box.style.top).toBe(`${vpH - 76 - 200}px`);
    w.drag("end", 700, 500);
    expect(JSON.parse(localStorage.getItem(BUBBLE_POSITION_STORAGE_KEY)!)).toEqual({ right: 320, bottom: 220 });
    expect(localStorage.getItem(FLOAT_RECT_STORAGE_KEY)).toBeNull();
    w.destroy();
  });

  it("상자가 떠 있는 창이면 지금처럼 창이 옮겨지고 단추 자리는 기억하지 않는다", () => {
    const w = hostWindow();
    w.setState({ open: true, expanded: false, docked: false });
    w.drag("start", 500, 500);
    w.drag("move", 450, 480);
    w.drag("end", 450, 480);
    expect(localStorage.getItem(FLOAT_RECT_STORAGE_KEY)).not.toBeNull();
    expect(localStorage.getItem(BUBBLE_POSITION_STORAGE_KEY)).toBeNull();
    w.destroy();
  });

  it("기억한 단추 자리가 있으면 상자가 그 자리에 뜬다", () => {
    localStorage.setItem(BUBBLE_POSITION_STORAGE_KEY, JSON.stringify({ left: 24, top: 24 }));
    const w = hostWindow();
    expect(w.box.style.left).toBe("24px");
    expect(w.box.style.top).toBe("24px");
    w.destroy();
  });
});
