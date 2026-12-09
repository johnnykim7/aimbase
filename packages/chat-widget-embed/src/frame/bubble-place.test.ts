import { describe, expect, it } from "vitest";
import {
  BUBBLE_POSITION_STORAGE_KEY,
  bubbleRect,
  isBubbleDrag,
  moveBubble,
  nearestPosition,
  readBubblePosition,
  storeBubblePosition,
  windowBesideBubble,
} from "./bubble-place";
import { bubbleOffset } from "./widget-look";
import { fitFloating, type StorageLike } from "./window-rect";

const VP = { width: 1280, height: 800 };
const OFFSET = bubbleOffset();
const at = (left: number, top: number) => ({ left, top, width: 56, height: 56 });

function memory(initial?: string): StorageLike & { value: string | null } {
  return {
    value: initial ?? null,
    getItem() {
      return this.value;
    },
    setItem(_k: string, v: string) {
      this.value = v;
    },
  };
}

describe("TC-CHT-206 단추 끌기와 기억", () => {
  it("마우스는 3px, 손가락과 펜은 8px 넘게 움직여야 끌기다", () => {
    expect(isBubbleDrag(3, 0, "mouse")).toBe(false);
    expect(isBubbleDrag(4, 0, "mouse")).toBe(true);
    expect(isBubbleDrag(0, 8, "touch")).toBe(false);
    expect(isBubbleDrag(0, 9, "touch")).toBe(true);
    expect(isBubbleDrag(6, 6, "pen")).toBe(true);
  });

  it("기억이 없으면 말풍선 여백 자리이고, 8px 보다 작은 여백도 그대로 따른다", () => {
    expect(bubbleRect(null, OFFSET, VP)).toEqual(at(1280 - 20 - 56, 800 - 20 - 56));
    expect(bubbleRect(null, { right: 30, bottom: 40 }, VP)).toEqual(at(1280 - 30 - 56, 800 - 40 - 56));
    expect(bubbleRect(null, { right: 0, bottom: 0 }, VP)).toEqual(at(1280 - 56, 800 - 56));
  });

  it("끌어서 화면 밖으로 나가면 가장자리 8px 에서 멈춘다", () => {
    const start = bubbleRect(null, OFFSET, VP);
    expect(moveBubble(start, 500, 500, VP)).toEqual(at(1280 - 8 - 56, 800 - 8 - 56));
    expect(moveBubble(start, -5000, -5000, VP)).toEqual(at(8, 8));
  });

  it("놓은 자리는 가까운 가로 변과 세로 변에서 떨어진 거리로 잰다", () => {
    expect(nearestPosition(at(24, 800 - 20 - 56), VP)).toEqual({ x: "left", xPx: 24, y: "bottom", yPx: 20 });
    expect(nearestPosition(at(1280 - 20 - 56, 100), VP)).toEqual({ x: "right", xPx: 20, y: "top", yPx: 100 });
  });

  it("브라우저 창 크기가 바뀌어도 기억한 모서리를 따라가고, 화면 밖이면 8px 안으로 맞춘다", () => {
    const leftBottom = { x: "left", xPx: 24, y: "bottom", yPx: 20 } as const;
    expect(bubbleRect(leftBottom, OFFSET, { width: 1600, height: 900 })).toEqual(at(24, 900 - 20 - 56));
    const high = { x: "right", xPx: 20, y: "bottom", yPx: 700 } as const;
    expect(bubbleRect(high, OFFSET, { width: 1280, height: 600 })).toEqual(at(1280 - 20 - 56, 8));
    expect(bubbleRect(high, OFFSET, VP)).toEqual(at(1280 - 20 - 56, 800 - 700 - 56));
  });

  it("기억 읽고 쓰기", () => {
    const store = memory();
    storeBubblePosition(store, { x: "left", xPx: 24.4, y: "bottom", yPx: 20 });
    expect(JSON.parse(store.value!)).toEqual({ left: 24, bottom: 20 });
    expect(readBubblePosition(store)).toEqual({ x: "left", xPx: 24, y: "bottom", yPx: 20 });
    expect(readBubblePosition(memory('{"right":0,"top":0}'))).toEqual({ x: "right", xPx: 0, y: "top", yPx: 0 });
  });

  it("깨진 기억은 없는 것이다", () => {
    for (const raw of ["{", "[]", "12", '{"right":-5,"bottom":20}', '{"right":"20","bottom":20}', '{"bottom":20}', '{"left":1,"right":2,"bottom":3}', '{"right":20}']) {
      expect(readBubblePosition(memory(raw))).toBeNull();
    }
    expect(readBubblePosition(null)).toBeNull();
  });

  it("저장소가 예외를 던지면 읽기는 없음, 쓰기는 조용히 넘어간다", () => {
    const broken: StorageLike = {
      getItem() {
        throw new Error("blocked");
      },
      setItem() {
        throw new Error("blocked");
      },
    };
    expect(readBubblePosition(broken)).toBeNull();
    expect(() => storeBubblePosition(broken, { x: "right", xPx: 20, y: "bottom", yPx: 20 })).not.toThrow();
    expect(BUBBLE_POSITION_STORAGE_KEY).toBe("aimbase-chat:bubble-position");
  });
});

describe("TC-CHT-207 창 처음 자리", () => {
  it("단추가 기본 자리면 지금 처음 자리(오른쪽 20, 아래 90)와 같다", () => {
    expect(windowBesideBubble(bubbleRect(null, OFFSET, VP), VP)).toEqual({ left: 1280 - 20 - 400, top: 800 - 90 - 600, width: 400, height: 600 });
  });

  it("단추가 왼쪽 위면 창 왼쪽 변을 단추에 맞추고 단추 아래 14px 에서 연다", () => {
    const r = windowBesideBubble(at(24, 24), VP);
    expect(r).toEqual({ left: 24, top: 24 + 56 + 14, width: 400, height: 600 });
    expect(fitFloating(r, VP)).toEqual(r);
  });

  it("단추가 왼쪽 아래면 창 왼쪽 변을 단추에 맞추고 단추 위 14px 에서 연다", () => {
    expect(windowBesideBubble(at(24, 800 - 20 - 56), VP)).toEqual({ left: 24, top: 800 - 20 - 56 - 14 - 600, width: 400, height: 600 });
  });

  it("휴대폰 폭에서는 화면 안으로 맞춘다", () => {
    const vp = { width: 360, height: 640 };
    expect(fitFloating(windowBesideBubble(bubbleRect(null, OFFSET, vp), vp), vp)).toEqual({ left: 8, top: 640 - 90 - 512, width: 344, height: 512 });
  });
});
