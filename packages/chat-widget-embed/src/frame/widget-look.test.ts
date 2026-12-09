import { describe, expect, it } from "vitest";
import {
  bubbleOffset,
  bubbleOffsetPx,
  headerNoticeText,
  normalizeCssColor,
  onPrimaryColor,
  parseRgb,
  primaryColorCss,
  type ColorProbe,
} from "./widget-look";
import { bubbleRect, windowBesideBubble } from "./bubble-place";

/** 브라우저 캔버스처럼 아는 색만 #rrggbb 로 맞추고 모르는 글은 앞 값을 둔다 */
function fakeCanvas(known: Record<string, string>): ColorProbe {
  let value = "#000000";
  return {
    get fillStyle() {
      return value;
    },
    set fillStyle(v: unknown) {
      const s = String(v).toLowerCase();
      if (/^#[0-9a-f]{6}$/.test(s)) value = s;
      else if (s in known) value = known[s];
    },
  };
}

const canvas = fakeCanvas({ "#0b5": "#00bb55", red: "#ff0000" });

describe("TC-CHT-179 위젯 속성 읽기", () => {
  it("여백은 0 이상의 수만 받고 빈 값, 음수, 숫자가 아니면 20px", () => {
    expect(["0", "32", "", "-5", "abc", null].map(bubbleOffsetPx)).toEqual([0, 32, 20, 20, 20, 20]);
    expect(bubbleOffset({ right: 40, bottom: Number.NaN })).toEqual({ right: 40, bottom: 20 });
    expect(bubbleOffset()).toEqual({ right: 20, bottom: 20 });
  });

  it("창 처음 자리는 오른쪽은 말풍선 여백, 아래는 말풍선 여백 + 70px", () => {
    const vp = { width: 1280, height: 800 };
    const at = (o: { right: number; bottom: number }) => windowBesideBubble(bubbleRect(null, o, vp), vp);
    expect(at(bubbleOffset())).toMatchObject({ left: 1280 - 20 - 400, top: 800 - 90 - 600 });
    expect(at({ right: 40, bottom: 100 })).toMatchObject({ left: 1280 - 40 - 400, top: 800 - 170 - 600 });
  });

  it("주 색은 캔버스가 맞춘 색만 받고 색이 아니면 null", () => {
    expect(normalizeCssColor("#0b5", canvas)).toBe("#00bb55");
    expect(normalizeCssColor("red", canvas)).toBe("#ff0000");
    expect(normalizeCssColor("nocolor", canvas)).toBeNull();
    expect(normalizeCssColor("red; } * { display: none", canvas)).toBeNull();
  });

  it("주 색 위 글자는 대비가 큰 흰색이나 검은색이다", () => {
    expect(onPrimaryColor(parseRgb("#1d4ed8")!)).toBe("#ffffff");
    expect(onPrimaryColor(parseRgb("#00bb55")!)).toBe("#000000");
    expect(onPrimaryColor(parseRgb("#fde047")!)).toBe("#000000");
    expect(parseRgb("rgba(29, 78, 216, 0.5)")).toEqual([29, 78, 216]);
    expect(parseRgb("color(display-p3 1 0 0)")).toBeNull();
  });

  it("주 색 변수는 밝은 테마와 어두운 테마 모두에 두고 theme.cssVars 에 있는 변수는 뺀다", () => {
    const css = primaryColorCss("#1d4ed8");
    expect(css).toContain(':host, :host([data-theme="dark"]) { --aimbase-primary: #1d4ed8; --aimbase-primary-hover: #1d4ed8; --aimbase-on-primary: #ffffff; }');
    expect(css).toContain("@supports (color: color-mix(in srgb, red 50%, black))");
    expect(css).toContain("--aimbase-primary-hover: color-mix(in srgb, #1d4ed8 85%, black);");

    const kept = primaryColorCss("#1d4ed8", { "--aimbase-primary": "#000" });
    expect(kept).not.toContain("--aimbase-primary: #1d4ed8");
    expect(kept).toContain("--aimbase-on-primary: #ffffff");
    expect(primaryColorCss("#1d4ed8", {
      "--aimbase-primary": "#000", "--aimbase-primary-hover": "#111", "--aimbase-on-primary": "#fff",
    })).toBe("");
  });

  it("머리 안내 문구는 화면 언어 글, 없으면 한국어 글, 빈 글은 없는 것이고 기능 틀 안내보다 먼저다", () => {
    const shared = () => "함께 보는 대화입니다";
    const none = () => undefined;
    expect(headerNoticeText("상담 내용은 기록됩니다", "ko", shared)).toBe("상담 내용은 기록됩니다");
    expect(headerNoticeText({ ko: "가", en: "A" }, "en", none)).toBe("A");
    expect(headerNoticeText({ ko: "가" }, "en", none)).toBe("가");
    expect(headerNoticeText("", "ko", none)).toBeUndefined();
    expect(headerNoticeText("  ", "ko", shared)).toBe("함께 보는 대화입니다");
    expect(headerNoticeText(undefined, "ko", shared)).toBe("함께 보는 대화입니다");
  });
});
