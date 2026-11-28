/**
 * 붙이는 앱이 정하는 말풍선 여백, 주 색, 머리 안내 문구(CR-202, BIZ-306).
 * 화면 요소를 만지지 않아 단위시험으로 본다. 색 글을 맞추는 캔버스는 widget.ts 가 넘긴다.
 */
import { pickText, type Locale, type LocalizedText } from "./i18n";

/** 이 건 전 CSS 고정 자리와 같다 */
export const BUBBLE_DEFAULT_OFFSET_PX = 20;
/** 창 처음 자리의 아래 여백은 말풍선 아래 여백에 이만큼 더한다. 기본 20 + 70 이 이 건 전 자리 90 이다 */
export const BUBBLE_TO_WINDOW_PX = 70;

export interface BubbleOffset {
  right: number;
  bottom: number;
}

/** 0 이상의 수만 받는다. 속성의 빈 글, 음수, 숫자가 아닌 글은 기본값이다 */
export function bubbleOffsetPx(raw: unknown): number {
  const n = typeof raw === "number" ? raw : typeof raw === "string" && raw.trim() !== "" ? Number(raw) : NaN;
  return Number.isFinite(n) && n >= 0 ? n : BUBBLE_DEFAULT_OFFSET_PX;
}

export function bubbleOffset(raw?: { right?: unknown; bottom?: unknown }): BubbleOffset {
  return { right: bubbleOffsetPx(raw?.right), bottom: bubbleOffsetPx(raw?.bottom) };
}

/** 기억한 자리가 없을 때 창을 여는 오른쪽, 아래 여백 */
export function floatingAnchor(offset: BubbleOffset): BubbleOffset {
  return { right: offset.right, bottom: offset.bottom + BUBBLE_TO_WINDOW_PX };
}

export type Rgb = [number, number, number];

/** 캔버스의 fillStyle 만 쓴다 */
export interface ColorProbe {
  fillStyle: unknown;
}

/**
 * 색이 아니면 캔버스가 앞 값을 그대로 두므로 서로 다른 두 값에서 시작해 같은 결과가 나올 때만 색으로 본다.
 * CSS 에는 붙이는 앱 글이 아니라 캔버스가 맞춘 글(#rrggbb, rgba(...))만 넣어 다른 규칙이 끼어들지 못한다.
 */
export function normalizeCssColor(color: string, probe: ColorProbe): string | null {
  const results = ["#000000", "#ffffff"].map((start) => {
    probe.fillStyle = start;
    probe.fillStyle = color;
    return String(probe.fillStyle);
  });
  return results[0] === results[1] ? results[0] : null;
}

/** 맞춘 색 글을 rgb 로. 그 밖의 글이면 null */
export function parseRgb(normalized: string): Rgb | null {
  const hex = /^#([0-9a-f]{2})([0-9a-f]{2})([0-9a-f]{2})$/i.exec(normalized);
  if (hex) return [parseInt(hex[1], 16), parseInt(hex[2], 16), parseInt(hex[3], 16)];
  const fn = /^rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*(?:,\s*[\d.]+\s*)?\)$/i.exec(normalized);
  if (fn) return [Number(fn[1]), Number(fn[2]), Number(fn[3])];
  return null;
}

/** WCAG 상대 휘도 */
function luminance([r, g, b]: Rgb): number {
  const lin = (c: number) => {
    const s = c / 255;
    return s <= 0.03928 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4;
  };
  return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b);
}

/** 주 색 위의 글자색. 흰색과 검은색 중 대비가 큰 쪽 */
export function onPrimaryColor(rgb: Rgb): string {
  const l = luminance(rgb);
  return 1.05 / (l + 0.05) >= (l + 0.05) / 0.05 ? "#ffffff" : "#000000";
}

const PRIMARY_VARS = ["--aimbase-primary", "--aimbase-primary-hover", "--aimbase-on-primary"] as const;

/**
 * 주 색을 쓰는 CSS 변수. 어두운 테마에도 같은 색이다. theme.cssVars 에 있는 변수는 붙이는 앱 값이 이기도록 뺀다.
 * 마우스를 올린 색은 color-mix 를 아는 브라우저에서만 조금 어둡게 하고, 모르는 브라우저는 같은 색이다.
 */
export function primaryColorCss(color: string, cssVars?: Record<string, string>): string {
  const rgb = parseRgb(color);
  if (!rgb) return "";
  const values: Record<(typeof PRIMARY_VARS)[number], string> = {
    "--aimbase-primary": color,
    "--aimbase-primary-hover": color,
    "--aimbase-on-primary": onPrimaryColor(rgb),
  };
  const keys = PRIMARY_VARS.filter((k) => !(cssVars && k in cssVars));
  if (!keys.length) return "";
  const sel = ':host, :host([data-theme="dark"])';
  let css = `${sel} { ${keys.map((k) => `${k}: ${values[k]};`).join(" ")} }`;
  if (keys.includes("--aimbase-primary-hover")) {
    css += ` @supports (color: color-mix(in srgb, red 50%, black)) { ${sel} { --aimbase-primary-hover: color-mix(in srgb, ${color} 85%, black); } }`;
  }
  return css;
}

/** 붙이는 앱 글이 기능 틀 안내(함께 보는 대화, CR-194)보다 먼저다. 빈 글은 없는 것이다 */
export function headerNoticeText(
  own: LocalizedText | undefined,
  locale: Locale,
  feature: () => string | undefined,
): string | undefined {
  const text = pickText(own, locale);
  if (text && text.trim()) return text;
  return feature() || undefined;
}
