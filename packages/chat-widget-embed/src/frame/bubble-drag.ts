import {
  bubbleRect,
  isBubbleDrag,
  moveBubble,
  nearestPosition,
  readBubblePosition,
  storeBubblePosition,
  type BubblePosition,
} from "./bubble-place";
import type { BubbleOffset } from "./widget-look";
import { browserStorage, viewport } from "./window-drag";
import type { Rect, Viewport } from "./window-rect";

export interface BubbleDragHandlers {
  canStart(): boolean;
  /** 끌기로 판단한 때. down 은 처음 누른 포인터다 */
  start(down: PointerEvent): void;
  /** dx, dy 는 처음 누른 곳에서 창 안 좌표 차이다 */
  move(ev: PointerEvent, dx: number, dy: number): void;
  end(ev: PointerEvent): void;
}

/**
 * 채팅 단추 끌기(CR-234, BIZ-339). 누른 단추에 포인터를 붙잡아 손을 뗄 때까지 따라간다.
 * 조금 움직이고 뗀 것은 누름이라 단추의 누름 처리가 창을 연다. 끌고 뗀 뒤 브라우저가 보내는 누름은
 * takeDragClick 으로 걸러 창을 열지 않는다. 손가락은 끈 뒤 누름이 오지 않을 수 있어 다음 누름에서 표시를 지운다.
 */
export class BubbleDrag {
  private active = false;
  private dragged = false;
  private readonly onDown = (e: PointerEvent) => this.begin(e);

  constructor(
    private readonly button: HTMLElement,
    private readonly on: BubbleDragHandlers,
  ) {
    button.addEventListener("pointerdown", this.onDown);
  }

  destroy(): void {
    this.button.removeEventListener("pointerdown", this.onDown);
  }

  /** 끈 뒤에 온 누름이면 한 번 참이다. 키보드로 누른 것(detail 0)은 늘 거짓이다 */
  takeDragClick(e: MouseEvent): boolean {
    if (!this.dragged || e.detail === 0) return false;
    this.dragged = false;
    return true;
  }

  private begin(e: PointerEvent): void {
    if (this.active || !e.isPrimary || !this.on.canStart()) return;
    if (e.pointerType === "mouse" && e.button !== 0) return;
    this.dragged = false;
    e.preventDefault();
    const button = this.button;
    const id = e.pointerId;
    const x0 = e.clientX;
    const y0 = e.clientY;
    let started = false;
    this.active = true;
    try {
      button.setPointerCapture(id);
    } catch {
      // 붙잡지 못하는 브라우저는 포인터가 단추 위에 있는 동안만 따라간다.
    }
    const onMove = (ev: PointerEvent) => {
      if (ev.pointerId !== id) return;
      const dx = ev.clientX - x0;
      const dy = ev.clientY - y0;
      if (!started) {
        if (!isBubbleDrag(dx, dy, e.pointerType)) return;
        started = true;
        this.on.start(e);
      }
      this.on.move(ev, dx, dy);
    };
    const end = (ev: PointerEvent) => {
      if (ev.pointerId !== id) return;
      button.removeEventListener("pointermove", onMove);
      button.removeEventListener("pointerup", end);
      button.removeEventListener("pointercancel", end);
      button.removeEventListener("lostpointercapture", end);
      try {
        button.releasePointerCapture(id);
      } catch {
        // 이미 풀렸다.
      }
      this.active = false;
      if (!started) return;
      this.dragged = true;
      this.on.end(ev);
    };
    button.addEventListener("pointermove", onMove);
    button.addEventListener("pointerup", end);
    button.addEventListener("pointercancel", end);
    button.addEventListener("lostpointercapture", end);
  }
}

/**
 * 위젯을 바로 붙인 화면의 단추 자리(CR-234, BIZ-340). 단추를 직접 옮기고 손을 떼면 기억한다.
 * 브라우저 창 크기가 바뀌면 기억한 모서리를 따라 다시 맞춘다. 맞춘 자리는 저장하지 않는다.
 */
export class BubbleMover {
  private readonly store = browserStorage();
  private remembered: BubblePosition | null;
  private shown: Rect;
  private start: Rect | null = null;
  private readonly drag: BubbleDrag;
  private readonly onViewport = () => {
    if (!this.start) this.apply();
  };

  constructor(
    private readonly root: HTMLElement,
    private readonly button: HTMLElement,
    private readonly offset: BubbleOffset,
  ) {
    this.remembered = readBubblePosition(this.store);
    this.shown = this.rect();
    this.drag = new BubbleDrag(button, {
      canStart: () => !button.hidden,
      start: () => {
        this.start = this.shown;
        root.classList.add("bubble-dragging");
      },
      move: (_ev, dx, dy) => {
        if (this.start) this.show(moveBubble(this.start, dx, dy, viewport()));
      },
      end: () => {
        this.start = null;
        root.classList.remove("bubble-dragging");
        this.remembered = nearestPosition(this.shown, viewport());
        storeBubblePosition(this.store, this.remembered);
        this.apply();
      },
    });
    window.addEventListener("resize", this.onViewport);
    this.apply();
  }

  /** 지금 화면의 단추 자리. 창 자리를 기억하지 않았을 때 창을 이 옆에 연다(BIZ-341) */
  rect(vp: Viewport = viewport()): Rect {
    return bubbleRect(this.remembered, this.offset, vp);
  }

  takeDragClick(e: MouseEvent): boolean {
    return this.drag.takeDragClick(e);
  }

  destroy(): void {
    window.removeEventListener("resize", this.onViewport);
    this.drag.destroy();
    this.root.classList.remove("bubble-dragging");
  }

  private apply(): void {
    this.show(this.rect());
  }

  private show(r: Rect): void {
    this.shown = r;
    const s = this.button.style;
    s.left = `${r.left}px`;
    s.top = `${r.top}px`;
    s.right = "auto";
    s.bottom = "auto";
  }
}
