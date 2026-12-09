import { describe, expect, it } from "vitest";
import { dragFloating, hostBox, type HostLayout } from "./host-window";

const VP = { width: 1280, height: 800 };
const closed = { open: false, expanded: false, docked: false };
const opened = { open: true, expanded: false, docked: false };

function layout(over: Partial<HostLayout>): HostLayout {
  return { display: "bubble", state: opened, viewport: VP, floating: null, sideWidth: null, ...over };
}

describe("TC-CHT-173 display 와 상태별 상자", () => {
  it("bubble 닫힘은 56 x 56, 아래 20, 오른쪽 20", () => {
    expect(hostBox(layout({ state: closed }))).toEqual({
      kind: "bubble",
      rect: { left: 1280 - 20 - 56, top: 800 - 20 - 56, width: 56, height: 56 },
    });
  });

  it("bubble 열림은 기억이 없으면 400 x 600, 아래 90, 오른쪽 20", () => {
    expect(hostBox(layout({}))).toEqual({
      kind: "floating",
      rect: { left: 1280 - 20 - 400, top: 800 - 90 - 600, width: 400, height: 600 },
    });
  });

  it("bubble 열림은 기억한 자리를 화면 안에 맞춘다", () => {
    const box = hostBox(layout({ floating: { left: 1200, top: -50, width: 500, height: 700 } }));
    expect(box).toEqual({ kind: "floating", rect: { left: 1280 - 8 - 500, top: 8, width: 500, height: 700 } });
  });

  it("크게 보기는 CSS 가 가장자리 28 안쪽을 채운다", () => {
    expect(hostBox(layout({ state: { ...opened, expanded: true } }))).toEqual({ kind: "expanded" });
    expect(hostBox(layout({ display: "panel", state: { ...opened, expanded: true } }))).toEqual({ kind: "expanded" });
  });

  it("왼쪽 칸을 붙이면 폭 640, 오른쪽 변은 그대로", () => {
    expect(hostBox(layout({ state: { ...opened, docked: true } }))).toEqual({
      kind: "floating",
      rect: { left: 1280 - 20 - 640, top: 110, width: 640, height: 600 },
    });
  });

  it("panel 은 오른쪽 세로 전체 폭 420, 기억한 폭이 있으면 그 폭", () => {
    expect(hostBox(layout({ display: "panel" }))).toEqual({ kind: "side", width: 420 });
    expect(hostBox(layout({ display: "panel", sideWidth: 600 }))).toEqual({ kind: "side", width: 600 });
  });

  it("inline 은 요소 크기, 닫히면 숨김", () => {
    expect(hostBox(layout({ display: "inline" }))).toEqual({ kind: "inline" });
    expect(hostBox(layout({ display: "inline", state: closed }))).toEqual({ kind: "hidden" });
    expect(hostBox(layout({ display: "panel", state: closed }))).toEqual({ kind: "hidden" });
  });
});

describe("TC-CHT-174 화면 좌표 끌기", () => {
  const start = { left: 860, top: 110, width: 400, height: 600 };

  it("(1000, 500) 에서 (1010, 520) 으로 끌면 오른쪽 10, 아래 20 옮겨진다", () => {
    expect(dragFloating(start, { x: 1000, y: 500 }, { x: 1010, y: 520 }, VP, false)).toEqual({
      ...start,
      left: 870,
      top: 130,
    });
  });

  it("화면 밖까지 끌어도 가장자리 8px 에서 멈춘다", () => {
    expect(dragFloating(start, { x: 1000, y: 500 }, { x: 3000, y: -2000 }, VP, false)).toEqual({
      ...start,
      left: 1280 - 8 - 400,
      top: 8,
    });
  });
});

describe("TC-CHT-184 iframe 상자 말풍선 여백과 숨김", () => {
  const offset = { right: 40, bottom: 100 };

  it("여백을 주면 닫힌 말풍선 상자는 그 여백 자리, 처음 창은 오른쪽 40 아래 170", () => {
    expect(hostBox(layout({ state: closed, bubbleOffset: offset }))).toEqual({
      kind: "bubble",
      rect: { left: 1280 - 40 - 56, top: 800 - 100 - 56, width: 56, height: 56 },
    });
    expect(hostBox(layout({ bubbleOffset: offset }))).toEqual({
      kind: "floating",
      rect: { left: 1280 - 40 - 400, top: 800 - 170 - 600, width: 400, height: 600 },
    });
  });

  it("기억한 자리가 있으면 여백보다 기억이 먼저다", () => {
    const remembered = { left: 100, top: 100, width: 420, height: 500 };
    expect(hostBox(layout({ bubbleOffset: offset, floating: remembered }))).toEqual({ kind: "floating", rect: remembered });
  });

  it("말풍선을 숨기면 닫혀 있을 때 상자가 없고 열면 떠 있는 창이다", () => {
    expect(hostBox(layout({ state: closed, bubbleHidden: true }))).toEqual({ kind: "hidden" });
    expect(hostBox(layout({ bubbleHidden: true })).kind).toBe("floating");
  });

  it("panel 과 inline 은 여백과 숨김을 쓰지 않는다", () => {
    expect(hostBox(layout({ display: "panel", bubbleOffset: offset, bubbleHidden: true }))).toEqual({ kind: "side", width: 420 });
    expect(hostBox(layout({ display: "inline", bubbleOffset: offset, bubbleHidden: true }))).toEqual({ kind: "inline" });
  });
});

describe("TC-CHT-207 iframe 상자 단추 자리와 창 처음 자리", () => {
  const leftTop = { x: "left", xPx: 24, y: "top", yPx: 24 } as const;

  it("옮긴 단추 자리가 있으면 닫힌 상자는 그 자리, 처음 창은 단추 아래 14px 에서 왼쪽 변을 맞춘다", () => {
    expect(hostBox(layout({ state: closed, bubblePosition: leftTop }))).toEqual({
      kind: "bubble",
      rect: { left: 24, top: 24, width: 56, height: 56 },
    });
    expect(hostBox(layout({ bubblePosition: leftTop }))).toEqual({
      kind: "floating",
      rect: { left: 24, top: 94, width: 400, height: 600 },
    });
  });

  it("옮긴 단추 자리가 말풍선 여백보다 먼저이고, 기억한 창 자리는 단추보다 먼저다", () => {
    expect(hostBox(layout({ state: closed, bubbleOffset: { right: 40, bottom: 100 }, bubblePosition: leftTop })).kind).toBe("bubble");
    expect(hostBox(layout({ state: closed, bubbleOffset: { right: 40, bottom: 100 }, bubblePosition: leftTop }))).toMatchObject({
      rect: { left: 24, top: 24 },
    });
    const remembered = { left: 300, top: 200, width: 420, height: 500 };
    expect(hostBox(layout({ bubblePosition: leftTop, floating: remembered }))).toEqual({ kind: "floating", rect: remembered });
  });
});
