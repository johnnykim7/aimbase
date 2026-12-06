// @vitest-environment jsdom
import { describe, expect, it } from "vitest";
import type { WidgetContext } from "../frame/context";
import { approval } from "./approval";

type Handler = (payload: unknown) => void;

function setup() {
  const handlers = new Map<string, Handler[]>();
  const ctx = {
    strings: (pack: { ko: unknown }) => pack.ko,
    allowApproval: () => true,
    on: (name: string, fn: Handler) => {
      handlers.set(name, [...(handlers.get(name) ?? []), fn]);
      return () => {};
    },
    api: { request: async () => ({}), hasScope: () => false },
    ui: { toast: () => {} },
  } as unknown as WidgetContext;
  approval.install(ctx);
  const mounted: HTMLElement[] = [];
  const required = (data: Record<string, unknown>) => {
    for (const fn of handlers.get("streamEvent") ?? []) {
      fn({ name: "approval_required", data, answer: {}, mount: (el: HTMLElement) => mounted.push(el) > 0 });
    }
  };
  return { required, mounted };
}

describe("TC-CHT-204 화면 누르기 승인 카드", () => {
  it("tool_name 이 screen_click 이면 작업은 「화면 누르기」, 줄은 누를 곳과 이유다", () => {
    const s = setup();
    s.required({
      approval_id: "ap-1",
      tool_name: "screen_click",
      input: { label: "저장", reason: "입력한 배송 메모를 저장합니다" },
      expires_at: new Date(Date.now() + 60_000).toISOString(),
      timeout_seconds: 60,
    });
    expect(s.mounted).toHaveLength(1);
    const card = s.mounted[0];
    expect(card.querySelector(".apv-name")?.textContent).toBe("화면 누르기");
    expect(card.querySelector(".apv-desc")).toBeNull();
    const lines = Array.from(card.querySelectorAll(".apv-line")).map((l) => l.textContent);
    expect(lines).toEqual(["누를 곳: 저장", "이유: 입력한 배송 메모를 저장합니다"]);
  });

  it("다른 도구의 카드는 지금 그대로다", () => {
    const s = setup();
    s.required({
      approval_id: "ap-2",
      tool_name: "send_mail",
      description: "메일을 보냅니다",
      input: { to: "a@example.com" },
      timeout_seconds: 60,
    });
    const card = s.mounted[0];
    expect(card.querySelector(".apv-name")?.textContent).toBe("send_mail");
    expect(Array.from(card.querySelectorAll(".apv-line")).map((l) => l.textContent)).toEqual(["to: a@example.com"]);
  });
});
