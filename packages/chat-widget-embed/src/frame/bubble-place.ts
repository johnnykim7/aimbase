/**
 * 채팅 단추 자리 계산과 기억(CR-234). 화면 요소를 만지지 않아 단위시험으로 본다.
 * 끌기 처리는 bubble-drag.ts 가, 연결 요소 상자는 frame-host/host-window.ts 가 한다.
 */
import type { BubbleOffset } from "./widget-look";
import { EDGE_GAP_PX, defaultFloatingRect, type Rect, type StorageLike, type Viewport } from "./window-rect";

/** 단추 지름. 위젯 CSS 의 .bubble-btn 과 같다 */
export const BUBBLE_SIZE_PX = 56;
/** 이만큼 넘게 움직여야 끌기다(BIZ-339). 손가락과 펜은 누르는 동안 몇 px 흔들려 3px 이면 눌러도 창이 열리지 않는 일이 잦다 */
export const BUBBLE_DRAG_MOUSE_PX = 3;
export const BUBBLE_DRAG_TOUCH_PX = 8;
/** 단추와 그 옆에서 여는 창 사이 틈(BIZ-341). 단추 56px 와 더한 70px 가 이 건 전 창 아래 여백과 단추 아래 여백의 차이다 */
export const BUBBLE_WINDOW_GAP_PX = 14;

export const BUBBLE_POSITION_STORAGE_KEY = "aimbase-chat:bubble-position";

/** 가로는 왼쪽이나 오른쪽 변, 세로는 위나 아래 변에서 떨어진 거리(BIZ-340) */
export interface BubblePosition {
  x: "left" | "right";
  xPx: number;
  y: "top" | "bottom";
  yPx: number;
}

export function isBubbleDrag(dx: number, dy: number, pointerType: string): boolean {
  const limit = pointerType === "mouse" ? BUBBLE_DRAG_MOUSE_PX : BUBBLE_DRAG_TOUCH_PX;
  return Math.hypot(dx, dy) > limit;
}

/** hi 가 lo 보다 작으면(화면이 단추보다 작을 때) lo 를 준다 */
function clamp(v: number, lo: number, hi: number): number {
  return Math.min(Math.max(v, lo), Math.max(lo, hi));
}

/** 단추 전체를 화면 가장자리 gap 안쪽에 넣는다 */
export function fitBubble(r: Rect, vp: Viewport, gap = EDGE_GAP_PX): Rect {
  return {
    ...r,
    left: clamp(r.left, gap, vp.width - gap - r.width),
    top: clamp(r.top, gap, vp.height - gap - r.height),
  };
}

function placeBubble(p: BubblePosition, vp: Viewport, gap: number): Rect {
  const left = p.x === "left" ? p.xPx : vp.width - p.xPx - BUBBLE_SIZE_PX;
  const top = p.y === "top" ? p.yPx : vp.height - p.yPx - BUBBLE_SIZE_PX;
  return fitBubble({ left, top, width: BUBBLE_SIZE_PX, height: BUBBLE_SIZE_PX }, vp, gap);
}

/**
 * 지금 화면의 단추 자리. 기억한 자리는 가장자리 8px 안으로 맞춘다(BIZ-340).
 * 기억이 없으면 붙이는 앱 여백 그대로다. 이 건 전처럼 8px 보다 작은 여백도 따르고 화면 밖으로만 나가지 않게 한다.
 */
export function bubbleRect(remembered: BubblePosition | null, offset: BubbleOffset, vp: Viewport): Rect {
  if (remembered) return placeBubble(remembered, vp, EDGE_GAP_PX);
  return placeBubble({ x: "right", xPx: offset.right, y: "bottom", yPx: offset.bottom }, vp, 0);
}

export function moveBubble(start: Rect, dx: number, dy: number, vp: Viewport): Rect {
  return fitBubble({ ...start, left: start.left + dx, top: start.top + dy }, vp);
}

function inRightHalf(r: Rect, vp: Viewport): boolean {
  return r.left + r.width / 2 >= vp.width / 2;
}

function inBottomHalf(r: Rect, vp: Viewport): boolean {
  return r.top + r.height / 2 >= vp.height / 2;
}

/** 단추 가운데에서 가까운 가로 변과 세로 변으로 잰다. 브라우저 창 크기가 바뀌어도 그 모서리를 따라간다(BIZ-340) */
export function nearestPosition(r: Rect, vp: Viewport): BubblePosition {
  const right = inRightHalf(r, vp);
  const bottom = inBottomHalf(r, vp);
  return {
    x: right ? "right" : "left",
    xPx: Math.round(right ? vp.width - r.left - r.width : r.left),
    y: bottom ? "bottom" : "top",
    yPx: Math.round(bottom ? vp.height - r.top - r.height : r.top),
  };
}

/**
 * 창 자리를 기억하지 않았을 때 단추 옆에 여는 창(BIZ-341). 화면 안 맞추기는 받는 쪽이 한다(BIZ-286).
 * 단추가 기본 자리면 이 건 전 처음 자리(오른쪽 단추 여백, 아래 단추 여백 더하기 70px)와 같다.
 */
export function windowBesideBubble(b: Rect, vp: Viewport): Rect {
  const { width, height } = defaultFloatingRect(vp);
  return {
    left: inRightHalf(b, vp) ? b.left + b.width - width : b.left,
    top: inBottomHalf(b, vp) ? b.top - BUBBLE_WINDOW_GAP_PX - height : b.top + b.height + BUBBLE_WINDOW_GAP_PX,
    width,
    height,
  };
}

function isDistance(n: unknown): n is number {
  return typeof n === "number" && Number.isFinite(n) && n >= 0;
}

/** 두 변 중 하나만 있어야 한다. 둘 다 있거나 없으면 깨진 값이다 */
function pickSide<S extends string>(o: Record<string, unknown>, a: S, b: S): { side: S; px: number } | null {
  const hasA = Object.prototype.hasOwnProperty.call(o, a);
  const hasB = Object.prototype.hasOwnProperty.call(o, b);
  if (hasA === hasB) return null;
  const side = hasA ? a : b;
  const px = o[side];
  return isDistance(px) ? { side, px } : null;
}

/** 기억한 값이 없거나 깨졌으면 null. 저장소가 막혀 있어도 null(BIZ-340) */
export function readBubblePosition(store: StorageLike | null): BubblePosition | null {
  try {
    const raw = store?.getItem(BUBBLE_POSITION_STORAGE_KEY);
    if (!raw) return null;
    const v: unknown = JSON.parse(raw);
    if (!v || typeof v !== "object" || Array.isArray(v)) return null;
    const x = pickSide(v as Record<string, unknown>, "left", "right");
    const y = pickSide(v as Record<string, unknown>, "top", "bottom");
    if (!x || !y) return null;
    return { x: x.side, xPx: x.px, y: y.side, yPx: y.px };
  } catch {
    return null;
  }
}

export function storeBubblePosition(store: StorageLike | null, p: BubblePosition): void {
  try {
    store?.setItem(BUBBLE_POSITION_STORAGE_KEY, JSON.stringify({ [p.x]: Math.round(p.xPx), [p.y]: Math.round(p.yPx) }));
  } catch {
    // 저장소를 막은 브라우저에서는 이번 화면에서만 유지한다.
  }
}
