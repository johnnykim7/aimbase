// @vitest-environment jsdom
import { beforeEach, describe, expect, it } from "vitest";
import { BubbleDrag, BubbleMover } from "./bubble-drag";
import { BUBBLE_POSITION_STORAGE_KEY } from "./bubble-place";
import { bubbleOffset } from "./widget-look";

function pointer(type: string, x: number, y: number, pointerType = "mouse", id = 1): Event {
  const e = new MouseEvent(type, { clientX: x, clientY: y, screenX: x, screenY: y, button: 0, bubbles: true, cancelable: true });
  Object.defineProperties(e, {
    pointerId: { value: id },
    pointerType: { value: pointerType },
    isPrimary: { value: true },
  });
  return e;
}

function press(button: HTMLElement, path: Array<[number, number]>, pointerType = "mouse", last = "pointerup"): void {
  const [x0, y0] = path[0];
  button.dispatchEvent(pointer("pointerdown", x0, y0, pointerType));
  for (const [x, y] of path.slice(1)) button.dispatchEvent(pointer("pointermove", x, y, pointerType));
  const [xn, yn] = path[path.length - 1];
  button.dispatchEvent(pointer(last, xn, yn, pointerType));
}

function click(button: HTMLElement, detail = 1): MouseEvent {
  return new MouseEvent("click", { detail });
}

describe("TC-CHT-206 단추 끌기와 누르기 가르기", () => {
  let button: HTMLButtonElement;
  let moves: number;
  let ends: number;
  let drag: BubbleDrag;

  beforeEach(() => {
    document.body.innerHTML = "";
    button = document.createElement("button");
    document.body.appendChild(button);
    moves = 0;
    ends = 0;
    drag = new BubbleDrag(button, { canStart: () => true, start: () => {}, move: () => moves++, end: () => ends++ });
  });

  it("마우스 2px 은 누른 것이라 누름을 막지 않는다", () => {
    press(button, [[100, 100], [102, 100]]);
    expect(moves).toBe(0);
    expect(drag.takeDragClick(click(button))).toBe(false);
  });

  it("마우스 30px 은 끌기라 뒤에 온 누름 한 번을 막는다", () => {
    press(button, [[100, 100], [100, 70]]);
    expect(moves).toBe(1);
    expect(ends).toBe(1);
    expect(drag.takeDragClick(click(button))).toBe(true);
    expect(drag.takeDragClick(click(button))).toBe(false);
  });

  it("손가락 5px 은 누른 것, 손가락 20px 은 끌기다", () => {
    press(button, [[100, 100], [105, 100]], "touch");
    expect(moves).toBe(0);
    press(button, [[100, 100], [120, 100]], "touch");
    expect(moves).toBe(1);
  });

  it("끄는 도중 취소돼도 끝으로 본다", () => {
    press(button, [[100, 100], [100, 50]], "mouse", "pointercancel");
    expect(ends).toBe(1);
  });

  it("손가락으로 끈 뒤 누름이 오지 않았어도 다음 누름은 막지 않는다. 키보드 누름은 막지 않는다", () => {
    press(button, [[100, 100], [100, 50]], "touch");
    expect(drag.takeDragClick(click(button, 0))).toBe(false);
    press(button, [[100, 100], [101, 100]], "touch");
    expect(drag.takeDragClick(click(button))).toBe(false);
  });
});

describe("TC-CHT-206 바로 붙인 위젯 단추 옮기기", () => {
  beforeEach(() => {
    document.body.innerHTML = "";
    localStorage.clear();
  });

  it("끌어 놓으면 단추가 옮겨지고 가까운 모서리 거리로 기억한다", () => {
    const root = document.createElement("div");
    const button = document.createElement("button");
    root.appendChild(button);
    document.body.appendChild(root);
    const mover = new BubbleMover(root, button, bubbleOffset());
    const vp = { width: window.innerWidth, height: window.innerHeight };
    expect(button.style.left).toBe(`${vp.width - 76}px`);
    expect(button.style.top).toBe(`${vp.height - 76}px`);
    press(button, [[500, 500], [500, 300]]);
    expect(button.style.top).toBe(`${vp.height - 76 - 200}px`);
    expect(JSON.parse(localStorage.getItem(BUBBLE_POSITION_STORAGE_KEY)!)).toEqual({ right: 20, bottom: 220 });
    expect(root.classList.contains("bubble-dragging")).toBe(false);
    expect(mover.rect(vp)).toEqual({ left: vp.width - 76, top: vp.height - 276, width: 56, height: 56 });
    mover.destroy();
  });

  it("숨긴 단추는 끌지 않는다", () => {
    const root = document.createElement("div");
    const button = document.createElement("button");
    button.hidden = true;
    root.appendChild(button);
    new BubbleMover(root, button, bubbleOffset());
    press(button, [[500, 500], [500, 300]]);
    expect(localStorage.getItem(BUBBLE_POSITION_STORAGE_KEY)).toBeNull();
  });
});
