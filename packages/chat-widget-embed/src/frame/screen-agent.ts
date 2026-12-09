/**
 * CR-230: 붙이는 앱 화면에서 AI 의 화면 지시를 실행한다(PRD-680, PRD-681). 위젯이 붙은 문서에서 돈다.
 * iframe 방식에서는 붙이는 쪽 스크립트(frame-host)가 같은 코드를 쓴다. 위젯 본체를 끌어오지 않는다.
 *
 * 조작은 프로그램 이벤트(포인터, 마우스, 키, input, change)로만 한다. 12/06 시험에서 백오피스2 주문 관리 화면의
 * 입력, 선택 목록, 달력, 탭, 조회, 팝업, 메뉴 이동이 이 방식으로 사람이 한 것처럼 동작했다.
 */

export type ScreenActionName = "read" | "click" | "type" | "press" | "highlight";

export const SCREEN_ACTIONS: readonly ScreenActionName[] = ["read", "click", "type", "press", "highlight"];

export const SCREEN_KEYS = ["Enter", "Escape", "Tab", "ArrowUp", "ArrowDown"] as const;

export type ScreenErrorCode = "not_found" | "disabled" | "not_allowed" | "no_option" | "failed";

export interface ScreenRequest {
  action: ScreenActionName;
  args: Record<string, unknown>;
  /** 승인을 받은 뒤 다시 보낸 누르기면 참. 승인 표시 요소도 누른다 */
  approved: boolean;
  /** 화면 상태 하나에 싣는 요소 최대 개수 */
  maxItems: number;
}

export interface ScreenItem {
  ref: string;
  role: string;
  label: string;
  value?: string;
  state?: string;
  disabled?: boolean;
  confirm?: boolean;
}

export interface ScreenState {
  url: string;
  title: string;
  dialogs: string[];
  /** 지난 화면 상태 뒤에 떴던 알림과 지금 떠 있는 알림 */
  notices: string[];
  items: ScreenItem[];
  truncated: boolean;
}

export type ScreenOutcome =
  | { status: "done"; result: Record<string, unknown> }
  | { status: "failed"; code: ScreenErrorCode; message?: string }
  | { status: "needs_approval"; label: string };

export interface ScreenAgentOptions {
  win: Window;
  /** 위젯 자신의 요소인지. 위젯은 읽지도 만지지도 않는다(BIZ-335) */
  isOwn(el: Element): boolean;
  /** 말풍선이 가리지 않고 어둡게 하는 막과 테두리가 덮지 않을 자리(열린 위젯 창). 없으면 null */
  avoid?(): DOMRect | null;
  /** 말풍선 닫기 단추 이름 */
  closeLabel(): string;
  /** 위치 안내가 사라졌을 때(닫기, 그 요소 누름, 요소 사라짐) */
  onHighlightCleared?(): void;
}

export const REF_ATTR = "data-aimbase-ref";
export const HIDDEN_ATTR = "data-aimbase-hidden";
export const CONFIRM_ATTR = "data-aimbase-confirm";
const LAYER_ATTR = "data-aimbase-screen-layer";

export const LABEL_MAX_CHARS = 80;
export const VALUE_MAX_CHARS = 40;
export const DIALOG_MAX_CHARS = 80;
export const NOTICE_MAX_CHARS = 120;
/** 화면 상태 하나에 싣는 알림 최대 개수. 넘으면 늦게 뜬 것을 남긴다 */
export const NOTICE_MAX = 5;
/**
 * 마지막 누르기, 입력, 키 뒤 이만큼 알림 영역을 지켜본다. 저장 알림처럼 서버 응답 뒤에 떠서 동작 결과보다 늦고,
 * 몇 초 뒤 사라져 AI 가 다시 읽을 때는 없을 수 있다
 */
export const NOTICE_WATCH_MS = 60_000;
/** 화면 읽기 프로그램이 읽어 주는 알림 영역. 백오피스2 토스트(sonner)는 aria-live 영역이다 */
const NOTICE_SELECTOR = "[role=status],[role=alert],[aria-live]:not([aria-live=off])";
/** 동작 뒤 문서 변화가 이만큼 없으면 화면이 멈춘 것으로 본다 */
export const SETTLE_QUIET_MS = 300;
/** 화면이 계속 바뀌어도 이만큼 지나면 그때 상태를 읽는다 */
export const SETTLE_MAX_MS = 3_000;

const SELECTOR = [
  "a[href]",
  "button",
  "input:not([type=hidden])",
  "textarea",
  "select",
  '[contenteditable="true"]',
  "[role=button]",
  "[role=link]",
  "[role=combobox]",
  "[role=tab]",
  "[role=checkbox]",
  "[role=option]",
  "[role=menuitem]",
  "[role=menuitemcheckbox]",
  "[role=menuitemradio]",
  "[role=switch]",
  "[role=radio]",
  "[role=gridcell]",
  "td",
  "th",
  "[role=cell]",
  "[role=columnheader]",
  "[role=rowheader]",
].join(",");

/** 표 칸과 열 제목. 조회 결과를 읽게 하되, 조작 요소를 다 담은 뒤 남는 자리만큼만 담는다 */
const TABLE_ROLES = new Set(["cell", "gridcell", "columnheader", "rowheader"]);

const KEY_CODES: Record<string, number> = { Enter: 13, Escape: 27, Tab: 9, ArrowUp: 38, ArrowDown: 40 };

const HIGHLIGHT_GAP = 6;
const BUBBLE_GAP = 12;
const BUBBLE_MARGIN = 8;
const BUBBLE_WIDTH = 280;

function flat(text: string | null | undefined): string {
  return (text ?? "").replace(/\s+/g, " ").trim();
}

function cut(text: string, max: number): string {
  return text.length > max ? text.slice(0, max) : text;
}

function isPassword(el: Element): boolean {
  return el.tagName === "INPUT" && (el as HTMLInputElement).type === "password";
}

function isFileInput(el: Element): boolean {
  return el.tagName === "INPUT" && (el as HTMLInputElement).type === "file";
}

export class ScreenAgent {
  private seq = 0;
  private labels = new Map<string, string>();
  private highlight: { layer: HTMLElement; target: Element; frame: number; onPress: (e: Event) => void } | null = null;
  /** shown 은 마지막으로 본 알림 글, heard 는 그 뒤 새로 떠서 아직 화면 상태에 싣지 않은 알림 */
  private noticeWatch: { observer: MutationObserver; shown: Set<string>; heard: string[]; stop: number } | null = null;

  constructor(private readonly opts: ScreenAgentOptions) {}

  private get doc(): Document {
    return this.opts.win.document;
  }

  /** 마지막으로 읽은 화면 상태에서 그 번호의 요소 이름 */
  label(ref: string): string | undefined {
    return this.labels.get(ref);
  }

  async run(req: ScreenRequest): Promise<ScreenOutcome> {
    // 위치 안내는 한 번에 하나다. 다음 화면 조작이 오면 지운다(BIZ-337).
    this.clearHighlight();
    try {
      switch (req.action) {
        case "read":
          return this.done(this.read(req.maxItems));
        case "click":
          return await this.click(req);
        case "type":
          return await this.type(req);
        case "press":
          return await this.press(req);
        case "highlight":
          return this.showHighlight(req);
        default:
          return { status: "failed", code: "failed", message: `unknown action ${String(req.action)}` };
      }
    } catch (e) {
      return { status: "failed", code: "failed", message: e instanceof Error ? e.message : String(e) };
    }
  }

  // ── 읽기 ──

  read(maxItems: number): ScreenState {
    const doc = this.doc;
    const items: ScreenItem[] = [];
    const labels = new Map<string, string>();
    const found = Array.from(doc.querySelectorAll(SELECTOR))
      .filter((el) => !this.excluded(el) && this.visible(el))
      .filter((el) => !this.isTableCell(el) || this.labelOf(el) !== "");
    const truncated = found.length > maxItems;
    // 백오피스 목록처럼 표 칸이 많으면 표 아래 단추가 밀려나므로, 조작 요소를 먼저 담고 표 칸은 앞에서부터 남는 자리만큼 담는다
    let cellRoom = Math.max(0, maxItems - found.filter((el) => !this.isTableCell(el)).length);
    for (const el of found) {
      if (items.length >= maxItems) break;
      if (this.isTableCell(el)) {
        if (cellRoom <= 0) continue;
        cellRoom--;
      }
      const item = this.describe(el);
      labels.set(item.ref, item.label);
      items.push(item);
    }
    this.labels = labels;
    const dialogs = Array.from(doc.querySelectorAll("[role=dialog],[role=alertdialog]"))
      .filter((el) => !this.excluded(el) && this.visible(el))
      .map((el) => cut(this.textOf(el, true), DIALOG_MAX_CHARS))
      .filter((t) => t.length > 0);
    const notices = this.takeNotices();
    const loc = this.opts.win.location;
    // # 뒤 부분으로 화면을 바꾸는 앱도 있어 함께 싣는다
    return { url: `${loc.pathname}${loc.search}${loc.hash}`, title: doc.title, dialogs, notices, items, truncated };
  }

  // ── 알림 ──

  /** 지금 떠 있는 알림 글. 알림 영역 안의 알림 영역은 바깥 것 하나로 본다 */
  private noticeTexts(): string[] {
    const texts: string[] = [];
    for (const el of Array.from(this.doc.querySelectorAll(NOTICE_SELECTOR))) {
      if (this.excluded(el) || el.parentElement?.closest(NOTICE_SELECTOR)) continue;
      // display none 인 영역은 innerText 가 숨은 글까지 돌려주므로 먼저 거른다. 크기 0 인 영역은 거르지 않는다(토스트 목록 바깥 틀)
      if ((el as Element & { checkVisibility?: () => boolean }).checkVisibility?.() === false) continue;
      const text = cut(this.textOf(el, true), NOTICE_MAX_CHARS);
      if (text && !texts.includes(text)) texts.push(text);
    }
    return texts;
  }

  /** 동작 전에 건다. 그때 이미 떠 있던 글은 새로 뜬 알림으로 치지 않는다 */
  private watchNotices(): void {
    const win = this.opts.win;
    if (this.noticeWatch) {
      win.clearTimeout(this.noticeWatch.stop);
    } else {
      const Observer = (win as unknown as { MutationObserver: typeof MutationObserver }).MutationObserver;
      const observer = new Observer(() => this.hearNotices());
      observer.observe(win.document, { subtree: true, childList: true, characterData: true });
      this.noticeWatch = { observer, shown: new Set(this.noticeTexts()), heard: [], stop: 0 };
    }
    this.noticeWatch.stop = win.setTimeout(() => this.stopNotices(), NOTICE_WATCH_MS);
  }

  private hearNotices(): void {
    const watch = this.noticeWatch;
    if (!watch) return;
    const now = this.noticeTexts();
    for (const text of now) {
      if (!watch.shown.has(text) && !watch.heard.includes(text)) watch.heard.push(text);
    }
    if (watch.heard.length > NOTICE_MAX) watch.heard.splice(0, watch.heard.length - NOTICE_MAX);
    watch.shown = new Set(now);
  }

  /** 모아 둔 알림을 넘기고 비운다. 지금 떠 있는 글은 본 것으로 적어 다음 화면 상태에 새 알림으로 다시 싣지 않는다 */
  private takeNotices(): string[] {
    const notices = this.noticeWatch ? this.noticeWatch.heard.splice(0) : [];
    const now = this.noticeTexts();
    if (this.noticeWatch) this.noticeWatch.shown = new Set(now);
    for (const text of now) if (!notices.includes(text)) notices.push(text);
    return notices.slice(-NOTICE_MAX);
  }

  private stopNotices(): void {
    const watch = this.noticeWatch;
    if (!watch) return;
    watch.observer.disconnect();
    this.opts.win.clearTimeout(watch.stop);
    this.noticeWatch = null;
  }

  private isTableCell(el: Element): boolean {
    return TABLE_ROLES.has(this.roleOf(el));
  }

  private describe(el: Element): ScreenItem {
    let ref = el.getAttribute(REF_ATTR);
    if (!ref) {
      ref = `e${++this.seq}`;
      while (this.doc.querySelector(`[${REF_ATTR}="${ref}"]`)) ref = `e${++this.seq}`;
      el.setAttribute(REF_ATTR, ref);
    }
    const item: ScreenItem = { ref, role: this.roleOf(el), label: cut(this.labelOf(el), LABEL_MAX_CHARS) };
    const value = this.valueOf(el);
    if (value) item.value = cut(value, VALUE_MAX_CHARS);
    const state = el.getAttribute("aria-expanded") ?? el.getAttribute("aria-selected") ?? el.getAttribute("aria-checked")
      ?? this.checkedState(el);
    if (state) item.state = state;
    if (this.isDisabled(el)) item.disabled = true;
    if (el.closest(`[${CONFIRM_ATTR}]`)) item.confirm = true;
    return item;
  }

  private roleOf(el: Element): string {
    const role = el.getAttribute("role");
    if (role) return role;
    switch (el.tagName) {
      case "A":
        return "link";
      case "BUTTON":
        return "button";
      case "TEXTAREA":
        return "textbox";
      case "SELECT":
        return "combobox";
      case "TD":
        return "cell";
      case "TH":
        return el.getAttribute("scope") === "row" ? "rowheader" : "columnheader";
      case "INPUT": {
        const type = (el as HTMLInputElement).type;
        if (type === "checkbox" || type === "radio" || type === "file") return type;
        if (type === "button" || type === "submit" || type === "reset") return "button";
        return "textbox";
      }
      default:
        return (el as HTMLElement).isContentEditable ? "textbox" : el.tagName.toLowerCase();
    }
  }

  private labelOf(el: Element): string {
    const aria = flat(el.getAttribute("aria-label"));
    if (aria) return aria;
    const by = el.getAttribute("aria-labelledby");
    if (by) {
      const text = by.split(/\s+/)
        .map((id) => this.doc.getElementById(id))
        .filter((n): n is HTMLElement => n !== null)
        .map((n) => this.textOf(n, false))
        .join(" ")
        .trim();
      if (text) return text;
    }
    const labelled = (el as HTMLInputElement).labels;
    if (labelled && labelled.length > 0) {
      const text = this.textOf(labelled[0], false);
      if (text) return text;
    }
    const placeholder = flat(el.getAttribute("placeholder"));
    if (placeholder) return `[${placeholder}]`;
    if (el.tagName === "INPUT" && ["button", "submit", "reset"].includes((el as HTMLInputElement).type)) {
      return flat((el as HTMLInputElement).value);
    }
    if (el.tagName === "SELECT" || el.tagName === "INPUT" || el.tagName === "TEXTAREA") return flat(el.getAttribute("title"));
    return this.textOf(el, true) || flat(el.getAttribute("title"));
  }

  /**
   * 요소의 글. 가린 영역(BIZ-335) 안의 글은 제외한다. 백오피스2 처럼 표 칸에 표시를 달 수 없는 앱은 칸 안의 글 요소에만
   * 표시를 다는데, 칸이나 단추, 팝업, 알림의 글을 통째로 읽으면 가린 글이 섞여 AI 에게 갔다(백오피스2 CR-1163 질의).
   * 가린 자손이 있으면 사본에서 지우고 읽는다. 사본은 배치가 없어 innerText 대신 textContent 를 쓴다.
   */
  private textOf(el: Element, rendered: boolean): string {
    if (el.closest(`[${HIDDEN_ATTR}]`)) return "";
    if (!el.querySelector(`[${HIDDEN_ATTR}]`)) {
      return flat(rendered ? ((el as HTMLElement).innerText ?? el.textContent) : el.textContent);
    }
    const copy = el.cloneNode(true) as Element;
    copy.querySelectorAll(`[${HIDDEN_ATTR}]`).forEach((n) => n.remove());
    return flat(copy.textContent);
  }

  /** Enter 를 받을 요소나 그 조상에 승인 표시가 있으면 누르기처럼 먼저 묻는다. 입력칸 Enter 로 바로 처리하는 화면이 있다 */
  private needsEnterApproval(el: Element, req: ScreenRequest): ScreenOutcome | null {
    if (req.approved || !el.closest(`[${CONFIRM_ATTR}]`)) return null;
    return { status: "needs_approval", label: `${cut(this.labelOf(el), LABEL_MAX_CHARS)} (Enter)` };
  }

  private valueOf(el: Element): string {
    if (isPassword(el) || isFileInput(el)) return "";
    if (el.tagName === "SELECT") {
      const select = el as HTMLSelectElement;
      return flat(select.selectedOptions[0]?.textContent);
    }
    if (el.tagName === "TEXTAREA") return flat((el as HTMLTextAreaElement).value);
    if (el.tagName === "INPUT") {
      const input = el as HTMLInputElement;
      if (["checkbox", "radio", "button", "submit", "reset"].includes(input.type)) return "";
      return flat(input.value);
    }
    return "";
  }

  private checkedState(el: Element): string | null {
    if (el.tagName !== "INPUT") return null;
    const input = el as HTMLInputElement;
    return input.type === "checkbox" || input.type === "radio" ? String(input.checked) : null;
  }

  private isDisabled(el: Element): boolean {
    return (el as HTMLButtonElement).disabled === true || el.getAttribute("aria-disabled") === "true";
  }

  private visible(el: Element): boolean {
    const rect = el.getBoundingClientRect();
    if (rect.width === 0 || rect.height === 0) return false;
    const style = this.opts.win.getComputedStyle(el);
    // 값이 비면(계산하지 않는 환경) 투명으로 보지 않는다
    return style.visibility !== "hidden" && style.display !== "none" && parseFloat(style.opacity) !== 0;
  }

  /** 위젯, 위치 안내 층, 가린 영역(BIZ-335) */
  private excluded(el: Element): boolean {
    if (this.opts.isOwn(el)) return true;
    return el.closest(`[${HIDDEN_ATTR}],[${LAYER_ATTR}]`) !== null;
  }

  // ── 조작 ──

  private find(ref: unknown): Element | ScreenOutcome {
    if (typeof ref !== "string" || !ref) return { status: "failed", code: "not_found" };
    // 번호는 AI 가 준 글이라 선택자에 넣지 않고 값으로 견준다
    const el = Array.from(this.doc.querySelectorAll(`[${REF_ATTR}]`)).find((n) => n.getAttribute(REF_ATTR) === ref);
    if (!el || !el.isConnected) return { status: "failed", code: "not_found" };
    if (this.excluded(el)) return { status: "failed", code: "not_allowed" };
    return el;
  }

  private async click(req: ScreenRequest): Promise<ScreenOutcome> {
    const found = this.find(req.args.ref);
    if (!(found instanceof Element)) return found;
    const el = found;
    if (isFileInput(el)) return { status: "failed", code: "not_allowed" };
    if (this.isDisabled(el)) return { status: "failed", code: "disabled" };
    if (el.closest(`[${CONFIRM_ATTR}]`) && !req.approved) {
      return { status: "needs_approval", label: cut(this.labelOf(el), LABEL_MAX_CHARS) };
    }
    return this.afterSettle(req, () => this.pointerClick(el));
  }

  private pointerClick(el: Element): void {
    (el as HTMLElement).scrollIntoView?.({ block: "center", inline: "nearest" });
    const rect = el.getBoundingClientRect();
    const base = {
      bubbles: true,
      cancelable: true,
      composed: true,
      view: this.opts.win,
      clientX: rect.left + rect.width / 2,
      clientY: rect.top + rect.height / 2,
      button: 0,
    };
    const down = { ...base, buttons: 1 };
    const up = { ...base, buttons: 0 };
    const Pointer = (this.opts.win as unknown as { PointerEvent?: typeof PointerEvent }).PointerEvent;
    const Mouse = (this.opts.win as unknown as { MouseEvent: typeof MouseEvent }).MouseEvent;
    const pointer = (type: string, init: MouseEventInit) =>
      el.dispatchEvent(Pointer
        ? new Pointer(type, { ...init, pointerId: 1, pointerType: "mouse", isPrimary: true })
        : new Mouse(type, init));
    pointer("pointerover", down);
    el.dispatchEvent(new Mouse("mouseover", down));
    pointer("pointermove", down);
    pointer("pointerdown", down);
    el.dispatchEvent(new Mouse("mousedown", down));
    (el as HTMLElement).focus?.();
    pointer("pointerup", up);
    el.dispatchEvent(new Mouse("mouseup", up));
    el.dispatchEvent(new Mouse("click", up));
  }

  private async type(req: ScreenRequest): Promise<ScreenOutcome> {
    const found = this.find(req.args.ref);
    if (!(found instanceof Element)) return found;
    const el = found;
    if (isPassword(el) || isFileInput(el)) return { status: "failed", code: "not_allowed" };
    if (this.isDisabled(el)) return { status: "failed", code: "disabled" };
    if (req.args.submit === true) {
      const ask = this.needsEnterApproval(el, req);
      if (ask) return ask;
    }
    const text = typeof req.args.text === "string" ? req.args.text : "";
    const win = this.opts.win as unknown as typeof globalThis;
    if (el.tagName === "SELECT") {
      const select = el as HTMLSelectElement;
      const option = Array.from(select.options).find((o) => flat(o.textContent) === flat(text));
      if (!option) return { status: "failed", code: "no_option" };
      return this.afterSettle(req, () => {
        select.focus();
        this.setValue(select, option.value);
        select.dispatchEvent(new win.Event("input", { bubbles: true }));
        select.dispatchEvent(new win.Event("change", { bubbles: true }));
        if (req.args.submit === true) this.keys(select, "Enter");
      });
    }
    if (el.tagName !== "INPUT" && el.tagName !== "TEXTAREA" && !(el as HTMLElement).isContentEditable) {
      return { status: "failed", code: "not_allowed" };
    }
    return this.afterSettle(req, () => {
      (el as HTMLElement).focus();
      if ((el as HTMLElement).isContentEditable && el.tagName !== "INPUT" && el.tagName !== "TEXTAREA") {
        el.textContent = text;
      } else {
        this.setValue(el as HTMLInputElement, text);
      }
      el.dispatchEvent(new win.Event("input", { bubbles: true }));
      el.dispatchEvent(new win.Event("change", { bubbles: true }));
      if (req.args.submit === true) this.keys(el, "Enter");
    });
  }

  /** React 같은 제어 입력칸도 값이 바뀐 것을 알도록 원래 setter 로 넣는다 */
  private setValue(el: HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement, value: string): void {
    const win = this.opts.win as unknown as typeof globalThis;
    const proto = el.tagName === "TEXTAREA" ? win.HTMLTextAreaElement.prototype
      : el.tagName === "SELECT" ? win.HTMLSelectElement.prototype : win.HTMLInputElement.prototype;
    const setter = Object.getOwnPropertyDescriptor(proto, "value")?.set;
    if (setter) setter.call(el, value);
    else el.value = value;
  }

  private async press(req: ScreenRequest): Promise<ScreenOutcome> {
    const key = req.args.key;
    if (typeof key !== "string" || !(SCREEN_KEYS as readonly string[]).includes(key)) {
      return { status: "failed", code: "failed", message: `unsupported key ${String(key)}` };
    }
    let el: Element | null;
    if (req.args.ref !== undefined && req.args.ref !== null && req.args.ref !== "") {
      const found = this.find(req.args.ref);
      if (!(found instanceof Element)) return found;
      el = found;
    } else {
      el = this.doc.activeElement ?? this.doc.body;
      if (el && this.excluded(el)) return { status: "failed", code: "not_allowed" };
    }
    if (!el) return { status: "failed", code: "not_found" };
    if (key === "Enter") {
      const ask = this.needsEnterApproval(el, req);
      if (ask) return ask;
    }
    const target = el;
    return this.afterSettle(req, () => this.keys(target, key));
  }

  private keys(el: Element, key: string): void {
    const win = this.opts.win as unknown as typeof globalThis;
    const code = KEY_CODES[key] ?? 0;
    const init = { key, code: key, keyCode: code, which: code, bubbles: true, cancelable: true, composed: true };
    el.dispatchEvent(new win.KeyboardEvent("keydown", init));
    el.dispatchEvent(new win.KeyboardEvent("keypress", init));
    el.dispatchEvent(new win.KeyboardEvent("keyup", init));
  }

  /** 동작 뒤 화면이 멈추길 기다렸다가 그때 화면 상태를 결과로 준다 */
  private async afterSettle(req: ScreenRequest, act: () => void): Promise<ScreenOutcome> {
    this.watchNotices();
    const settled = this.settle();
    act();
    await settled.done;
    return this.done(this.read(req.maxItems));
  }

  /** 문서 변화가 SETTLE_QUIET_MS 동안 없거나 SETTLE_MAX_MS 가 지나면 끝난다. 관찰은 동작 전에 건다 */
  private settle(): { done: Promise<void> } {
    const win = this.opts.win;
    const done = new Promise<void>((resolve) => {
      let quiet = 0;
      const finish = () => {
        win.clearTimeout(quiet);
        win.clearTimeout(cap);
        observer.disconnect();
        resolve();
      };
      const Observer = (win as unknown as { MutationObserver: typeof MutationObserver }).MutationObserver;
      const observer = new Observer(() => {
        win.clearTimeout(quiet);
        quiet = win.setTimeout(finish, SETTLE_QUIET_MS);
      });
      observer.observe(win.document, { subtree: true, childList: true, attributes: true, characterData: true });
      quiet = win.setTimeout(finish, SETTLE_QUIET_MS);
      const cap = win.setTimeout(finish, SETTLE_MAX_MS);
    });
    return { done };
  }

  private done(state: ScreenState): ScreenOutcome {
    return { status: "done", result: state as unknown as Record<string, unknown> };
  }

  // ── 위치 안내 ──

  private showHighlight(req: ScreenRequest): ScreenOutcome {
    const found = this.find(req.args.ref);
    if (!(found instanceof Element)) return found;
    const message = typeof req.args.message === "string" ? req.args.message : "";
    const target = found;
    (target as HTMLElement).scrollIntoView?.({ block: "center", inline: "nearest" });

    const doc = this.doc;
    const layer = doc.createElement("div");
    layer.setAttribute(LAYER_ATTR, "");
    layer.setAttribute("aria-live", "polite");
    layer.style.cssText = "position:fixed;inset:0;pointer-events:none;z-index:2147483646";
    const shades = Array.from({ length: 4 }, () => {
      const s = doc.createElement("div");
      s.style.cssText = "position:fixed;background:rgba(15,23,42,.32);pointer-events:none";
      return s;
    });
    const box = doc.createElement("div");
    box.style.cssText = "position:fixed;border:3px solid #2563eb;border-radius:8px;pointer-events:none;box-sizing:border-box";
    const bubble = doc.createElement("div");
    bubble.setAttribute("role", "status");
    bubble.style.cssText = `position:fixed;max-width:${BUBBLE_WIDTH}px;box-sizing:border-box;background:#1e3a8a;color:#fff;`
      + "padding:8px 30px 8px 12px;border-radius:8px;font:13px/1.45 system-ui,sans-serif;"
      + "box-shadow:0 4px 14px rgba(0,0,0,.25);pointer-events:none;white-space:pre-wrap";
    bubble.textContent = message;
    const close = doc.createElement("button");
    close.type = "button";
    close.setAttribute("aria-label", this.opts.closeLabel());
    close.textContent = "×";
    close.style.cssText = "position:absolute;top:2px;right:4px;border:0;background:transparent;color:#fff;"
      + "font:16px/1 system-ui,sans-serif;cursor:pointer;padding:4px;pointer-events:auto";
    close.addEventListener("click", (e) => {
      e.stopPropagation();
      this.clearHighlight(true);
    });
    bubble.append(close);
    // 붙이는 앱 CSS 가 닿지 않게 그림자 안에 그린다(T3-3)
    layer.attachShadow({ mode: "open" }).append(...shades, box, bubble);
    doc.body.append(layer);

    // 안내한 요소를 사용자가 누르면 안내를 지운다. 누름은 그대로 요소에 간다(BIZ-337).
    const onPress = () => this.clearHighlight(true);
    target.addEventListener("pointerdown", onPress, { capture: true });

    const win = this.opts.win;
    const draw = () => {
      const h = this.highlight;
      if (!h) return;
      if (!target.isConnected) {
        this.clearHighlight(true);
        return;
      }
      this.place(target.getBoundingClientRect(), shades, box, bubble);
      h.frame = win.requestAnimationFrame(draw);
    };
    this.highlight = { layer, target, frame: 0, onPress };
    draw();
    return { status: "done", result: { shown: true } };
  }

  private place(r: DOMRect, shades: HTMLElement[], box: HTMLElement, bubble: HTMLElement): void {
    const win = this.opts.win;
    const vw = win.innerWidth;
    const vh = win.innerHeight;
    const left = r.left - HIGHLIGHT_GAP;
    const top = r.top - HIGHLIGHT_GAP;
    const right = r.right + HIGHLIGHT_GAP;
    const bottom = r.bottom + HIGHLIGHT_GAP;
    const px = (n: number) => `${Math.max(0, n)}px`;
    Object.assign(shades[0].style, { left: "0px", top: "0px", width: px(vw), height: px(top) });
    Object.assign(shades[1].style, { left: "0px", top: px(bottom), width: px(vw), height: px(vh - bottom) });
    Object.assign(shades[2].style, { left: "0px", top: px(top), width: px(left), height: px(bottom - top) });
    Object.assign(shades[3].style, { left: px(right), top: px(top), width: px(vw - right), height: px(bottom - top) });
    Object.assign(box.style, { left: `${left}px`, top: `${top}px`, width: px(right - left), height: px(bottom - top) });

    // 요소가 열린 위젯 창 밑에 있으면 막과 테두리가 위젯 창 위에 그려진다. 위젯 창 자리는 오려 내 위젯을 그대로 둔다(CR-230 9장 6행)
    const avoid = this.opts.avoid?.() ?? null;
    for (const el of [...shades, box]) {
      const at = { left: parseFloat(el.style.left) || 0, top: parseFloat(el.style.top) || 0,
        width: parseFloat(el.style.width) || 0, height: parseFloat(el.style.height) || 0 };
      el.style.setProperty("clip-path", cutOut(at, avoid));
    }

    const b = bubbleSpot(r, { width: bubble.offsetWidth || BUBBLE_WIDTH, height: bubble.offsetHeight || 40 },
      { width: vw, height: vh }, avoid);
    Object.assign(bubble.style, { left: `${b.left}px`, top: `${b.top}px` });
  }

  /** 위치 안내를 지운다. 사용자가 닫았거나 요소를 눌렀거나 요소가 사라졌으면 알린다 */
  clearHighlight(byPage = false): void {
    const h = this.highlight;
    if (!h) return;
    this.highlight = null;
    this.opts.win.cancelAnimationFrame(h.frame);
    h.target.removeEventListener("pointerdown", h.onPress, { capture: true });
    h.layer.remove();
    if (byPage) this.opts.onHighlightCleared?.();
  }

  hasHighlight(): boolean {
    return this.highlight !== null;
  }

  destroy(): void {
    this.clearHighlight();
    this.stopNotices();
  }
}

/**
 * 화면 위 사각형 `at` 에서 `avoid` 와 겹치는 자리를 오려 내는 clip-path 값. 겹치지 않으면 빈 값이다.
 * 경로 좌표는 `at` 의 왼쪽 위가 기준이다.
 */
export function cutOut(
  at: { left: number; top: number; width: number; height: number },
  avoid: { left: number; top: number; right: number; bottom: number } | null,
): string {
  if (!avoid || at.width <= 0 || at.height <= 0) return "";
  const x1 = Math.max(avoid.left, at.left) - at.left;
  const y1 = Math.max(avoid.top, at.top) - at.top;
  const x2 = Math.min(avoid.right, at.left + at.width) - at.left;
  const y2 = Math.min(avoid.bottom, at.top + at.height) - at.top;
  if (x2 <= x1 || y2 <= y1) return "";
  const n = (v: number) => Math.round(v * 100) / 100;
  return `path(evenodd, "M0 0H${n(at.width)}V${n(at.height)}H0Z M${n(x1)} ${n(y1)}H${n(x2)}V${n(y2)}H${n(x1)}Z")`;
}

/**
 * 말풍선 자리. 요소 아래가 기본이고 아래가 모자라면 위로 올린다. 오른쪽으로 넘치거나 열린 위젯 창에 가리면 그 왼쪽 안쪽으로
 * 당긴다(T3-3).
 */
export function bubbleSpot(
  target: { left: number; top: number; right: number; bottom: number },
  bubble: { width: number; height: number },
  viewport: { width: number; height: number },
  avoid: { left: number; top: number; right: number; bottom: number } | null,
): { left: number; top: number } {
  let top = target.bottom + BUBBLE_GAP;
  if (top + bubble.height > viewport.height - BUBBLE_MARGIN) {
    top = Math.max(BUBBLE_MARGIN, target.top - BUBBLE_GAP - bubble.height);
  }
  let left = Math.max(BUBBLE_MARGIN, target.left);
  if (left + bubble.width > viewport.width - BUBBLE_MARGIN) {
    left = Math.max(BUBBLE_MARGIN, viewport.width - BUBBLE_MARGIN - bubble.width);
  }
  if (avoid) {
    const overlaps = left < avoid.right && left + bubble.width > avoid.left
      && top < avoid.bottom && top + bubble.height > avoid.top;
    if (overlaps) left = Math.max(BUBBLE_MARGIN, avoid.left - BUBBLE_MARGIN - bubble.width);
  }
  return { left, top };
}
