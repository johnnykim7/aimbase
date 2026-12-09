// @vitest-environment jsdom
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import {
  LABEL_MAX_CHARS,
  NOTICE_MAX_CHARS,
  NOTICE_WATCH_MS,
  SETTLE_MAX_MS,
  SETTLE_QUIET_MS,
  ScreenAgent,
  bubbleSpot,
  cutOut,
  type ScreenItem,
  type ScreenOutcome,
  type ScreenRequest,
  type ScreenState,
} from "./screen-agent";

/** jsdom 은 배치를 계산하지 않는다. 요소마다 자리를 주고, data-zero 는 크기 0 으로 본다 */
const rects = new WeakMap<Element, { left: number; top: number; width: number; height: number }>();
const DEFAULT_RECT = { left: 10, top: 10, width: 80, height: 24 };
const original = Element.prototype.getBoundingClientRect;

function rectOf(el: Element): DOMRect {
  const r = el.hasAttribute("data-zero") ? { left: 0, top: 0, width: 0, height: 0 } : (rects.get(el) ?? DEFAULT_RECT);
  return {
    ...r,
    x: r.left,
    y: r.top,
    right: r.left + r.width,
    bottom: r.top + r.height,
    toJSON: () => r,
  } as DOMRect;
}

beforeAll(() => {
  Element.prototype.getBoundingClientRect = function (this: Element) {
    return rectOf(this);
  };
});
afterAll(() => {
  Element.prototype.getBoundingClientRect = original;
});

/** 시험 환경의 window 는 jsdom 창을 감싼 것이라 MouseEvent 의 view 로 받지 않는다. 브라우저처럼 jsdom 창 자신을 쓴다 */
function jsdomWindow(): Window {
  return (globalThis as unknown as { jsdom: { window: Window } }).jsdom.window;
}

let widgetHost: HTMLElement;
let cleared: number;
let agent: ScreenAgent;

beforeEach(() => {
  document.body.innerHTML = "";
  widgetHost = document.createElement("div");
  widgetHost.setAttribute("data-aimbase-widget", "true");
  widgetHost.innerHTML = '<button type="button">위젯 단추</button>';
  document.body.append(widgetHost);
  cleared = 0;
  agent = new ScreenAgent({
    win: jsdomWindow(),
    isOwn: (el) => widgetHost.contains(el),
    closeLabel: () => "닫기",
    onHighlightCleared: () => {
      cleared++;
    },
  });
});
afterEach(() => {
  agent.destroy();
  vi.useRealTimers();
});

function page(html: string): void {
  const main = document.createElement("main");
  main.innerHTML = html;
  document.body.append(main);
}

function read(max = 300): ScreenState {
  return agent.read(max);
}

function item(state: ScreenState, label: string): ScreenItem | undefined {
  return state.items.find((i) => i.label === label);
}

function req(action: ScreenRequest["action"], args: Record<string, unknown>, approved = false): ScreenRequest {
  return { action, args, approved, maxItems: 300 };
}

/** 동작 뒤 화면이 멈추기를 기다리는 시간을 넘겨 결과를 받는다 */
async function settled(p: Promise<ScreenOutcome>): Promise<ScreenOutcome> {
  await vi.advanceTimersByTimeAsync(SETTLE_MAX_MS + 10);
  return p;
}

function refOf(label: string): string {
  const found = item(read(), label);
  if (!found) throw new Error(`no item ${label}`);
  return found.ref;
}

describe("TC-CHT-198 화면 읽기", () => {
  it("보이는 요소만 읽는다. 크기 0, display none, opacity 0 은 뺀다", () => {
    page(`
      <button>보임</button>
      <button data-zero>크기0</button>
      <button style="display:none">숨김</button>
      <button style="opacity:0">투명</button>`);
    expect(read().items.map((i) => i.label)).toEqual(["보임"]);
  });

  it("이름은 aria-label, aria-labelledby, 연결된 label, placeholder, 글 순으로 처음 것이다", () => {
    page(`
      <button aria-label="가">글</button>
      <span id="lb">나</span><button aria-labelledby="lb">글</button>
      <label for="f1">다</label><input id="f1" placeholder="무시">
      <input placeholder="라">
      <a href="#x">마</a>`);
    expect(read().items.map((i) => i.label)).toEqual(["가", "나", "다", "[라]", "마"]);
  });

  it("이름은 80자, 값은 40자에서 자르고 비밀번호 필드는 값을 싣지 않는다", () => {
    page(`
      <button>${"가".repeat(100)}</button>
      <input aria-label="긴값" value="${"1".repeat(60)}">
      <input aria-label="비번" type="password" value="secret">`);
    const s = read();
    expect(s.items[0].label).toHaveLength(LABEL_MAX_CHARS);
    expect(item(s, "긴값")?.value).toBe("1".repeat(40));
    expect(item(s, "비번")?.value).toBeUndefined();
  });

  it("펼침, 체크 상태와 사용할 수 없는 상태, 승인 표시를 단다", () => {
    page(`
      <div role="combobox" aria-expanded="true" aria-label="채널"></div>
      <input type="checkbox" aria-label="동의" checked>
      <button disabled>저장불가</button>
      <div data-aimbase-confirm><button>확정</button></div>`);
    const s = read();
    expect(item(s, "채널")?.state).toBe("true");
    expect(item(s, "동의")?.state).toBe("true");
    expect(item(s, "저장불가")?.disabled).toBe(true);
    expect(item(s, "확정")?.confirm).toBe(true);
  });

  it("같은 요소는 두 번 읽어도 같은 번호다", () => {
    page(`<button>조회</button>`);
    expect(read().items[0].ref).toBe(read().items[0].ref);
  });

  it("max_items 를 넘으면 앞에서 자르고 truncated 가 참이다", () => {
    page(Array.from({ length: 400 }, (_, i) => `<button>b${i}</button>`).join(""));
    const s = read(300);
    expect(s.items).toHaveLength(300);
    expect(s.truncated).toBe(true);
  });

  it("표 칸과 열 제목을 읽고 글이 없는 칸은 뺀다. 파일 필드의 역할은 file 이다", () => {
    page(`
      <table>
        <thead><tr><th></th><th>주문번호</th><th scope="row">상태</th></tr></thead>
        <tbody><tr><td><input type="checkbox" aria-label="선택"></td><td>ORD-1</td><td role="cell">결제 완료</td></tr></tbody>
      </table>
      <input type="file" aria-label="증빙">`);
    expect(read().items.map((i) => `${i.role}:${i.label}`)).toEqual([
      "columnheader:주문번호",
      "rowheader:상태",
      "checkbox:선택",
      "cell:ORD-1",
      "cell:결제 완료",
      "file:증빙",
    ]);
  });

  it("넘치면 조작 요소를 먼저 담고 표 칸은 앞에서부터 남는 자리만큼 담는다", () => {
    const rows = Array.from({ length: 50 }, (_, i) => `<tr><td>ORD-${i}</td><td>쿠팡</td></tr>`).join("");
    page(`<button>조회</button><table><tbody>${rows}</tbody></table><button>다음</button>`);
    const s = read(10);
    expect(s.truncated).toBe(true);
    expect(s.items.map((i) => i.label)).toEqual(["조회", "ORD-0", "쿠팡", "ORD-1", "쿠팡", "ORD-2", "쿠팡", "ORD-3", "쿠팡", "다음"]);
  });

  it("열린 팝업의 글 앞 80자를 dialogs 에 싣는다", () => {
    page(`<div role="dialog">${"안내".repeat(60)}</div>`);
    expect(read().dialogs).toEqual(["안내".repeat(40)]);
  });

  it("주소는 경로와 물음표 뒤 부분에 # 뒤 부분까지 싣는다", () => {
    const win = (globalThis as unknown as { jsdom: { window: Window } }).jsdom.window;
    win.history.replaceState(null, "", "/orders?status=PAID#errors");
    expect(read().url).toBe("/orders?status=PAID#errors");
    win.history.replaceState(null, "", "/");
  });

  it("IT-42-010 2 이름 없는 단추는 label 이 빈 글이고, 요소가 없는 화면은 items 가 빈 화면 상태다", () => {
    expect(read()).toMatchObject({ items: [], truncated: false, dialogs: [] });
    page(`<button><svg></svg></button>`);
    expect(read().items).toEqual([expect.objectContaining({ role: "button", label: "" })]);
  });
});

describe("TC-CHT-199 가린 곳", () => {
  it("가린 영역, 위젯, 위치 안내 층은 화면 상태에 없다", async () => {
    page(`
      <button id="t">안내대상</button>
      <section data-aimbase-hidden><button>고객정보</button></section>`);
    await agent.run(req("highlight", { ref: refOf("안내대상"), message: "여기" }));
    const labels = read().items.map((i) => i.label);
    expect(labels).toEqual(["안내대상"]);
  });

  it("가린 요소 번호로 누르면 not_allowed, 비밀번호 필드 입력과 파일 필드 누르기도 not_allowed", async () => {
    page(`
      <section data-aimbase-hidden><button data-aimbase-ref="x1">고객정보</button></section>
      <input aria-label="비번" type="password">
      <input aria-label="파일" type="file">`);
    expect(await agent.run(req("click", { ref: "x1" }))).toEqual({ status: "failed", code: "not_allowed" });
    expect(await agent.run(req("type", { ref: refOf("비번"), text: "a" }))).toEqual({ status: "failed", code: "not_allowed" });
    expect(await agent.run(req("click", { ref: refOf("파일") }))).toEqual({ status: "failed", code: "not_allowed" });
  });
});

describe("TC-CHT-200 누르기, 입력, 키", () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  it("단추를 누르면 pointerover 부터 click 까지 차례로 내고 초점을 준다", async () => {
    page(`<button>조회</button>`);
    const btn = document.querySelector("main button") as HTMLButtonElement;
    const seen: string[] = [];
    for (const type of ["pointerover", "mouseover", "pointermove", "pointerdown", "mousedown", "pointerup", "mouseup", "click"]) {
      btn.addEventListener(type, () => seen.push(type));
    }
    const out = await settled(agent.run(req("click", { ref: refOf("조회") })));
    expect(out.status).toBe("done");
    expect(seen).toEqual(["pointerover", "mouseover", "pointermove", "pointerdown", "mousedown", "pointerup", "mouseup", "click"]);
    expect(document.activeElement).toBe(btn);
  });

  it("사용할 수 없는 단추는 disabled, 없는 번호는 not_found", async () => {
    page(`<button disabled>저장</button>`);
    expect(await agent.run(req("click", { ref: refOf("저장") }))).toEqual({ status: "failed", code: "disabled" });
    expect(await agent.run(req("click", { ref: "e999" }))).toEqual({ status: "failed", code: "not_found" });
  });

  it("승인 표시 아래 단추는 승인 전에는 누르지 않고 needs_approval, 승인 뒤에는 누른다", async () => {
    page(`<div data-aimbase-confirm><button>확정</button></div>`);
    const btn = document.querySelector("main button") as HTMLButtonElement;
    const click = vi.fn();
    btn.addEventListener("click", click);
    const ref = refOf("확정");
    expect(await agent.run(req("click", { ref }))).toEqual({ status: "needs_approval", label: "확정" });
    expect(click).not.toHaveBeenCalled();
    expect((await settled(agent.run(req("click", { ref }, true)))).status).toBe("done");
    expect(click).toHaveBeenCalledTimes(1);
  });

  it("제어 입력 필드도 원래 setter 로 값을 넣고 input, change 를 낸다. 빈 글이면 비운다", async () => {
    page(`<input aria-label="주문번호" value="old">`);
    const input = document.querySelector("main input") as HTMLInputElement;
    // React 처럼 요소 자신의 value setter 로 값을 따라간다. 원래 setter 로 넣어야 바뀐 것을 안다
    const proto = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value")!;
    let tracked = "old";
    Object.defineProperty(input, "value", {
      configurable: true,
      get() {
        return proto.get!.call(this);
      },
      set(v: string) {
        tracked = v;
        proto.set!.call(this, v);
      },
    });
    const events: string[] = [];
    input.addEventListener("input", () => events.push(`input:${input.value}:${input.value !== tracked}`));
    input.addEventListener("change", () => events.push("change"));
    const ref = refOf("주문번호");
    expect((await settled(agent.run(req("type", { ref, text: "ORD-1" })))).status).toBe("done");
    expect(events).toEqual(["input:ORD-1:true", "change"]);
    await settled(agent.run(req("type", { ref, text: "" })));
    expect(input.value).toBe("");
  });

  it("선택 목록은 보이는 글이 같은 항목을 고르고, 없는 글은 no_option", async () => {
    page(`<select aria-label="판매채널"><option value="">전체</option><option value="N">네이버</option></select>`);
    const select = document.querySelector("main select") as HTMLSelectElement;
    const change = vi.fn();
    select.addEventListener("change", change);
    const ref = refOf("판매채널");
    expect((await settled(agent.run(req("type", { ref, text: "네이버" })))).status).toBe("done");
    expect(select.value).toBe("N");
    expect(change).toHaveBeenCalledTimes(1);
    expect(await agent.run(req("type", { ref, text: "쿠팡" }))).toEqual({ status: "failed", code: "no_option" });
  });

  it("submit 이 참이면 쓴 뒤 Enter 를 누르고, 키는 keydown, keypress, keyup 을 낸다", async () => {
    page(`<input aria-label="검색">`);
    const input = document.querySelector("main input") as HTMLInputElement;
    const seen: string[] = [];
    for (const type of ["change", "keydown", "keypress", "keyup"]) {
      input.addEventListener(type, (e) => seen.push(`${type}${(e as KeyboardEvent).key ? `:${(e as KeyboardEvent).key}` : ""}`));
    }
    const ref = refOf("검색");
    await settled(agent.run(req("type", { ref, text: "a", submit: true })));
    expect(seen).toEqual(["change", "keydown:Enter", "keypress:Enter", "keyup:Enter"]);
    seen.length = 0;
    await settled(agent.run(req("press", { ref, key: "Escape" })));
    expect(seen).toEqual(["keydown:Escape", "keypress:Escape", "keyup:Escape"]);
  });
});

describe("TC-CHT-198 알림", () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  function stateOf(out: ScreenOutcome): ScreenState {
    if (out.status !== "done") throw new Error(`not done ${out.status}`);
    return out.result as unknown as ScreenState;
  }

  /** 백오피스2 토스트처럼 누르고 delay 뒤에 떴다가 stay 뒤 사라진다 */
  function toastOnClick(label: string, text: string, delay: number, stay: number): void {
    const btn = Array.from(document.querySelectorAll("main button")).find((b) => b.textContent === label)!;
    btn.addEventListener("click", () => {
      setTimeout(() => {
        const li = document.createElement("li");
        li.textContent = text;
        document.querySelector("section[aria-live] ol")!.append(li);
        setTimeout(() => li.remove(), stay);
      }, delay);
    });
  }

  it("지금 떠 있는 알림 영역의 글을 싣고 빈 영역, 꺼 둔 영역, 가린 곳, 위젯, 안쪽 영역 겹침은 뺀다", () => {
    widgetHost.insertAdjacentHTML("beforeend", `<p role="status">위젯 안내</p>`);
    page(`
      <p role="status">조회 결과 2건입니다.</p>
      <div role="alert"></div>
      <section aria-live="polite"><ol><li>저장되었습니다.</li></ol></section>
      <div aria-live="off">꺼 둔 영역</div>
      <div data-aimbase-hidden><p role="status">고객 안내</p></div>
      <div role="status"><span role="alert">주문번호를</span> 입력해 주세요</div>
      <p role="alert">${"가".repeat(200)}</p>`);
    expect(read().notices).toEqual([
      "조회 결과 2건입니다.",
      "저장되었습니다.",
      "주문번호를 입력해 주세요",
      "가".repeat(NOTICE_MAX_CHARS),
    ]);
  });

  it("누른 결과보다 늦게 떴다가 사라진 알림을 다음 화면 상태에 한 번 싣는다", async () => {
    page(`<button>저장</button><section aria-live="polite"><ol></ol></section>`);
    toastOnClick("저장", "저장되었습니다.", 800, 3_000);
    const out = await settled(agent.run(req("click", { ref: refOf("저장") })));
    expect(stateOf(out).notices).toEqual([]);
    await vi.advanceTimersByTimeAsync(4_000);
    expect(document.querySelector("section li")).toBeNull();
    expect(read().notices).toEqual(["저장되었습니다."]);
    expect(read().notices).toEqual([]);
  });

  it("누르기 전에 떠 있다가 사라진 글은 새 알림으로 치지 않는다", async () => {
    page(`<button>조회</button><p role="status">조회 결과 2건입니다.</p>`);
    document.querySelector("main button")!.addEventListener("click", () => {
      setTimeout(() => {
        document.querySelector("main [role=status]")!.textContent = "";
      }, 100);
    });
    expect(read().notices).toEqual(["조회 결과 2건입니다."]);
    const out = await settled(agent.run(req("click", { ref: refOf("조회") })));
    expect(stateOf(out).notices).toEqual([]);
  });

  it("알림이 여럿 뜨면 늦게 뜬 5개만 싣는다", async () => {
    page(`<button>조회</button><p role="status"></p>`);
    document.querySelector("main button")!.addEventListener("click", () => {
      let n = 0;
      const timer = setInterval(() => {
        document.querySelector("main [role=status]")!.textContent = `알림 ${++n}`;
        if (n === 7) clearInterval(timer);
      }, 100);
    });
    const out = await settled(agent.run(req("click", { ref: refOf("조회") })));
    expect(stateOf(out).notices).toEqual(["알림 3", "알림 4", "알림 5", "알림 6", "알림 7"]);
  });

  it("마지막 동작 60초 뒤에 뜬 알림은 모으지 않는다", async () => {
    page(`<button>저장</button><section aria-live="polite"><ol></ol></section>`);
    toastOnClick("저장", "저장되었습니다.", NOTICE_WATCH_MS + 1_000, 1_000);
    await settled(agent.run(req("click", { ref: refOf("저장") })));
    await vi.advanceTimersByTimeAsync(NOTICE_WATCH_MS + 3_000);
    expect(read().notices).toEqual([]);
  });
});

describe("TC-CHT-201 동작 뒤 기다림", () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  async function doneAt(p: Promise<ScreenOutcome>): Promise<number> {
    let done = false;
    void p.then(() => {
      done = true;
    });
    let at = 0;
    while (!done && at <= SETTLE_MAX_MS + 100) {
      await vi.advanceTimersByTimeAsync(10);
      at += 10;
    }
    return at;
  }

  it("누른 뒤 변화가 없으면 300ms 뒤 결과를 준다", async () => {
    page(`<button>조회</button>`);
    const at = await doneAt(agent.run(req("click", { ref: refOf("조회") })));
    expect(at).toBeGreaterThanOrEqual(SETTLE_QUIET_MS);
    expect(at).toBeLessThan(SETTLE_QUIET_MS + 50);
  });

  it("100ms 마다 바뀌다 멈추면 마지막 변화 300ms 뒤 결과를 준다", async () => {
    page(`<button>조회</button><p id="out"></p>`);
    const btn = document.querySelector("main button") as HTMLButtonElement;
    btn.addEventListener("click", () => {
      let n = 0;
      const timer = setInterval(() => {
        document.getElementById("out")!.textContent = String(++n);
        if (n === 5) clearInterval(timer);
      }, 100);
    });
    const at = await doneAt(agent.run(req("click", { ref: refOf("조회") })));
    expect(at).toBeGreaterThanOrEqual(500 + SETTLE_QUIET_MS);
    expect(at).toBeLessThan(500 + SETTLE_QUIET_MS + 50);
  });

  it("계속 바뀌면 3초에 결과를 준다", async () => {
    page(`<button>조회</button><p id="out"></p>`);
    const btn = document.querySelector("main button") as HTMLButtonElement;
    btn.addEventListener("click", () => {
      let n = 0;
      setInterval(() => {
        document.getElementById("out")!.textContent = String(++n);
      }, 100);
    });
    const at = await doneAt(agent.run(req("click", { ref: refOf("조회") })));
    expect(at).toBeGreaterThanOrEqual(SETTLE_MAX_MS);
    expect(at).toBeLessThan(SETTLE_MAX_MS + 50);
  });
});

describe("TC-CHT-202 위치 안내", () => {
  function layers(): NodeListOf<Element> {
    return document.querySelectorAll("[data-aimbase-screen-layer]");
  }

  function closeButton(): HTMLButtonElement {
    return layers()[0].shadowRoot!.querySelector("button") as HTMLButtonElement;
  }

  beforeEach(() => {
    page(`<button>취소 요청</button><button>저장</button>`);
  });

  it("안내는 한 번에 하나다. 누름은 아래 화면으로 지나가고 닫기 단추만 받는다", async () => {
    await agent.run(req("highlight", { ref: refOf("취소 요청"), message: "여기를 누르세요" }));
    await agent.run(req("highlight", { ref: refOf("저장"), message: "다음은 여기" }));
    expect(layers()).toHaveLength(1);
    expect((layers()[0] as HTMLElement).style.pointerEvents).toBe("none");
    expect(layers()[0].shadowRoot!.textContent).toContain("다음은 여기");
    expect(closeButton().style.pointerEvents).toBe("auto");
    expect(closeButton().getAttribute("aria-label")).toBe("닫기");
  });

  it("다음 화면 조작에서 지운다", async () => {
    await agent.run(req("highlight", { ref: refOf("저장"), message: "m" }));
    await agent.run(req("read", {}));
    expect(layers()).toHaveLength(0);
  });

  it("닫기 단추, 그 요소 누름에서 지우고 알린다", async () => {
    await agent.run(req("highlight", { ref: refOf("저장"), message: "m" }));
    closeButton().click();
    expect(layers()).toHaveLength(0);
    expect(cleared).toBe(1);

    await agent.run(req("highlight", { ref: refOf("저장"), message: "m" }));
    const btn = Array.from(document.querySelectorAll("main button")).find((b) => b.textContent === "저장")!;
    btn.dispatchEvent(new Event("pointerdown", { bubbles: true }));
    expect(layers()).toHaveLength(0);
    expect(cleared).toBe(2);
  });

  it("요소가 사라지면 지운다", async () => {
    await agent.run(req("highlight", { ref: refOf("저장"), message: "m" }));
    Array.from(document.querySelectorAll("main button")).find((b) => b.textContent === "저장")!.remove();
    await new Promise((r) => requestAnimationFrame(() => r(null)));
    await new Promise((r) => requestAnimationFrame(() => r(null)));
    expect(layers()).toHaveLength(0);
  });

  it("다음 질문, 새 대화, 떼기에서 위젯이 부르는 clearHighlight 로 지운다", async () => {
    await agent.run(req("highlight", { ref: refOf("저장"), message: "m" }));
    agent.clearHighlight();
    expect(layers()).toHaveLength(0);
    await agent.run(req("highlight", { ref: refOf("저장"), message: "m" }));
    agent.destroy();
    expect(layers()).toHaveLength(0);
  });

  it("말풍선은 요소 아래, 아래가 모자라면 위, 오른쪽이 모자라면 안쪽, 위젯 창에 가리면 그 왼쪽이다", () => {
    const vp = { width: 1280, height: 800 };
    const bubble = { width: 280, height: 60 };
    expect(bubbleSpot({ left: 100, top: 100, right: 200, bottom: 130 }, bubble, vp, null)).toEqual({ left: 100, top: 142 });
    expect(bubbleSpot({ left: 100, top: 740, right: 200, bottom: 770 }, bubble, vp, null)).toEqual({ left: 100, top: 668 });
    expect(bubbleSpot({ left: 1200, top: 100, right: 1270, bottom: 130 }, bubble, vp, null)).toEqual({ left: 1280 - 8 - 280, top: 142 });
    const widget = { left: 860, top: 100, right: 1260, bottom: 700 };
    expect(bubbleSpot({ left: 900, top: 100, right: 980, bottom: 130 }, bubble, vp, widget)).toEqual({ left: 860 - 8 - 280, top: 142 });
  });
});

describe("TC-CHT-208 위젯 창에 가린 요소의 위치 안내", () => {
  const widget = { left: 780, top: 170, right: 1420, bottom: 770 };

  it("막과 테두리에서 위젯 창과 겹친 자리만 오려 낸다", () => {
    // 요소 둘레 테두리가 위젯 창 안에 통째로 있음
    expect(cutOut({ left: 891, top: 466, width: 112, height: 44 }, widget))
      .toBe('path(evenodd, "M0 0H112V44H0Z M0 0H112V44H0Z")');
    // 요소 오른쪽 막이 위젯 창에 걸침
    expect(cutOut({ left: 1003, top: 466, width: 437, height: 44 }, widget))
      .toBe('path(evenodd, "M0 0H437V44H0Z M0 0H417V44H0Z")');
    // 요소 위 막(화면 맨 위부터)이 위젯 창 윗부분과 겹침
    expect(cutOut({ left: 0, top: 0, width: 1440, height: 466 }, widget))
      .toBe('path(evenodd, "M0 0H1440V466H0Z M780 170H1420V466H780Z")');
  });

  it("겹치지 않거나 위젯 창이 닫혔으면 오려 내지 않는다", () => {
    expect(cutOut({ left: 100, top: 100, width: 80, height: 30 }, widget)).toBe("");
    expect(cutOut({ left: 891, top: 466, width: 112, height: 44 }, null)).toBe("");
    expect(cutOut({ left: 0, top: 0, width: 0, height: 466 }, widget)).toBe("");
  });
});

describe("TC-CHT-210 가린 글 제외", () => {
  it("표 칸, 단추, aria-labelledby, 연결된 label 의 이름에 가린 글을 싣지 않는다", () => {
    page(`
      <table><tbody><tr><td>주문 A-1 <span data-aimbase-hidden>홍길동</span></td><td>완료</td></tr></tbody></table>
      <button>받는 분 <b data-aimbase-hidden>010-1234-5678</b> 보기</button>
      <span id="who">주문자</span><span id="tel" data-aimbase-hidden>010-9999-0000</span>
      <input aria-labelledby="who tel">
      <span id="addr">주소 <i data-aimbase-hidden>서울시 강남구</i></span>
      <input aria-labelledby="addr">
      <label for="memo">메모 <em data-aimbase-hidden>고객 요청</em></label><input id="memo">`);
    const labels = read().items.map((i) => i.label);
    expect(labels).toEqual(expect.arrayContaining(["주문 A-1", "완료", "받는 분 보기", "주문자", "주소", "메모"]));
    expect(labels.join(" ")).not.toMatch(/홍길동|010-|서울시|고객 요청/);
  });

  it("열린 팝업과 알림 영역의 글에서도 가린 글을 제외한다", () => {
    page(`
      <div role="dialog">수령인 <span data-aimbase-hidden>김수령</span> 확인</div>
      <p role="status">주문자 <span data-aimbase-hidden>이주문</span> 저장되었습니다.</p>`);
    const state = read();
    expect(state.dialogs).toEqual(["수령인 확인"]);
    expect(state.notices).toEqual(["주문자 저장되었습니다."]);
  });

  it("가린 자손이 없는 요소는 지금과 같은 글을 읽는다", () => {
    page(`<button>조회 <b>하기</b></button>`);
    expect(item(read(), "조회 하기")).toBeDefined();
  });
});

describe("TC-CHT-211 Enter 승인 표시", () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  function listen(input: HTMLInputElement): string[] {
    const seen: string[] = [];
    for (const type of ["input", "keydown", "keyup"]) {
      input.addEventListener(type, (e) => seen.push(`${type}${(e as KeyboardEvent).key ? `:${(e as KeyboardEvent).key}` : ""}`));
    }
    return seen;
  }

  it("승인 표시 아래 입력칸에 submit 이면 승인 전에는 글도 넣지 않고 needs_approval, 승인 뒤에는 쓰고 Enter 를 누른다", async () => {
    page(`<div data-aimbase-confirm><input aria-label="위치"></div>`);
    const input = document.querySelector("main input") as HTMLInputElement;
    const seen = listen(input);
    const ref = refOf("위치");
    expect(await agent.run(req("type", { ref, text: "A-1", submit: true }))).toEqual({ status: "needs_approval", label: "위치 (Enter)" });
    expect(input.value).toBe("");
    expect(seen).toEqual([]);
    expect((await settled(agent.run(req("type", { ref, text: "A-1", submit: true }, true)))).status).toBe("done");
    expect(input.value).toBe("A-1");
    expect(seen).toEqual(["input", "keydown:Enter", "keyup:Enter"]);
  });

  it("승인 표시 아래라도 submit 이 아니면 묻지 않고 쓴다", async () => {
    page(`<div data-aimbase-confirm><input aria-label="위치"></div>`);
    const out = await settled(agent.run(req("type", { ref: refOf("위치"), text: "A-1" })));
    expect(out.status).toBe("done");
    expect((document.querySelector("main input") as HTMLInputElement).value).toBe("A-1");
  });

  it("승인 표시 아래 요소에 Enter 키는 승인 전에는 내지 않고, 승인 뒤에는 낸다. 다른 키는 묻지 않는다", async () => {
    page(`<input aria-label="위치" data-aimbase-confirm>`);
    const input = document.querySelector("main input") as HTMLInputElement;
    const seen = listen(input);
    const ref = refOf("위치");
    expect(await agent.run(req("press", { ref, key: "Enter" }))).toEqual({ status: "needs_approval", label: "위치 (Enter)" });
    expect(seen).toEqual([]);
    await settled(agent.run(req("press", { ref, key: "Enter" }, true)));
    expect(seen).toEqual(["keydown:Enter", "keyup:Enter"]);
    seen.length = 0;
    await settled(agent.run(req("press", { ref, key: "Escape" })));
    expect(seen).toEqual(["keydown:Escape", "keyup:Escape"]);
  });
});
