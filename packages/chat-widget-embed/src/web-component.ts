import { createWidget } from "./widget";
import { CHAT_ATTRIBUTE_NAMES, SCREEN_ACTIONS_ON, TOKEN_ON_OPEN_ON } from "./frame/frame-protocol";
import { fetchWidgetToken } from "./frame/token-endpoint";
import { LOCALES, type Locale, type LocalizedList, type LocalizedText } from "./frame/i18n";
import { bubbleOffsetPx } from "./frame/widget-look";
import type { FontSize, FrameBridge, WidgetHandle, WidgetOptions } from "./types";

const FONT_SIZES: FontSize[] = ["small", "medium", "large"];

/**
 * suggestions 속성은 JSON 글 배열이거나, 화면 언어마다 글 배열을 둔 JSON 객체다.
 * 예: ["주문 현황"] 또는 {"ko":["주문 현황"],"en":["Order status"]}. 깨진 값은 무시하고 첫 화면을 추천 질문 없이 보인다.
 */
function parseSuggestions(raw: string | null): LocalizedList | undefined {
  if (!raw) return undefined;
  const strings = (v: unknown): string[] | undefined =>
    Array.isArray(v) ? v.filter((x): x is string => typeof x === "string") : undefined;
  try {
    const parsed: unknown = JSON.parse(raw);
    if (Array.isArray(parsed)) return strings(parsed);
    if (parsed && typeof parsed === "object") {
      const out: Partial<Record<Locale, string[]>> = {};
      for (const locale of LOCALES) {
        const list = strings((parsed as Record<string, unknown>)[locale]);
        if (list) out[locale] = list;
      }
      return out;
    }
  } catch {
    // 아래에서 알린다.
  }
  console.error("[aimbase-chat] suggestions attribute must be a JSON array of strings or an object of locale to array");
  return undefined;
}

/** empty-title, empty-subtitle, header-notice 는 글 그대로이거나, { 로 시작하면 화면 언어마다 글을 둔 JSON 객체다. */
function parseLocalizedText(raw: string | null): LocalizedText | undefined {
  if (raw === null) return undefined;
  if (!raw.trimStart().startsWith("{")) return raw;
  try {
    const parsed: unknown = JSON.parse(raw);
    const out: Partial<Record<Locale, string>> = {};
    for (const locale of LOCALES) {
      const v = (parsed as Record<string, unknown>)?.[locale];
      if (typeof v === "string") out[locale] = v;
    }
    return out;
  } catch {
    return raw;
  }
}

/**
 * <aimbase-chat> 커스텀 엘리먼트.
 *
 * 기본 사용 — 스크립트에 baseUrl / token-endpoint 속성만 주면 동작.
 *   <aimbase-chat base-url="https://aimbase.company.com" token-endpoint="/my-bff/aimbase-token"></aimbase-chat>
 *
 * 고급 사용 — JS 에서 프로퍼티로 authResolver 직접 주입 가능:
 *   document.querySelector('aimbase-chat').authResolver = async () => ({ ... });
 */
export class AimbaseChatElement extends HTMLElement {
  private handle: WidgetHandle | null = null;
  /**
   * CR-246: 이 요소의 위젯이 토큰 받기를 시작했다. 화면 키로 다시 만들거나 다시 붙여도 처음 열기를 다시 기다리지 않고
   * 지금처럼 바로 받는다(BIZ-360)
   */
  private started = false;

  /** 사용자가 JS 로 직접 설정할 수 있는 프로퍼티 */
  declare public authResolver: WidgetOptions["authResolver"] | null;
  declare public contextProvider: WidgetOptions["contextProvider"] | null;
  declare public ragSourceId: string | null;
  /** CR-203: 전용 페이지(frame.html)가 넣는다. 붙이는 앱은 쓰지 않는다 */
  public frameBridge: FrameBridge | null = null;

  constructor() {
    super();
    // 로더가 본체를 나중에 읽어 요소가 늦게 등록되면 그 전에 화면이 넣은 값이 요소에 남아 있다. 초기값을 필드로 두면
    // 등록될 때 그 값을 덮어 화면 자료 함수가 사라진다(CR-202). 연결 요소(CR-203)와 같은 방식이다.
    this.authResolver ??= null;
    this.contextProvider ??= null;
    this.ragSourceId ??= null;
  }

  static get observedAttributes(): string[] {
    return [...CHAT_ATTRIBUTE_NAMES];
  }

  /**
   * CR-194 계약 6-1: 붙이는 앱은 화면을 옮겨도 위젯 요소 하나를 그대로 두고 속성만 바꾼다. 화면 키가 바뀌면 그 화면의
   * 토큰과 대화로 위젯을 다시 띄운다(응답 멈춤, 토큰 다시 받기, 위젯 설정 다시 읽기). 열려 있던 창은 연 채로 둔다.
   * 연결, 계정 묶음, 대화 목록 끄기, 첫 화면 안내 줄은 그 자리에서 바꾼다. 그 밖의 속성은 지금처럼 붙을 때만 읽는다.
   * CR-202: 머리 안내 문구와 말풍선 숨김도 그 자리에서 바꾼다. 말풍선 여백과 주 색은 붙을 때만 읽는다.
   * CR-230: AI 가 화면을 옮기는 중에 바뀐 화면 키는 위젯을 다시 띄우지 않고 지금 대화를 이어 간다(BIZ-336).
   * 화면 조작 켜기도 그 자리에서 바꾼다.
   */
  attributeChangedCallback(name: string, oldValue: string | null, newValue: string | null): void {
    if (!this.handle || oldValue === newValue) return;
    switch (name) {
      case "screen-key": {
        if (this.handle.keepScreenKey(newValue)) break;
        const wasOpen = this.handle.isOpen();
        this.started ||= this.handle.hasStarted();
        this.handle.destroy();
        this.handle = null;
        this.connectedCallback();
        const next = this.handle as WidgetHandle | null;
        if (wasOpen) next?.open();
        break;
      }
      case "connection-id":
        this.handle.update({ connectionId: newValue });
        break;
      case "connection-group-id":
        this.handle.update({ connectionGroupId: newValue });
        break;
      case "history-list":
        this.handle.update({ historyList: newValue !== "off" });
        break;
      case "empty-subtitle":
        this.handle.update({ emptySubtitle: parseLocalizedText(newValue) ?? null });
        break;
      case "header-notice":
        this.handle.update({ headerNotice: parseLocalizedText(newValue) ?? null });
        break;
      case "bubble-button":
        this.handle.update({ bubbleButton: newValue !== "off" });
        break;
      case "screen-actions":
        this.handle.update({ screenActions: newValue === SCREEN_ACTIONS_ON });
        break;
    }
  }

  connectedCallback(): void {
    if (this.handle) return;
    const baseUrl = this.getAttribute("base-url");
    if (!baseUrl) {
      console.error("[aimbase-chat] base-url attribute is required");
      return;
    }

    const tokenEndpoint = this.getAttribute("token-endpoint");
    const resolver = this.authResolver ?? (tokenEndpoint ? () => fetchWidgetToken(tokenEndpoint) : null);

    if (!resolver) {
      console.error("[aimbase-chat] token-endpoint attribute or authResolver property is required");
      return;
    }

    const displayAttr = (this.getAttribute("display") ?? "inline") as WidgetOptions["display"];
    const themeAttr = this.getAttribute("theme-mode") as "light" | "dark" | "auto" | null;

    const actionsAttr = this.getAttribute("actions-enabled");
    const fontSizeAttr = this.getAttribute("font-size") as FontSize | null;
    const options: WidgetOptions = {
      baseUrl,
      authResolver: resolver,
      display: displayAttr,
      sessionId: this.getAttribute("session-id") ?? undefined,
      ragSourceId: this.ragSourceId ?? this.getAttribute("rag-source-id") ?? undefined,
      connectionId: this.getAttribute("connection-id") ?? undefined,
      connectionGroupId: this.getAttribute("connection-group-id") || undefined,
      actionsEnabled: actionsAttr === "true" || actionsAttr === "" ? true : undefined,
      model: this.getAttribute("model") ?? undefined,
      target: displayAttr === "inline" && !this.frameBridge ? (this as HTMLElement) : undefined,
      frame: this.frameBridge ?? undefined,
      theme: themeAttr ? { mode: themeAttr } : undefined,
      // 질문마다 그때 넣어 둔 함수를 부른다. 붙은 뒤 넣거나 바꾼 함수도 다음 질문부터 쓴다.
      contextProvider: () => this.contextProvider?.(),
      suggestions: parseSuggestions(this.getAttribute("suggestions")),
      emptyTitle: parseLocalizedText(this.getAttribute("empty-title")),
      emptySubtitle: parseLocalizedText(this.getAttribute("empty-subtitle")),
      locale: this.getAttribute("locale") ?? undefined,
      allowApproval: this.getAttribute("allow-approval") === "false" ? false : undefined,
      fontSize: fontSizeAttr && FONT_SIZES.includes(fontSizeAttr) ? fontSizeAttr : undefined,
      screenKey: this.getAttribute("screen-key") || undefined,
      historyList: this.getAttribute("history-list") === "off" ? false : undefined,
      bubbleOffset: {
        right: bubbleOffsetPx(this.getAttribute("bubble-offset-right")),
        bottom: bubbleOffsetPx(this.getAttribute("bubble-offset-bottom")),
      },
      primaryColor: this.getAttribute("primary-color") || undefined,
      headerNotice: parseLocalizedText(this.getAttribute("header-notice")),
      bubbleButton: this.getAttribute("bubble-button") === "off" ? false : undefined,
      screenActions: this.getAttribute("screen-actions") === SCREEN_ACTIONS_ON ? true : undefined,
      tokenOnOpen: this.getAttribute("token-on-open") === TOKEN_ON_OPEN_ON && !this.started ? true : undefined,
      on: {
        // 붙이는 앱이 새 대화 번호를 따라가도록 엘리먼트 이벤트로 알린다.
        onNewConversation: (detail) =>
          this.dispatchEvent(new CustomEvent("new-conversation", { detail, bubbles: true, composed: true })),
      },
    };

    this.handle = createWidget(options);
  }

  disconnectedCallback(): void {
    if (this.handle) this.started ||= this.handle.hasStarted();
    this.handle?.destroy();
    this.handle = null;
  }

  /** JS 에서 프로그램적으로 워크플로우 구독 */
  public subscribeWorkflow(runId: string): () => void {
    return this.handle?.subscribeWorkflow(runId) ?? (() => {});
  }

  public open(): void {
    this.handle?.open();
  }
  public close(): void {
    this.handle?.close();
  }
}

/** 엘리먼트 등록 — 중복 등록 방지. */
export function defineAimbaseChat(): void {
  if (typeof customElements === "undefined") return;
  if (!customElements.get("aimbase-chat")) {
    customElements.define("aimbase-chat", AimbaseChatElement);
  }
}
