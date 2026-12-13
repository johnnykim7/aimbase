import { afterAll, beforeAll, describe, expect, it, vi } from "vitest";
import type { WidgetOptions } from "./types";

const created: WidgetOptions[] = [];
const updates: unknown[] = [];
/** 위젯이 화면 키 바뀜에 대화를 이어 간다고 답할지(CR-230) */
let keep = false;
/** 위젯이 토큰 받기를 시작했다고 답할지(CR-246) */
let started = false;
vi.mock("./widget", () => ({
  createWidget: (options: WidgetOptions) => {
    created.push(options);
    return {
      destroy() {},
      open() {},
      close() {},
      isOpen: () => false,
      update: (patch: unknown) => void updates.push(patch),
      keepScreenKey: () => keep,
      hasStarted: () => started,
      subscribeWorkflow: () => () => {},
    };
  },
}));

/**
 * 요소 등록(upgrade)을 흉내 낸다. 등록 전 요소는 화면이 넣은 값을 제 프로퍼티로 들고 있고, 등록되면 그 객체 위에서
 * 클래스 필드와 생성자가 돈다. HTMLElement 생성자가 그 객체를 돌려주면 같은 순서가 된다.
 */
let upgrading: FakeElement | null = null;
class FakeElement {
  attrs = new Map<string, string>();
  constructor() {
    const target = upgrading;
    upgrading = null;
    if (target) {
      Object.setPrototypeOf(target, new.target.prototype);
      return target;
    }
  }
  getAttribute(name: string): string | null {
    return this.attrs.get(name) ?? null;
  }
  dispatchEvent(): boolean {
    return true;
  }
}

const original = (globalThis as { HTMLElement?: unknown }).HTMLElement;
type Upgraded = FakeElement &
  Record<string, unknown> & {
    connectedCallback(): void;
    attributeChangedCallback(name: string, oldValue: string | null, newValue: string | null): void;
  };
let Element: new () => Upgraded;

beforeAll(async () => {
  (globalThis as { HTMLElement?: unknown }).HTMLElement = FakeElement;
  Element = (await import("./web-component")).AimbaseChatElement as unknown as typeof Element;
});
afterAll(() => {
  (globalThis as { HTMLElement?: unknown }).HTMLElement = original;
});

function upgrade(before: Record<string, unknown>): Upgraded {
  const pending = Object.assign(Object.create(FakeElement.prototype) as FakeElement, { attrs: new Map([["base-url", "https://aimbase.example"]]) }, before);
  upgrading = pending;
  const el = new Element();
  expect(el).toBe(pending);
  return el;
}

describe("TC-CHT-183 위젯 요소 JS 속성", () => {
  it("채팅창 스크립트가 요소를 등록하기 전에 넣은 세 값이 그대로 남는다", () => {
    const provider = () => ({ data: { summary: "원고 주장 요지" } });
    const resolver = async () => ({ token: "t", expires_at: 0, refresh_after: 0 });
    const el = upgrade({ contextProvider: provider, authResolver: resolver, ragSourceId: "rag-1" });
    expect(el.contextProvider).toBe(provider);
    expect(el.authResolver).toBe(resolver);
    expect(el.ragSourceId).toBe("rag-1");

    el.connectedCallback();
    const options = created[created.length - 1];
    expect(options.authResolver).toBe(resolver);
    expect(options.ragSourceId).toBe("rag-1");
    expect(options.contextProvider?.()).toEqual({ data: { summary: "원고 주장 요지" } });
  });

  it("넣지 않으면 빈 값이다", () => {
    const el = upgrade({});
    expect(el.contextProvider).toBeNull();
    expect(el.authResolver).toBeNull();
    expect(el.ragSourceId).toBeNull();
  });

  it("붙은 뒤 넣거나 바꾼 화면 자료 함수를 다음 질문에 부른다", () => {
    const el = upgrade({ authResolver: async () => ({ token: "t", expires_at: 0, refresh_after: 0 }) });
    el.connectedCallback();
    const options = created[created.length - 1];
    expect(options.contextProvider?.()).toBeUndefined();
    el.contextProvider = () => ({ data: { summary: "처음 요지" } });
    expect(options.contextProvider?.()).toEqual({ data: { summary: "처음 요지" } });
    el.contextProvider = () => ({ data: { summary: "바꾼 요지" } });
    expect(options.contextProvider?.()).toEqual({ data: { summary: "바꾼 요지" } });
    el.contextProvider = null;
    expect(options.contextProvider?.()).toBeUndefined();
  });
});

describe("TC-CHT-203 화면 키 바뀜 (위젯 요소)", () => {
  const resolver = async () => ({ token: "t", expires_at: 0, refresh_after: 0 });

  it("위젯이 대화를 이어 간다고 하면 다시 띄우지 않고, 아니면 CR-194 그대로 다시 띄운다", () => {
    const el = upgrade({ authResolver: resolver });
    el.connectedCallback();
    const count = created.length;
    keep = true;
    el.attributeChangedCallback("screen-key", "orders", "errors");
    expect(created).toHaveLength(count);
    keep = false;
    el.attributeChangedCallback("screen-key", "errors", "claims");
    expect(created).toHaveLength(count + 1);
  });
});

describe("TC-CHT-204 화면 조작 속성", () => {
  const resolver = async () => ({ token: "t", expires_at: 0, refresh_after: 0 });

  it("screen-actions=\"on\" 이면 화면 조작을 켜고, 없으면 끈 채다", () => {
    const on = upgrade({
      authResolver: resolver,
      attrs: new Map([["base-url", "https://aimbase.example"], ["screen-actions", "on"]]),
    });
    on.connectedCallback();
    expect(created[created.length - 1].screenActions).toBe(true);
    const off = upgrade({ authResolver: resolver });
    off.connectedCallback();
    expect(created[created.length - 1].screenActions).toBeUndefined();
  });

  it("붙은 뒤 바꾼 속성은 위젯을 다시 만들지 않고 그 자리에서 바꾼다", () => {
    const el = upgrade({ authResolver: resolver });
    el.connectedCallback();
    const count = created.length;
    updates.length = 0;
    el.attributeChangedCallback("screen-actions", null, "on");
    el.attributeChangedCallback("screen-actions", "on", "off");
    expect(updates).toEqual([{ screenActions: true }, { screenActions: false }]);
    expect(created).toHaveLength(count);
  });
});

describe("TC-CHT-234 처음 열 때 토큰 받기 속성 (위젯 요소)", () => {
  const resolver = async () => ({ token: "t", expires_at: 0, refresh_after: 0 });
  const withAttr = (value: string) => ({
    authResolver: resolver,
    attrs: new Map([["base-url", "https://aimbase.example"], ["token-on-open", value]]),
  });

  it("token-on-open=\"on\" 이면 처음 열 때 받고, off 나 없으면 지금처럼 붙을 때 받는다", () => {
    started = false;
    upgrade(withAttr("on")).connectedCallback();
    expect(created[created.length - 1].tokenOnOpen).toBe(true);
    upgrade(withAttr("off")).connectedCallback();
    expect(created[created.length - 1].tokenOnOpen).toBeUndefined();
    upgrade({ authResolver: resolver }).connectedCallback();
    expect(created[created.length - 1].tokenOnOpen).toBeUndefined();
  });

  it("받기 전에 화면 키가 바뀌면 다시 만든 위젯도 처음 열기를 기다린다", () => {
    started = false;
    keep = false;
    const el = upgrade(withAttr("on"));
    el.connectedCallback();
    const count = created.length;
    el.attributeChangedCallback("screen-key", "orders", "claims");
    expect(created).toHaveLength(count + 1);
    expect(created[created.length - 1].tokenOnOpen).toBe(true);
  });

  it("받기 시작한 뒤 화면 키가 바뀌거나 다시 붙으면 지금처럼 바로 받는다", () => {
    keep = false;
    started = false;
    const el = upgrade(withAttr("on"));
    el.connectedCallback();
    started = true;
    el.attributeChangedCallback("screen-key", "orders", "claims");
    expect(created[created.length - 1].tokenOnOpen).toBeUndefined();

    started = false;
    const again = upgrade(withAttr("on"));
    again.connectedCallback();
    started = true;
    (again as unknown as { disconnectedCallback(): void }).disconnectedCallback();
    started = false;
    again.connectedCallback();
    expect(created[created.length - 1].tokenOnOpen).toBeUndefined();
  });
});
