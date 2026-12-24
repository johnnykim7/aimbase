import type { TokenizerAndRendererExtension } from "marked";
import { AttachmentClient, AttachmentUploadError } from "./attachment-client";
import { extensionOf, formatSize, groupIcon, groupOf, limitMb } from "./attachment-kind";
import { ChatClient } from "./chat-client";
import { copyText } from "./clipboard";
import { FEATURES } from "./features";
import type {
  AnswerActionSpec,
  AnswerDecoratorSpec,
  AnswerView,
  ArtifactActionSpec,
  ArtifactOpenerSpec,
  Asker,
  ComposerModeSpec,
  ComposerToolSpec,
  ConversationView,
  QuestionView,
  TitleTagSpec,
  ToolLabel,
  ToolLabeler,
  WidgetContext,
  WidgetEvents,
} from "./frame/context";
import { Emitter } from "./frame/events";
import {
  DEFAULT_LOCALE,
  type Locale,
  normalizeLocale,
  pickList,
  pickText,
  readStoredLocale,
  storeLocale,
  stringsView,
} from "./frame/i18n";
import { Menu } from "./frame/menu";
import { Panes } from "./frame/panes";
import { WindowDrag } from "./frame/window-drag";
import { FrameHeaderDrag } from "./frame/frame-drag";
import { BubbleDrag, BubbleMover } from "./frame/bubble-drag";
import { windowBesideBubble } from "./frame/bubble-place";
import { FIRST_SEND_WAIT_MS, StartupGate } from "./frame/startup-gate";
import { LatestLoad } from "./frame/latest-load";
import { isolateHost } from "./frame/host-isolation";
import { ScreenAgent, type ScreenOutcome, type ScreenRequest } from "./frame/screen-agent";
import { bubbleOffset, headerNoticeText, normalizeCssColor, primaryColorCss } from "./frame/widget-look";
import { icon } from "./icons";
import { createMarked, renderRichInto } from "./rich-render";
import { CORE } from "./strings";
import { SttClient, SttError } from "./stt-client";
import { WIDGET_CSS } from "./styles";
import { TokenStore } from "./token-store";
import type {
  ApprovalEvent,
  Attachment,
  AttachmentDraft,
  ChatArtifact,
  ChatDelta,
  Citation,
  DisplayMode,
  FeedbackRating,
  FontSize,
  SttRecordingState,
  WidgetHandle,
  WidgetOptions,
  WidgetSettings,
  WidgetUpdate,
  WorkflowStepEvent,
} from "./types";
import { WidgetApi, WidgetApiError, type ConnectionTarget } from "./widget-api";
import { WorkflowClient } from "./workflow-client";

const MAX_SUGGESTIONS = 4;
const TEXTAREA_MAX_PX = 180;
// 맨 아래에서 이만큼 안쪽이면 새 글을 따라 내려간다.
const PIN_THRESHOLD_PX = 48;
const TITLE_MAX_CHARS = 60;
const TOOL_OUTPUT_EXCERPT = 120;
/** CR-230 BIZ-336: 이어 간 대화를 그 화면의 토큰이 이어 쓸 수 없을 때 대화 요청이 받는 상태 */
const HTTP_FORBIDDEN = 403;
const DEFAULT_COMMENT_MAX = 500;
const FONT_STORAGE_KEY = "aimbase-chat:font-size";
const FONT_SIZES: FontSize[] = ["small", "medium", "large"];

function el<K extends keyof HTMLElementTagNameMap>(
  tag: K,
  className?: string,
  text?: string,
): HTMLElementTagNameMap[K] {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text) node.textContent = text;
  return node;
}

function htmlButton(iconHtml: string, label: string, extra = ""): HTMLButtonElement {
  const b = el("button", `ib ${extra}`.trim());
  b.type = "button";
  b.innerHTML = iconHtml;
  setLabel(b, label);
  return b;
}

function iconButton(name: Parameters<typeof icon>[0], label: string, extra = ""): HTMLButtonElement {
  return htmlButton(icon(name), label, extra);
}

function setLabel(b: HTMLElement, label: string): void {
  b.setAttribute("aria-label", label);
  b.setAttribute("data-tip", label);
}

function genId(): string {
  try {
    return (self.crypto as Crypto).randomUUID();
  } catch {
    return `sess-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
  }
}

function formatTime(d: Date): string {
  const pad = (n: number) => String(n).padStart(2, "0");
  const hm = `${pad(d.getHours())}:${pad(d.getMinutes())}`;
  const now = new Date();
  const sameDay = d.getFullYear() === now.getFullYear()
    && d.getMonth() === now.getMonth()
    && d.getDate() === now.getDate();
  return sameDay ? hm : `${d.getMonth() + 1}/${d.getDate()} ${hm}`;
}

function readStoredFontSize(): FontSize | null {
  try {
    const v = localStorage.getItem(FONT_STORAGE_KEY);
    return FONT_SIZES.includes(v as FontSize) ? (v as FontSize) : null;
  } catch {
    return null;
  }
}

function storeFontSize(size: FontSize): void {
  try {
    localStorage.setItem(FONT_STORAGE_KEY, size);
  } catch {
    // 저장소를 막은 브라우저에서는 이번 화면에서만 적용된다.
  }
}

function byOrder<S extends { order: number }>(list: S[]): S[] {
  return [...list].sort((a, b) => a.order - b.order);
}

/** 기능 하나의 실패가 응답 그리기를 멈추지 않게 한다. */
function guarded<R>(what: string, fn: () => R): R | undefined {
  try {
    return fn();
  } catch (e) {
    console.error(`[aimbase-chat] ${what} failed`, e);
    return undefined;
  }
}

interface ToolStep {
  id?: string;
  name: string;
  /** CR-230: 도구 줄 이름을 기능이 정할 때 쓴다. 지난 대화의 도구는 이름만 있다 */
  input?: Record<string, unknown>;
  arg: string;
  status: "running" | "done" | "failed";
  output?: string;
}

interface AnswerVersion {
  text: string;
  thinkingText: string;
  thinkingStartedAt: number | null;
  thinkingMs: number | null;
  tools: ToolStep[];
  citations: Citation[];
  artifacts: ChatArtifact[];
  turnId?: string;
  turnSeq?: number;
  model?: string;
  at: Date;
  live: boolean;
  stopped: boolean;
  error?: string;
  /** 서버가 요청을 받기 전에 거절했다. 서버 대화 기록은 바뀌지 않았다. */
  rejected: boolean;
  /** CR-194: 거절한 오류 코드 */
  errorCode?: string;
  rating?: FeedbackRating;
  feedbackOpen: boolean;
  followUps: string[];
  /** CR-177: 끝 이벤트에서 위젯 본체가 쓰지 않은 칸 */
  extra: Record<string, unknown>;
  /** CR-177: 기능이 응답 도중 끼운 요소와 그때까지 받은 글 길이 */
  mounts: Array<{ at: number; el: HTMLElement }>;
}

interface TurnView {
  folds: HTMLDivElement;
  body: HTMLDivElement;
  /** 도는 중인 응답에서 글이 이어 붙는 마지막 조각 */
  seg: HTMLDivElement | null;
  extras: HTMLDivElement;
  acts: HTMLDivElement;
  feedback: HTMLDivElement;
  followUps: HTMLDivElement;
  thinkingFold?: { btn: HTMLButtonElement; label: HTMLSpanElement; body: HTMLDivElement };
  toolsFold?: { btn: HTMLButtonElement; label: HTMLSpanElement; body: HTMLDivElement };
}

interface Turn {
  question: string;
  attachmentNames: string[];
  attachments: Array<{ attachmentId: string; mediaType: string }>;
  askedAt: Date;
  /** CR-177: 이 질문을 보낼 때 기능이 더한 칸. 다시 생성, 질문 수정, 다시 시도에 그대로 쓴다. */
  requestBody: Record<string, unknown>;
  /** CR-194: 묻는 사람. 함께 보는 대화에서만 있다 */
  asker?: Asker;
  versions: AnswerVersion[];
  shown: number;
  el: HTMLDivElement;
  userEl: HTMLDivElement;
  answerEl: HTMLDivElement;
  view: TurnView;
}

/**
 * 서버가 런에 저장한 error 는 실패한 곳마다 모양이 달라(error, 거절의 reason 과 detail, 한도 초과의 reason) 사람이 쓴 글을 먼저 고른다.
 */
function failureReason(error: Record<string, unknown> | undefined): string | undefined {
  if (!error) return undefined;
  for (const key of ["error", "detail", "reason"]) {
    const v = error[key];
    if (typeof v === "string" && v.trim()) return v;
  }
  return undefined;
}

function newVersion(): AnswerVersion {
  return {
    text: "",
    thinkingText: "",
    thinkingStartedAt: null,
    thinkingMs: null,
    tools: [],
    citations: [],
    artifacts: [],
    at: new Date(),
    live: true,
    stopped: false,
    rejected: false,
    feedbackOpen: false,
    followUps: [],
    extra: {},
    mounts: [],
  };
}

/** 화면 자료 함수가 실패하거나 Promise 로 거절되면 자료 없이 보낸다. 질문까지 막지 않는다. */
async function resolveContext(
  provider: WidgetOptions["contextProvider"],
): Promise<Record<string, unknown> | undefined> {
  if (!provider) return undefined;
  try {
    return (await provider()) ?? undefined;
  } catch (e) {
    console.warn("[aimbase-chat] contextProvider failed", e);
    return undefined;
  }
}

export function createWidget(initialOptions: WidgetOptions): WidgetHandle {
  // CR-194: update 로 바꾸는 칸이 있어 붙이는 앱이 준 객체를 고치지 않도록 사본을 쓴다.
  const options: WidgetOptions = { ...initialOptions };
  const display: DisplayMode = options.display ?? "bubble";
  const theme = options.theme?.mode ?? "auto";
  /** CR-203: 전용 페이지 안이면 창을 꽉 채우고 자리와 크기는 부모 화면에 맡긴다 */
  const framed = options.frame ?? null;

  // CR-177: 첫 화면부터 그 언어로 그린다. 사용자가 고른 값, 붙이는 앱이 준 값, 한국어 순이다.
  let locale: Locale = readStoredLocale() ?? normalizeLocale(options.locale) ?? DEFAULT_LOCALE;
  let T = CORE[locale];

  const host = document.createElement("div");
  host.setAttribute("data-aimbase-widget", "true");
  host.setAttribute("data-display", display);
  if (framed) host.setAttribute("data-framed", "");
  if (theme === "dark") host.setAttribute("data-theme", "dark");
  if (theme === "light") host.setAttribute("data-theme", "light");
  isolateHost(host);

  // CR-131: 리치 렌더(코드 하이라이트, mermaid) 테마 판별. auto 는 OS 설정 추종.
  function resolvedTheme(): "light" | "dark" {
    if (theme === "dark") return "dark";
    if (theme === "light") return "light";
    return typeof window !== "undefined"
      && window.matchMedia?.("(prefers-color-scheme: dark)").matches
      ? "dark"
      : "light";
  }

  const mountTarget =
    typeof options.target === "string"
      ? (document.querySelector(options.target) as HTMLElement | null)
      : options.target ?? null;

  if (!framed && (display === "inline" || display === "panel") && !mountTarget) {
    throw new Error(`display='${display}' requires options.target`);
  }
  (framed ? document.body : mountTarget ?? document.body).appendChild(host);

  const shadow = host.attachShadow({ mode: "open" });
  const style = document.createElement("style");
  style.textContent = WIDGET_CSS;
  shadow.appendChild(style);
  const featureStyles = document.createElement("style");
  shadow.appendChild(featureStyles);
  // CR-202: 붙이는 앱이 준 주 색. 색이 아니면 테마 색을 그대로 쓴다
  if (options.primaryColor) {
    const probe = document.createElement("canvas").getContext("2d");
    const color = probe ? normalizeCssColor(options.primaryColor, probe) : null;
    if (color) {
      const primaryStyle = document.createElement("style");
      primaryStyle.textContent = primaryColorCss(color, options.theme?.cssVars);
      shadow.appendChild(primaryStyle);
    } else {
      console.error("[aimbase-chat] primary-color must be a CSS color");
    }
  }
  if (options.theme?.cssVars) {
    const overrides = Object.entries(options.theme.cssVars)
      .map(([k, v]) => `${k}: ${v};`)
      .join(" ");
    const overrideStyle = document.createElement("style");
    overrideStyle.textContent = `:host { ${overrides} }`;
    shadow.appendChild(overrideStyle);
  }
  const root = el("div", "root");
  root.lang = locale;
  shadow.appendChild(root);

  // ── 상태 ─────────────────────────
  let open = display !== "bubble";
  let sessionId = options.sessionId ?? genId();
  let turns: Turn[] = [];
  let busy = false;
  let live: { turn: Turn; version: AnswerVersion } | null = null;
  let draftAttachments: AttachmentDraft[] = [];
  let settings: WidgetSettings | null = null;
  let selectedModel: string | undefined = options.model;
  let thinkingOn = false;
  let titleFromServer = false;
  let titleIsDefault = true;
  let expanded = false;
  /** 왼쪽 칸을 붙여 창이 넓어져 있다(CR-194). 전용 페이지는 이것을 부모 화면에 알린다(CR-203) */
  let docked = false;
  /** 떠 있는 위젯과 옆 칸 위젯만 만든다(CR-198). 틀이 다 그려진 뒤 붙인다 */
  let windowDrag: WindowDrag | null = null;
  /** CR-203: 전용 페이지 안 떠 있는 창의 머리줄 끌기 */
  let frameDrag: FrameHeaderDrag | null = null;
  /** CR-234: 채팅 단추 끌어 옮기기. 바로 붙인 위젯은 단추를 옮기고, 전용 페이지는 부모 화면에 화면 좌표를 보낸다 */
  let bubbleMover: BubbleMover | null = null;
  let bubbleDrag: BubbleDrag | null = null;
  let pinned = true;
  let fontSize: FontSize = "medium";
  let workflowRuns = new Map<string, { stepEl: HTMLDivElement; steps: Map<string, HTMLElement> }>();
  /** 언어가 바뀌면 다시 쓸 대화 칸 글(워크플로우 진행 칸). 새 대화에서 비운다. */
  let relabelers: Array<() => void> = [];
  /** 위젯이 뜰 때 받는 것. 질문은 이것이 열린 뒤에 요청 칸을 모아 보낸다(CR-188) */
  const startup = new StartupGate();
  /** CR-194: 위젯 설정 조회. 연결을 바꾸면 마지막 조회만 쓰고 질문은 그 조회를 기다린다 */
  const settingsLoads = new LatestLoad();
  /** 위젯이 뜰 때 받는 것을 기다리는 질문을 멈춘다. 아직 보내지 않아 서버에 멈출 것이 없다 */
  let stopWaiting: (() => void) | null = null;
  /**
   * CR-246: 뜰 때 받는 것(토큰, 위젯 설정)을 시작했는지. tokenOnOpen 이면 처음 창을 열 때까지 idle 로 남아
   * 토큰과 서버 호출이 없다(BIZ-360). 처음 열 때 토큰을 받지 못했으면 idle 로 돌아가 다음에 열 때 다시 받는다
   */
  let startState: "idle" | "running" | "done" = "idle";

  // ── 틀에 등록된 것 ─────────────────────────
  const events = new Emitter<WidgetEvents>();
  const answerActions: AnswerActionSpec[] = [];
  const answerDecorators: AnswerDecoratorSpec[] = [];
  const artifactOpeners: ArtifactOpenerSpec[] = [];
  const artifactActions: ArtifactActionSpec[] = [];
  const markdownExtensions: TokenizerAndRendererExtension[] = [];
  const composerTools: Array<{ spec: ComposerToolSpec; node: HTMLElement }> = [];
  const requestFieldFns: Array<() => Record<string, unknown>> = [];
  const featureErrorTexts: Record<string, () => string> = {};
  const escapeHandlers: Array<() => boolean> = [];
  let composerMode: ComposerModeSpec | null = null;
  let titleTag: TitleTagSpec | null = null;
  /** CR-230: 있는 동안 제목 꼬리표 자리에 대신 보인다 */
  let statusTag: TitleTagSpec | null = null;
  const toolLabelers: ToolLabeler[] = [];
  /** CR-230: 위젯이 붙은 문서에서 화면 조작을 실행한다. iframe 방식이면 부모 화면이 실행하므로 쓰지 않는다 */
  let screenAgent: ScreenAgent | null = null;
  let screenKeyHold: (() => boolean) | null = null;
  /** CR-230 BIZ-336: 화면 키가 바뀐 뒤 지금 대화를 이어 가는 중. 그 대화의 질문이 403 이면 그 화면의 새 대화로 다시 뜬다 */
  let screenKeyKept = false;
  // CR-194: 함께 보는 대화
  let asker: Asker | null = null;
  let rewindGuard: ((q: QuestionView) => boolean) | null = null;
  const questionDecorators: Array<(q: QuestionView) => HTMLElement | null> = [];
  let headerNotice: (() => string) | null = null;
  /** 판 틀(Panes)이 만들어진 뒤 크게 보기를 바꾸면 왼쪽 칸을 붙일지 다시 정하게 한다 */
  let afterExpand: () => void = () => {};
  let markedInstance = createMarked(markdownExtensions);

  // ── 틀 ─────────────────────────
  let bubbleBtn: HTMLButtonElement | null = null;
  const offset = bubbleOffset(options.bubbleOffset);
  if (display === "bubble") {
    bubbleBtn = el("button", "bubble-btn");
    bubbleBtn.innerHTML = icon("chat", 24);
    bubbleBtn.setAttribute("aria-label", T.openChat);
    // 끌고 놓은 뒤 오는 누름은 창을 열지 않는다(CR-234 BIZ-339)
    bubbleBtn.addEventListener("click", (e) => {
      if (bubbleMover?.takeDragClick(e) || bubbleDrag?.takeDragClick(e)) return;
      setOpen(true);
    });
    bubbleBtn.hidden = options.bubbleButton === false;
    // 전용 페이지 안에서는 말풍선이 상자를 꽉 채우고 자리와 여백은 붙이는 앱 화면의 상자가 따른다(CR-203).
    if (framed) {
      bubbleDrag = new BubbleDrag(bubbleBtn, {
        canStart: () => !open,
        start: (down) => {
          root.classList.add("bubble-dragging");
          framed.drag("start", down.screenX, down.screenY);
        },
        move: (ev) => framed.drag("move", ev.screenX, ev.screenY),
        end: (ev) => {
          root.classList.remove("bubble-dragging");
          framed.drag("end", ev.screenX, ev.screenY);
        },
      });
    } else {
      bubbleMover = new BubbleMover(root, bubbleBtn, offset);
    }
    root.appendChild(bubbleBtn);
  }

  const backdrop = el("div", "backdrop");
  backdrop.addEventListener("click", () => setExpanded(false));
  root.appendChild(backdrop);

  // CR-177: 판은 [왼쪽 칸][대화][옆 창] 가로 배치다. 대화 쪽이 머리줄, 대화 칸, 입력칸, 메뉴를 가진다.
  const panel = el("div", `panel ${displayClass(display)} ${open ? "" : "hidden"}`);
  root.appendChild(panel);
  const main = el("div", "main");
  panel.appendChild(main);

  // 머리줄: [왼쪽 칸 여닫기] 제목 [제목 꼬리표] 새 대화, 크게 보기, 더 보기, 닫기
  const header = el("div", "hd");
  const titleWrap = el("div", "ttlwrap");
  const titleEl = el("div", "ttl", T.defaultTitle);
  const titleTagEl = el("button", "ttag");
  titleTagEl.type = "button";
  titleTagEl.hidden = true;
  titleTagEl.addEventListener("click", () => {
    const shown = statusTag ?? titleTag;
    if (shown?.onClick) guarded("title tag click", () => shown.onClick?.());
  });
  titleWrap.append(titleEl, titleTagEl);
  const newBtn = iconButton("pen", T.newConversation);
  const expandBtn = iconButton("max", T.expand);
  expandBtn.setAttribute("aria-pressed", "false");
  const moreBtn = iconButton("more", T.more);
  moreBtn.setAttribute("aria-haspopup", "menu");
  header.append(titleWrap, newBtn, expandBtn, moreBtn);
  let closeBtn: HTMLButtonElement | null = null;
  if (display === "bubble" || display === "panel") {
    closeBtn = iconButton("x", T.close);
    closeBtn.addEventListener("click", () => setOpen(false));
    header.appendChild(closeBtn);
  }
  main.appendChild(header);
  const headerNoteEl = el("div", "hd-note");
  headerNoteEl.hidden = true;
  main.appendChild(headerNoteEl);
  renderHeaderNotice();

  // 대화 칸
  const stack = el("div", "stack");
  const scrollEl = el("div", "scroll");
  const thread = el("div", "thread");
  scrollEl.appendChild(thread);
  const toBottomBtn = el("button", "tobottom");
  toBottomBtn.type = "button";
  toBottomBtn.addEventListener("click", () => scrollToBottom(true));
  stack.append(scrollEl, toBottomBtn);
  main.appendChild(stack);

  const emptyEl = el("div", "empty");
  thread.appendChild(emptyEl);

  // 입력칸: 첨부 칩, 입력 모드 표시, 글, 단추 줄([+] ... 모델, 깊게 생각하기, 마이크, 기능 단추, 전송)
  const cwrap = el("div", "cwrap");
  const comp = el("div", "comp");
  const attachmentsEl = el("div", "attachments");
  const modeEl = el("div", "cmode");
  modeEl.hidden = true;
  const textarea = document.createElement("textarea");
  textarea.rows = 1;
  const crow = el("div", "crow");
  const plusBtn = iconButton("plus", T.addFiles);
  plusBtn.setAttribute("aria-haspopup", "menu");
  const fileInput = document.createElement("input");
  fileInput.type = "file";
  fileInput.multiple = true;
  fileInput.style.display = "none";
  const modelBtn = el("button", "model");
  modelBtn.type = "button";
  modelBtn.hidden = true;
  const modelLabel = el("span");
  modelBtn.appendChild(modelLabel);
  modelBtn.insertAdjacentHTML("beforeend", icon("cdown", 12));
  const thinkBtn = iconButton("spark", T.deepThinking);
  thinkBtn.setAttribute("aria-pressed", "false");
  thinkBtn.hidden = true;
  const micBtn = iconButton("mic", T.micStart);
  micBtn.setAttribute("aria-pressed", "false");
  micBtn.hidden = true;
  const toolsEl = el("span", "ctools");
  const sendBtn = el("button", "send");
  sendBtn.type = "button";
  crow.append(plusBtn, fileInput, el("span", "sp"), modelBtn, thinkBtn, micBtn, toolsEl, sendBtn);
  comp.append(attachmentsEl, modeEl, textarea, crow);
  cwrap.appendChild(comp);
  main.appendChild(cwrap);

  const modelPop = el("div", "pop");
  modelPop.style.bottom = "56px";
  modelPop.style.right = "12px";
  main.appendChild(modelPop);

  const plusMenu = new Menu(plusBtn, main, "above-start");
  const moreMenu = new Menu(moreBtn, main, "below-end");
  plusMenu.onBeforeOpen = () => {
    moreMenu.close();
    modelPop.classList.remove("on");
  };
  moreMenu.onBeforeOpen = () => {
    plusMenu.close();
    modelPop.classList.remove("on");
  };
  plusMenu.addItem({
    id: "upload-files",
    order: 10,
    group: 0,
    icon: icon("attach"),
    label: () => T.uploadFiles,
    hint: () => T.uploadFilesHint,
    onSelect: () => fileInput.click(),
  });

  const panes = new Panes({
    panel,
    main,
    header,
    setExpanded: (v) => setExpanded(v),
    canDock: () => display === "bubble" && !expanded,
    viewportWidth: framed?.viewportWidth ? () => framed.viewportWidth!() : undefined,
    dockChanged: (v) => {
      docked = v;
      windowDrag?.setDocked(v);
      reportFrame();
    },
    closeLabel: () => T.close,
    iconButton: (html, label) => htmlButton(html, label),
    leftToggleIcon: icon("panelLeft"),
    closeIcon: icon("x"),
  });

  afterExpand = () => panes.refresh();

  // 칸 안 위젯은 붙이는 앱의 칸 크기를 따르므로 옮기거나 크기를 바꾸지 않는다(CR-198).
  // 전용 페이지 안에서는 부모 화면이 상자를 옮기고 크기를 바꾼다(CR-203).
  if (framed) {
    if (display === "bubble") frameDrag = new FrameHeaderDrag(header, framed.drag.bind(framed), () => open && !expanded);
  } else if (display === "bubble" || display === "panel") {
    windowDrag = new WindowDrag({
      mode: display === "bubble" ? "floating" : "side",
      root,
      panel,
      header,
      defaultFloating: bubbleMover ? (vp) => windowBesideBubble(bubbleMover!.rect(vp), vp) : undefined,
    });
    windowDrag.setExpanded(expanded);
    windowDrag.setOpen(open);
  }

  const toast = el("div", "toast");
  panel.appendChild(toast);

  framed?.attach?.({ setExpanded: (v) => setExpanded(v), viewportChanged: () => panes.refresh() });
  reportFrame();

  // CR-060: 녹음 오버레이
  const recordingOverlay = el("div", "recording-overlay hidden");
  recordingOverlay.setAttribute("role", "status");
  recordingOverlay.setAttribute("aria-live", "polite");
  const wave = el("span", "rec-wave", "▁▃▅▇▅▃▁");
  const timer = el("span", "rec-timer", "0:00");
  const cancelRec = el("button", "btn");
  cancelRec.type = "button";
  const stopRec = el("button", "btn pri");
  stopRec.type = "button";
  recordingOverlay.append(wave, timer, cancelRec, stopRec);
  panel.appendChild(recordingOverlay);

  // ── 클라이언트 ─────────────────────────
  const tokens = new TokenStore(options.authResolver, options.on?.onTokenExpiring);
  const chat = new ChatClient(tokens);
  const workflow = new WorkflowClient(tokens);
  const attachments = new AttachmentClient(tokens);
  const api = new WidgetApi(tokens, options.baseUrl);

  // ── 공통 동작 ─────────────────────────
  function setOpen(v: boolean): void {
    if (open === v) return;
    open = v;
    panel.classList.toggle("hidden", !v);
    if (!v) setExpanded(false);
    windowDrag?.setOpen(v);
    reportFrame();
    events.emit("panelToggle", { open: v });
    if (v) begin();
  }

  function setExpanded(v: boolean): void {
    expanded = v;
    panel.classList.toggle("expanded", v);
    backdrop.classList.toggle("on", v);
    expandBtn.innerHTML = icon(v ? "min" : "max");
    expandBtn.setAttribute("aria-pressed", String(v));
    // 붙여 둔 자리를 먼저 떼야 판이 크게 보기 폭이 되고, 그 폭으로 칸을 붙일지 다시 정한다.
    windowDrag?.setExpanded(v);
    afterExpand();
    reportFrame();
  }

  /** CR-203: 부모 화면이 상자를 그 상태에 맞추게 알린다. 닫힌 떠 있는 창은 버블 단추만 상자를 채운다 */
  function reportFrame(): void {
    if (!framed) return;
    bubbleBtn?.classList.toggle("off", open);
    panel.classList.toggle("movable", display === "bubble" && open && !expanded);
    framed.stateChanged({ open, expanded, docked });
  }

  function applyFontSize(size: FontSize): void {
    fontSize = size;
    host.setAttribute("data-font-size", size);
  }

  function closePops(): boolean {
    const wasOpen = plusMenu.isOpen() || moreMenu.isOpen() || modelPop.classList.contains("on");
    plusMenu.close();
    moreMenu.close();
    modelPop.classList.remove("on");
    return wasOpen;
  }

  let toastTimer: ReturnType<typeof setTimeout> | null = null;
  function showToast(text: string): void {
    toast.textContent = text;
    toast.classList.add("on");
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toast.classList.remove("on"), 1600);
  }

  function setTitle(text: string): void {
    titleEl.textContent = text;
    titleEl.title = text;
    titleIsDefault = false;
  }

  function setDefaultTitle(): void {
    setTitle(T.defaultTitle);
    titleIsDefault = true;
  }

  function renderTitleTag(): void {
    const tag = statusTag ?? titleTag;
    titleTagEl.innerHTML = "";
    titleTagEl.hidden = !tag;
    if (!tag) return;
    if (tag.icon) {
      const ic = el("span", "ttag-ic");
      ic.innerHTML = tag.icon;
      titleTagEl.appendChild(ic);
    }
    titleTagEl.appendChild(el("span", "", tag.text));
    titleTagEl.title = tag.text;
    titleTagEl.disabled = !tag.onClick;
  }

  function nearBottom(): boolean {
    return scrollEl.scrollHeight - scrollEl.scrollTop - scrollEl.clientHeight < PIN_THRESHOLD_PX;
  }

  function scrollToBottom(force = false): void {
    if (force) pinned = true;
    if (pinned) {
      scrollEl.scrollTop = scrollEl.scrollHeight;
      toBottomBtn.classList.remove("on");
    } else {
      toBottomBtn.classList.add("on");
    }
  }

  scrollEl.addEventListener("scroll", () => {
    pinned = nearBottom();
    if (pinned) toBottomBtn.classList.remove("on");
  });

  function appendNotice(text: string): void {
    thread.appendChild(el("div", "notice", text));
    scrollToBottom();
  }

  /** CR-177: 기능이 대화 칸에 남기는 회색 안내 줄. 오류 줄과 구분한다. */
  function appendInfo(text: string, action?: { label: string; run: () => void }): void {
    emptyEl.remove();
    const line = el("div", "notice info", text);
    if (action) {
      const b = el("button", "btn notice-act", action.label);
      b.type = "button";
      b.addEventListener("click", () => {
        line.remove();
        if (!turns.length && thread.childElementCount === 0) thread.appendChild(emptyEl);
        guarded("notice action", action.run);
      });
      line.appendChild(b);
    }
    thread.appendChild(line);
    scrollToBottom();
  }

  function renderHeaderNotice(): void {
    const text = headerNoticeText(options.headerNotice, locale, () =>
      headerNotice ? guarded("header notice", headerNotice) : undefined,
    );
    headerNoteEl.textContent = text ?? "";
    headerNoteEl.hidden = !text;
  }

  function questionView(turn: Turn): QuestionView {
    return {
      sessionId,
      turnId: latestVersion(turn)?.turnId,
      asker: turn.asker,
      last: turns[turns.length - 1] === turn,
    };
  }

  function latestVersion(turn: Turn): AnswerVersion | undefined {
    return turn.versions[turn.versions.length - 1];
  }

  /** CR-194: 질문 수정과 다시 생성을 둘지. 기능이 정하지 않았으면 둔다. */
  function rewindAllowed(turn: Turn): boolean {
    if (!rewindGuard) return true;
    const guard = rewindGuard;
    return guarded("rewind guard", () => guard(questionView(turn))) === true;
  }

  /** 오류 코드를 글로 바꾼다. 위젯 본체 문구, 기능이 더한 문구 순으로 찾는다. */
  function codeText(code: string | undefined): string | undefined {
    if (!code) return undefined;
    return T.errors[code] ?? guarded(`error text ${code}`, () => featureErrorTexts[code]?.());
  }

  function errorText(e: unknown): string {
    if (e instanceof WidgetApiError) {
      // CR-205: 채팅 분당 요청 한도(429)는 서버가 준 남은 초를 문구에 넣는다. 초가 없으면 코드의 문구다.
      if (e.code === "chat_rate_limited" && e.retryAfterSeconds !== undefined) {
        return T.chatRateLimited(e.retryAfterSeconds);
      }
      return codeText(e.code) ?? e.code;
    }
    return (e as Error)?.message ?? String(e);
  }

  function setBusy(v: boolean): void {
    busy = v;
    panel.classList.toggle("busy", v);
    updateSendButton();
  }

  function updateSendButton(): void {
    if (busy) {
      sendBtn.innerHTML = icon("stop", 14);
      setLabel(sendBtn, T.stop);
      sendBtn.disabled = false;
      return;
    }
    sendBtn.innerHTML = icon("up");
    setLabel(sendBtn, T.send);
    const hasUploading = draftAttachments.some((a) => a.status === "uploading");
    const hasText = textarea.value.trim().length > 0;
    const hasReady = draftAttachments.some((a) => a.status === "ready");
    sendBtn.disabled = hasUploading || (!hasText && !hasReady);
  }

  function autosize(ta: HTMLTextAreaElement): void {
    ta.style.height = "auto";
    ta.style.height = `${Math.min(ta.scrollHeight, TEXTAREA_MAX_PX)}px`;
  }

  function renderEmpty(): void {
    emptyEl.innerHTML = "";
    emptyEl.appendChild(el("h3", "", pickText(options.emptyTitle, locale) || T.defaultEmptyTitle));
    const subtitle = pickText(options.emptySubtitle, locale);
    if (subtitle) emptyEl.appendChild(el("p", "", subtitle));
    const suggestions = pickList(options.suggestions, locale)
      .filter((s) => typeof s === "string" && s.trim())
      .slice(0, MAX_SUGGESTIONS);
    if (!suggestions.length) return;
    const sugs = el("div", "sugs");
    for (const s of suggestions) {
      const b = el("button", "sug", s);
      b.type = "button";
      b.addEventListener("click", () => void sendMessage(s));
      sugs.appendChild(b);
    }
    emptyEl.appendChild(sugs);
  }

  // ── 입력 모드와 기능 단추 ─────────────────────────
  function renderMode(): void {
    modeEl.innerHTML = "";
    modeEl.hidden = !composerMode;
    if (!composerMode) return;
    const pill = el("span", "cmode-pill");
    if (composerMode.icon) {
      const ic = el("span", "cmode-ic");
      ic.innerHTML = composerMode.icon;
      pill.appendChild(ic);
    }
    pill.appendChild(el("span", "", guarded("mode label", () => composerMode?.label()) ?? ""));
    const x = iconButton("x", T.close, "sm");
    x.addEventListener("click", () => clearMode());
    pill.appendChild(x);
    modeEl.appendChild(pill);
  }

  function setMode(spec: ComposerModeSpec): void {
    if (composerMode && composerMode.id !== spec.id) {
      const prev = composerMode;
      guarded(`mode ${prev.id} onClear`, () => prev.onClear?.());
    }
    composerMode = spec;
    renderMode();
  }

  function clearMode(): void {
    if (!composerMode) return;
    const prev = composerMode;
    composerMode = null;
    renderMode();
    guarded(`mode ${prev.id} onClear`, () => prev.onClear?.());
  }

  function addComposerTool(spec: ComposerToolSpec): void {
    const node = guarded(`composer tool ${spec.id}`, () => spec.render());
    if (!node) return;
    composerTools.push({ spec, node });
    composerTools.sort((a, b) => a.spec.order - b.spec.order);
    for (const t of composerTools) toolsEl.appendChild(t.node);
  }

  /**
   * 기능이 더한 칸, 입력 모드 칸, 이번에 보내며 준 칸 순으로 합친다. 뒤가 앞을 덮는다.
   * 입력 모드 칸은 보내기를 누른 때 것을 받는다. 위젯이 뜰 때 받는 것을 기다리는 동안 모드가 바뀔 수 있다.
   */
  function collectRequestFields(modeFields: Record<string, unknown>, body?: Record<string, unknown>): Record<string, unknown> {
    const out: Record<string, unknown> = {};
    for (const fn of requestFieldFns) Object.assign(out, guarded("request fields", fn) ?? {});
    Object.assign(out, modeFields);
    if (body) Object.assign(out, body);
    return out;
  }

  function collectModeFields(): Record<string, unknown> {
    const mode = composerMode;
    if (!mode) return {};
    return guarded(`mode ${mode.id} requestFields`, () => mode.requestFields()) ?? {};
  }

  function collectRenderFeatures(): string[] {
    const names = new Set<string>();
    for (const d of answerDecorators) for (const n of d.renderFeatures ?? []) names.add(n);
    return [...names];
  }

  // ── 모델과 깊게 생각하기 ─────────────────────────
  function modelLabelOf(id?: string): string {
    if (!id) return "";
    const list = settings?.models ?? [];
    const exact = list.find((m) => m.id === id);
    if (exact) return exact.label || exact.id;
    const tail = id.includes("/") ? id.slice(id.lastIndexOf("/") + 1) : id;
    const loose = list.find((m) => m.id === tail || m.id.endsWith(`/${tail}`));
    return loose ? loose.label || loose.id : id;
  }

  function renderModelControls(): void {
    const models = settings?.models ?? [];
    modelBtn.hidden = models.length < 2;
    modelBtn.setAttribute("aria-label", T.model);
    modelLabel.textContent = modelLabelOf(selectedModel);
    modelPop.innerHTML = "";
    for (const m of models) {
      const item = el("button", "mi");
      item.type = "button";
      item.appendChild(el("span", "", m.label || m.id));
      if (m.id === selectedModel) {
        const mark = el("span", "mk");
        mark.innerHTML = icon("check", 14);
        item.appendChild(mark);
      }
      item.addEventListener("click", () => {
        closePops();
        selectModel(m.id, true);
      });
      modelPop.appendChild(item);
    }
    thinkBtn.hidden = !settings?.thinking_supported;
    setLabel(thinkBtn, T.deepThinking);
    thinkBtn.setAttribute("aria-pressed", String(thinkingOn));
  }

  /** byUser 는 사람이 단추로 바꾼 것. 기능이 ctx 로 바꾼 것은 modelChange 를 보내지 않는다. */
  function selectModel(id: string, byUser: boolean): boolean {
    if (!(settings?.models ?? []).some((m) => m.id === id)) return false;
    selectedModel = id;
    renderModelControls();
    if (byUser) events.emit("modelChange", { model: selectedModel, thinking: thinkingOn });
    return true;
  }

  function setThinking(on: boolean, byUser: boolean): boolean {
    if (!settings?.thinking_supported) return false;
    thinkingOn = on;
    renderModelControls();
    if (byUser) events.emit("modelChange", { model: selectedModel, thinking: thinkingOn });
    return true;
  }

  modelBtn.addEventListener("click", (e) => {
    e.stopPropagation();
    const willOpen = !modelPop.classList.contains("on");
    closePops();
    modelPop.classList.toggle("on", willOpen);
  });
  thinkBtn.addEventListener("click", () => void setThinking(!thinkingOn, true));
  modelPop.addEventListener("click", (e) => e.stopPropagation());
  panel.addEventListener("click", () => closePops());
  expandBtn.addEventListener("click", () => setExpanded(!expanded));
  newBtn.addEventListener("click", () => void startNewConversation());

  function applySettings(s: WidgetSettings): void {
    settings = s;
    const ids = s.models.map((m) => m.id);
    if (!selectedModel || !ids.includes(selectedModel)) selectedModel = s.default_model;
    thinkingOn = s.thinking_default === true;
    fileInput.accept = (s.attachments?.accept ?? []).map((ext) => `.${ext}`).join(",");
  }

  /** CR-194: 지금 묻는 곳. 붙은 뒤 속성이 바뀌면 다음 요청부터 따른다 */
  function target(): ConnectionTarget {
    return { connectionId: options.connectionId, connectionGroupId: options.connectionGroupId };
  }

  function loadSettings(): Promise<void> {
    return settingsLoads.run(async (isLatest) => {
      try {
        const s = await api.settings(target(), locale);
        if (!isLatest()) return;
        applySettings(s);
      } catch (e) {
        if (!isLatest()) return;
        // 설정을 못 읽어도 대화는 된다. 붙이는 앱이 준 모델(또는 auto)로 묻는다. 앞 연결에서 고른 모델은 이 연결이 받지 않을 수 있다.
        settings = null;
        selectedModel = options.model;
        options.on?.onError?.(e as Error);
      }
      renderModelControls();
      if (settings) events.emit("settingsLoaded", settings);
    });
  }

  /** 화면 언어를 바꾸면 평가 이유 이름만 그 언어로 다시 받는다. 못 받으면 앞 이름을 그대로 쓴다. */
  async function reloadSettingsFor(asked: Locale): Promise<void> {
    // CR-246: 받기 시작하기 전이면 처음 열 때 이 언어로 받는다
    if (startState === "idle") return;
    const sameTarget = settingsLoads.mark();
    try {
      const s = await api.settings(target(), asked);
      if (asked !== locale || !sameTarget()) return;
      if (settings) settings.feedback_reasons = s.feedback_reasons;
      else applySettings(s);
      renderModelControls();
      if (settings) events.emit("settingsLoaded", settings);
    } catch {
      // 평가 이유 이름은 앞 언어로 남는다.
    }
  }

  // ── 화면 언어 ─────────────────────────
  function setLocale(next: Locale): void {
    storeLocale(next);
    if (next === locale) return;
    locale = next;
    T = CORE[locale];
    root.lang = locale;
    closePops();
    relabel();
    panes.relabel();
    events.emit("localeChange", { locale });
    refreshMenus();
    void reloadSettingsFor(locale);
  }

  /** 위젯 본체가 그린 글을 지금 언어로 다시 쓴다. 지난 오류 줄은 그때 언어로 남긴다. */
  function relabel(): void {
    if (bubbleBtn) bubbleBtn.setAttribute("aria-label", T.openChat);
    if (titleIsDefault) setDefaultTitle();
    setLabel(newBtn, T.newConversation);
    setLabel(expandBtn, T.expand);
    setLabel(moreBtn, T.more);
    if (closeBtn) setLabel(closeBtn, T.close);
    setLabel(plusBtn, T.addFiles);
    textarea.placeholder = T.placeholder;
    toBottomBtn.innerHTML = `${icon("arrowdown", 14)}<span>${T.toBottom}</span>`;
    cancelRec.textContent = T.cancel;
    cancelRec.setAttribute("aria-label", T.recCancel);
    stopRec.textContent = `■ ${T.recStop}`;
    stopRec.setAttribute("aria-label", T.recStopTitle);
    setRecState(recState);
    renderEmpty();
    renderHeaderNotice();
    renderModelControls();
    renderMode();
    renderChips();
    updateSendButton();
    turns.forEach((turn, i) => {
      for (const v of turn.versions) v.feedbackOpen = false;
      renderUser(turn, i);
      renderAnswer(turn);
    });
    for (const fn of relabelers) guarded("relabel", fn);
  }

  function refreshMenus(): void {
    plusMenu.refreshButton();
    moreMenu.refreshButton();
  }

  // ── 질문과 답 그리기 ─────────────────────────
  function makeFold(label: string, liveNow: boolean): { wrap: HTMLDivElement; btn: HTMLButtonElement; label: HTMLSpanElement; body: HTMLDivElement } {
    const wrap = el("div");
    const btn = el("button", `fold${liveNow ? " live" : ""}`);
    btn.type = "button";
    const cv = el("span", "cv");
    cv.innerHTML = icon("cright", 12);
    const lbl = el("span", "lbl", label);
    btn.append(cv, lbl);
    const body = el("div", "foldbody");
    btn.addEventListener("click", () => {
      btn.classList.toggle("open");
      body.classList.toggle("open");
    });
    wrap.append(btn, body);
    return { wrap, btn, label: lbl, body };
  }

  function toolRow(step: ToolStep): HTMLDivElement {
    const row = el("div", "trow");
    row.appendChild(el("span", `dot${step.status === "running" ? " run" : step.status === "failed" ? " fail" : ""}`));
    const label = toolLabel(step);
    row.appendChild(el("span", "tn", label?.name ?? prettyToolName(step.name)));
    const arg = label?.arg ?? step.arg;
    if (arg) row.appendChild(el("span", "ta", arg));
    const hideOutput = label?.hideOutput === true && step.status !== "failed";
    if (step.output && !hideOutput) row.appendChild(el("span", "to", step.output));
    return row;
  }

  /** CR-230: 기능이 정한 도구 줄 이름. 그릴 때마다 물어 지금 언어로 보인다 */
  function toolLabel(step: ToolStep): ToolLabel | null {
    for (const labeler of toolLabelers) {
      const label = guarded("tool label", () => labeler(step.name, step.input));
      if (label) return label;
    }
    return null;
  }

  function renderUser(turn: Turn, index: number): void {
    const u = turn.userEl;
    u.innerHTML = "";
    if (questionDecorators.length) {
      const q = questionView(turn);
      for (const render of questionDecorators) {
        const node = guarded("question decorator", () => render(q));
        if (node) u.appendChild(node);
      }
    }
    const bub = el("div", "bub");
    if (turn.question) bub.appendChild(el("div", "q-text", turn.question));
    for (const name of turn.attachmentNames) {
      const row = el("div", "q-att");
      row.title = T.attachmentLabel(name);
      const mark = el("span", "q-att-icon");
      mark.innerHTML = groupIcon(groupOf(name), 13);
      row.append(mark, el("span", "q-att-name", name));
      bub.appendChild(row);
    }
    u.appendChild(bub);
    const acts = el("div", "acts");
    const editable = latestSeq(turn) !== undefined && rewindAllowed(turn);
    if (editable) {
      const editBtn = iconButton("pencil", T.edit, "sm needs-idle");
      editBtn.addEventListener("click", () => beginEdit(index));
      acts.appendChild(editBtn);
    }
    acts.appendChild(el("span", "time", formatTime(turn.askedAt)));
    u.appendChild(acts);
  }

  function latestSeq(turn: Turn): number | undefined {
    return turn.versions[turn.versions.length - 1]?.turnSeq;
  }

  function buildTurn(question: string, attachmentNames: string[], payload: Turn["attachments"], requestBody: Record<string, unknown>): Turn {
    const wrap = el("div");
    wrap.style.display = "contents";
    const userEl = el("div", "u");
    const answerEl = el("div", "a");
    wrap.append(userEl, answerEl);
    return {
      question,
      attachmentNames,
      attachments: payload,
      askedAt: new Date(),
      requestBody,
      versions: [],
      shown: 0,
      el: wrap,
      userEl,
      answerEl,
      view: buildAnswerShell(answerEl),
    };
  }

  function buildAnswerShell(answerEl: HTMLDivElement): TurnView {
    answerEl.innerHTML = "";
    const view: TurnView = {
      folds: el("div"),
      body: el("div", "abody"),
      seg: null,
      extras: el("div"),
      acts: el("div", "aacts"),
      feedback: el("div"),
      followUps: el("div", "fups"),
    };
    answerEl.append(view.folds, view.body, view.extras, view.acts, view.feedback, view.followUps);
    return view;
  }

  /** CR-177: 기능에 주는 응답 보기. */
  function answerView(turn: Turn, v: AnswerVersion): AnswerView {
    const isLastTurn = turns[turns.length - 1] === turn;
    return {
      sessionId,
      turnId: v.turnId,
      turnSeq: v.turnSeq,
      question: turn.question,
      text: v.text,
      model: v.model,
      citations: v.citations,
      artifacts: v.artifacts,
      stopped: v.stopped,
      error: v.error,
      errorCode: v.errorCode,
      latest: isLastTurn && turn.versions[turn.versions.length - 1] === v,
      at: v.at,
      requestBody: turn.requestBody,
      extra: v.extra,
    };
  }

  function rich(target: HTMLElement, markdown: string): void {
    renderRichInto(target, markdown, { theme: resolvedTheme(), labels: T.rich, marked: markedInstance });
  }

  /** 보이는 판의 답을 처음부터 다시 그린다. 스트리밍이 끝났거나 판을 넘겼을 때, 언어를 바꿨을 때 쓴다. */
  function renderAnswer(turn: Turn): void {
    const v = turn.versions[turn.shown];
    turn.view = buildAnswerShell(turn.answerEl);
    const view = turn.view;
    if (!v) return;

    if (v.thinkingText) {
      const sec = v.thinkingMs !== null ? Math.max(1, Math.round(v.thinkingMs / 1000)) : null;
      const fold = makeFold(sec !== null ? T.thoughtFor(sec) : T.thinking, v.live && v.thinkingMs === null);
      fold.body.textContent = v.thinkingText;
      view.folds.appendChild(fold.wrap);
      view.thinkingFold = fold;
    }
    if (v.tools.length) {
      const fold = makeFold(v.live ? T.toolsWorking : T.toolsUsed(v.tools.length), v.live);
      for (const step of v.tools) fold.body.appendChild(toolRow(step));
      view.folds.appendChild(fold.wrap);
      view.toolsFold = fold;
    }

    if (v.live) renderLiveBody(view, v);
    else renderFinalBody(turn, view, v);
    if (v.stopped) view.body.after(el("div", "note", T.stopped));
    if (v.error) view.body.after(el("div", "note error", T.requestFailed(v.error)));

    if (v.citations.length) view.extras.appendChild(citationChips(v.citations));
    if (v.artifacts.length) view.extras.appendChild(artifactChips(turn, v));

    if (!v.live) renderActions(turn);
    renderFollowUps(turn);
  }

  /** 도는 중: 받은 글은 원문 그대로, 기능이 끼운 요소는 끼운 자리에 둔다. */
  function renderLiveBody(view: TurnView, v: AnswerVersion): void {
    let start = 0;
    for (const m of v.mounts) {
      const piece = v.text.slice(start, m.at);
      if (piece) view.body.appendChild(el("div", "md raw", piece));
      view.body.appendChild(m.el);
      start = m.at;
    }
    const seg = el("div", "md raw caret");
    seg.textContent = v.text.slice(start);
    view.body.appendChild(seg);
    view.seg = seg;
  }

  /** 끝난 답: 끼운 요소 사이의 글 조각마다 마크다운으로 그리고 기능의 손질을 부른다. */
  function renderFinalBody(turn: Turn, view: TurnView, v: AnswerVersion): void {
    view.seg = null;
    const pieces: Array<{ text: string; after: HTMLElement | null }> = [];
    let start = 0;
    for (const m of v.mounts) {
      pieces.push({ text: v.text.slice(start, m.at), after: m.el });
      start = m.at;
    }
    pieces.push({ text: v.text.slice(start), after: null });
    const av = answerView(turn, v);
    const decorators = byOrder(answerDecorators);
    const decorate = (seg: HTMLElement) => {
      for (const d of decorators) guarded(`decorator ${d.id}`, () => d.decorate(seg, av));
    };
    for (const piece of pieces) {
      if (piece.text.trim()) {
        const seg = el("div", "md");
        rich(seg, piece.text);
        view.body.appendChild(seg);
        decorate(seg);
      }
      if (piece.after) view.body.appendChild(piece.after);
    }
    // 글 없이 끝난 답(그림만 만든 답 등)도 기능이 그릴 자리를 받는다.
    if (!v.text.trim() && !v.error) {
      const seg = el("div", "md");
      view.body.appendChild(seg);
      decorate(seg);
    }
  }

  /** CR-177: 기능이 도는 중인 응답의 지금 위치에 요소를 끼운다. 뒤 글은 그 아래로 이어진다. */
  function mountInto(turn: Turn, v: AnswerVersion, node: HTMLElement): boolean {
    if (!v.live || live?.version !== v) return false;
    v.mounts.push({ at: v.text.length, el: node });
    if (turn.versions[turn.shown] === v) {
      const view = turn.view;
      view.seg?.classList.remove("caret");
      if (view.seg && !view.seg.textContent) view.seg.remove();
      view.body.appendChild(node);
      const seg = el("div", "md raw caret");
      view.body.appendChild(seg);
      view.seg = seg;
      scrollToBottom();
    }
    return true;
  }

  function renderActions(turn: Turn): void {
    const v = turn.versions[turn.shown];
    const acts = turn.view.acts;
    acts.innerHTML = "";
    if (!v || v.live) return;

    if (v.text) {
      const copyBtn = iconButton("copy", T.copy, "sm");
      copyBtn.addEventListener("click", () => void copyAnswer(v.text));
      acts.appendChild(copyBtn);
    }

    const isLastTurn = turns[turns.length - 1] === turn;
    const isLatest = turn.shown === turn.versions.length - 1;
    if (isLastTurn && isLatest && v.turnSeq !== undefined && rewindAllowed(turn)) {
      const regenBtn = iconButton("redo", T.regenerate, "sm needs-idle");
      regenBtn.addEventListener("click", () => void regenerate(turn));
      acts.appendChild(regenBtn);
    } else if (isLastTurn && isLatest && v.rejected) {
      // 거절된 요청은 서버에 남은 것이 없어 같은 질문을 그대로 다시 보내도 겹치지 않는다.
      const retryBtn = el("button", "btn needs-idle", T.retry);
      retryBtn.type = "button";
      retryBtn.addEventListener("click", () => void retry(turn));
      acts.appendChild(retryBtn);
    }

    if (turn.versions.length > 1) {
      const vn = el("span", "vn");
      const prev = iconButton("cleft", T.prevVersion, "sm");
      prev.disabled = turn.shown === 0 || busy;
      prev.addEventListener("click", () => showVersion(turn, turn.shown - 1));
      const next = iconButton("cright", T.nextVersion, "sm");
      next.disabled = turn.shown === turn.versions.length - 1 || busy;
      next.addEventListener("click", () => showVersion(turn, turn.shown + 1));
      vn.append(prev, el("span", "", `${turn.shown + 1}/${turn.versions.length}`), next);
      acts.appendChild(vn);
    }

    if (v.turnId) {
      const like = iconButton("like", T.like, "sm");
      like.setAttribute("aria-pressed", String(v.rating === "UP"));
      like.addEventListener("click", () => void rateUp(turn, v));
      const dislike = iconButton("dislike", T.dislike, "sm");
      dislike.setAttribute("aria-pressed", String(v.rating === "DOWN" || v.feedbackOpen));
      dislike.addEventListener("click", () => void rateDown(turn, v));
      acts.append(like, dislike);
    }

    if (answerActions.length) {
      const av = answerView(turn, v);
      for (const a of byOrder(answerActions)) {
        const node = guarded(`answer action ${a.id}`, () => a.render(av));
        if (node) acts.appendChild(node);
      }
    }

    acts.appendChild(el("span", "time", formatTime(v.at)));
    if (v.model) acts.appendChild(el("span", "mdl", modelLabelOf(v.model)));
  }

  function renderFollowUps(turn: Turn): void {
    const box = turn.view.followUps;
    box.innerHTML = "";
    const v = turn.versions[turn.shown];
    const isLastTurn = turns[turns.length - 1] === turn;
    if (!v || !isLastTurn || turn.shown !== turn.versions.length - 1 || busy) return;
    for (const q of v.followUps) {
      const b = el("button", "fup");
      b.type = "button";
      const ar = el("span", "ar");
      ar.innerHTML = icon("cright", 12);
      b.append(ar, el("span", "", q));
      b.addEventListener("click", () => void sendMessage(q));
      box.appendChild(b);
    }
  }

  function showVersion(turn: Turn, index: number): void {
    if (busy || index < 0 || index >= turn.versions.length) return;
    turn.shown = index;
    renderAnswer(turn);
  }

  async function copyAnswer(text: string): Promise<void> {
    if (await copyText(text, shadow)) {
      showToast(T.copied);
      return;
    }
    showToast(T.copyFailed);
    options.on?.onError?.(new Error("clipboard copy failed"));
  }

  // ── 평가 ─────────────────────────
  async function rateUp(turn: Turn, v: AnswerVersion): Promise<void> {
    if (!v.turnId) return;
    turn.view.feedback.innerHTML = "";
    try {
      if (v.rating === "UP") {
        await api.deleteFeedback(v.turnId);
        v.rating = undefined;
      } else {
        await api.saveFeedback({ sessionId, turnId: v.turnId, rating: "UP" });
        v.rating = "UP";
        v.feedbackOpen = false;
      }
    } catch (e) {
      showToast(T.feedbackFailed);
      options.on?.onError?.(e as Error);
    }
    renderActions(turn);
  }

  async function rateDown(turn: Turn, v: AnswerVersion): Promise<void> {
    if (!v.turnId) return;
    if (v.rating === "DOWN") {
      try {
        await api.deleteFeedback(v.turnId);
        v.rating = undefined;
      } catch (e) {
        showToast(T.feedbackFailed);
        options.on?.onError?.(e as Error);
      }
      closeFeedbackForm(turn, v);
      return;
    }
    if (v.feedbackOpen) {
      closeFeedbackForm(turn, v);
      return;
    }
    openFeedbackForm(turn, v);
  }

  function closeFeedbackForm(turn: Turn, v: AnswerVersion): void {
    v.feedbackOpen = false;
    turn.view.feedback.innerHTML = "";
    renderActions(turn);
  }

  function openFeedbackForm(turn: Turn, v: AnswerVersion): void {
    v.feedbackOpen = true;
    renderActions(turn);
    const box = el("div", "fb");
    box.appendChild(el("div", "fq", T.feedbackQuestion));
    const picked = new Set<string>();
    const reasons = settings?.feedback_reasons ?? [];
    if (reasons.length) {
      const chips = el("div", "fc");
      chips.setAttribute("aria-label", T.reason);
      for (const r of reasons) {
        const c = el("button", "chipb", r.label);
        c.type = "button";
        c.addEventListener("click", () => {
          if (picked.has(r.code)) picked.delete(r.code);
          else picked.add(r.code);
          c.classList.toggle("on", picked.has(r.code));
        });
        chips.appendChild(c);
      }
      box.appendChild(chips);
    }
    const input = el("input");
    input.type = "text";
    input.placeholder = T.comment;
    input.setAttribute("aria-label", T.comment);
    const maxChars = settings?.feedback_comment_max_chars ?? DEFAULT_COMMENT_MAX;
    const tooLong = el("div", "warn", T.commentTooLong(maxChars));
    tooLong.hidden = true;
    box.append(input, tooLong);
    const eb = el("div", "eb");
    const cancel = el("button", "btn", T.close);
    cancel.type = "button";
    cancel.addEventListener("click", () => closeFeedbackForm(turn, v));
    const submit = el("button", "btn pri", T.send);
    submit.type = "button";
    input.addEventListener("input", () => {
      const over = input.value.length > maxChars;
      tooLong.hidden = !over;
      submit.disabled = over;
    });
    input.addEventListener("keydown", (e) => {
      // eslint-disable-next-line @typescript-eslint/no-explicit-any
      if ((e as any).isComposing || e.keyCode === 229) return;
      if (e.key === "Enter" && !submit.disabled) submit.click();
    });
    submit.addEventListener("click", async () => {
      if (!v.turnId || input.value.length > maxChars) return;
      submit.disabled = true;
      try {
        await api.saveFeedback({
          sessionId,
          turnId: v.turnId,
          rating: "DOWN",
          reasonCodes: [...picked],
          comment: input.value.trim() || undefined,
        });
        v.rating = "DOWN";
        closeFeedbackForm(turn, v);
        showToast(T.feedbackSent);
      } catch (e) {
        submit.disabled = false;
        showToast(T.feedbackFailed);
        options.on?.onError?.(e as Error);
      }
    });
    eb.append(cancel, submit);
    box.appendChild(eb);
    turn.view.feedback.innerHTML = "";
    turn.view.feedback.appendChild(box);
    input.focus();
    scrollToBottom();
  }

  // ── 질문 수정 ─────────────────────────
  function beginEdit(index: number): void {
    if (busy) return;
    const turn = turns[index];
    const seq = latestSeq(turn);
    if (!turn || seq === undefined) return;
    const u = turn.userEl;
    u.innerHTML = "";
    const box = el("div", "edit");
    const ta = document.createElement("textarea");
    ta.value = turn.question;
    box.appendChild(ta);
    if (index < turns.length - 1) box.appendChild(el("div", "warn", T.editWarning));
    const eb = el("div", "eb");
    const cancel = el("button", "btn", T.cancel);
    cancel.type = "button";
    cancel.addEventListener("click", () => renderUser(turn, index));
    const submit = el("button", "btn pri", T.send);
    submit.type = "button";
    const commit = () => {
      const text = ta.value.trim();
      if (!text && turn.attachments.length === 0) return;
      void submitEdit(index, text);
    };
    submit.addEventListener("click", commit);
    ta.addEventListener("keydown", (e) => {
      // eslint-disable-next-line @typescript-eslint/no-explicit-any
      if ((e as any).isComposing || e.keyCode === 229) return;
      if (e.key === "Enter" && !e.shiftKey) {
        e.preventDefault();
        commit();
      } else if (e.key === "Escape") {
        e.stopPropagation();
        renderUser(turn, index);
      }
    });
    ta.addEventListener("input", () => autosize(ta));
    eb.append(cancel, submit);
    box.appendChild(eb);
    u.appendChild(box);
    autosize(ta);
    ta.focus();
    ta.setSelectionRange(ta.value.length, ta.value.length);
  }

  async function submitEdit(index: number, text: string): Promise<void> {
    if (busy) return;
    const turn = turns[index];
    const seq = latestSeq(turn);
    if (seq === undefined) return;
    const removed = turns.splice(index + 1);
    const before = { question: turn.question, askedAt: turn.askedAt, versions: turn.versions, shown: turn.shown };
    for (const later of removed) later.el.remove();
    turn.question = text;
    turn.askedAt = new Date();
    turn.versions = [];
    turn.shown = 0;
    renderUser(turn, index);
    const result = await runTurn(turn, seq);
    if (!result.rejected) return;
    // 서버가 되감지 않았으니 화면도 되돌린다. 지운 것처럼 보이고 서버에는 남는 어긋남을 막는다.
    Object.assign(turn, before);
    for (const later of removed) {
      turns.push(later);
      thread.appendChild(later.el);
    }
    turns.forEach((t, i) => {
      renderUser(t, i);
      renderAnswer(t);
    });
    appendNotice(T.requestFailed(result.error ?? ""));
  }

  // ── 보내기 ─────────────────────────
  async function sendMessage(text: string, body?: Record<string, unknown>): Promise<void> {
    if (busy) return;
    const trimmed = text.trim();
    const readyAtts = draftAttachments.filter((a) => a.status === "ready" && a.serverMeta);
    if (!trimmed && readyAtts.length === 0) return;
    // CR-246: 창을 열기 전에 붙이는 앱이 보낸 질문도 대화를 쓰는 것이다. 받기 시작해야 첫 질문이 설정을 기다린다
    begin();

    const payload = readyAtts.map((a) => ({
      attachmentId: a.serverMeta!.attachment_id,
      mediaType: a.serverMeta!.media_type,
    }));
    const names = readyAtts.map((a) => a.file.name);
    draftAttachments = [];
    renderChips();

    emptyEl.remove();
    const previousLast = turns[turns.length - 1];
    const modeFields = collectModeFields();
    const turn = buildTurn(trimmed, names, payload, {});
    if (asker) turn.asker = asker;
    turns.push(turn);
    thread.appendChild(turn.el);
    renderUser(turn, turns.length - 1);
    if (previousLast) {
      // 질문 수정은 기능이 마지막 질문에만 둘 수 있어(CR-194) 앞 질문도 다시 그린다.
      renderUser(previousLast, turns.length - 2);
      renderAnswer(previousLast);
    }
    if (turns.length === 1 && !titleFromServer && trimmed) setTitle(trimmed.slice(0, TITLE_MAX_CHARS));
    scrollToBottom(true);
    // 기능이 더하는 칸(파일 만들기 등)은 위젯 설정을 받은 뒤에 모아야 실린다(CR-188)
    await runTurn(turn, undefined, () => {
      turn.requestBody = collectRequestFields(modeFields, body);
    });
  }

  async function regenerate(turn: Turn): Promise<void> {
    if (busy) return;
    const seq = latestSeq(turn);
    if (seq === undefined) return;
    const askedAt = turn.askedAt;
    turn.askedAt = new Date();
    const result = await runTurn(turn, seq);
    if (!result.rejected) return;
    turn.versions.pop();
    turn.shown = turn.versions.length - 1;
    turn.askedAt = askedAt;
    renderUser(turn, turns.indexOf(turn));
    renderAnswer(turn);
    appendNotice(T.requestFailed(result.error ?? ""));
  }

  async function retry(turn: Turn): Promise<void> {
    if (busy) return;
    turn.versions.pop();
    turn.shown = Math.max(0, turn.versions.length - 1);
    turn.askedAt = new Date();
    renderUser(turn, turns.indexOf(turn));
    await runTurn(turn);
  }

  /** 한 번의 대화 요청. rewindFromSeq 가 있으면 그 순번부터 지우고 다시 답하게 한다. */
  async function runTurn(turn: Turn, rewindFromSeq?: number, prepare?: () => void): Promise<AnswerVersion> {
    const version = newVersion();
    turn.versions.push(version);
    turn.shown = turn.versions.length - 1;
    live = { turn, version };
    setBusy(true);
    renderAnswer(turn);
    scrollToBottom();
    if (!startup.isOpen() || settingsLoads.busy()) {
      await new Promise<void>((resolve) => {
        stopWaiting = resolve;
        // CR-194: 연결을 바꾼 뒤 그 연결 설정을 받기 전에 물으면 앞 연결의 모델이 실려 거절된다
        void startup
          .wait(FIRST_SEND_WAIT_MS)
          .then(() => settingsLoads.settled(FIRST_SEND_WAIT_MS))
          .then(resolve);
      });
      stopWaiting = null;
      // 기다리는 동안 새 대화나 지난 대화로 옮겼으면 이 질문이 있던 대화는 이미 지워졌다
      if (live?.version !== version) return version;
      if (version.stopped) {
        version.live = false;
        live = null;
        setBusy(false);
        renderAnswer(turn);
        return version;
      }
    }
    prepare?.();
    events.emit("answerStart", answerView(turn, version));
    let restartForScreen = false;

    try {
      const context = await resolveContext(options.contextProvider);
      await chat.sendMessage(
        {
          baseUrl: options.baseUrl,
          sessionId,
          text: turn.question,
          model: selectedModel,
          ragSourceId: options.ragSourceId,
          connectionId: options.connectionId,
          connectionGroupId: options.connectionGroupId,
          actionsEnabled: options.actionsEnabled,
          context,
          attachments: turn.attachments,
          rewindFromSeq,
          // 끔도 보낸다. Claude CLI 연결은 아무것도 안 보내면 생각하므로 단추를 끈 뜻이 전해지지 않는다.
          thinking: settings?.thinking_supported ? (thinkingOn ? "on" : "off") : undefined,
          extra: turn.requestBody,
          renderFeatures: collectRenderFeatures(),
        },
        (d) => onDelta(turn, version, d),
      );
    } catch (e) {
      version.rejected = e instanceof WidgetApiError;
      version.errorCode = e instanceof WidgetApiError ? e.code : undefined;
      version.error = errorText(e);
      options.on?.onError?.(e as Error);
      if (screenKeyKept && e instanceof WidgetApiError && e.status === HTTP_FORBIDDEN) restartForScreen = true;
    } finally {
      finishThinking(version);
      version.live = false;
      if (live?.version === version) live = null;
      setBusy(false);
      renderAnswer(turn);
      renderUser(turn, turns.indexOf(turn));
      scrollToBottom();
      events.emit("answerDone", answerView(turn, version));
    }
    if (restartForScreen) {
      await restartOnScreen();
      return version;
    }
    void loadFollowUps(turn, version);
    return version;
  }

  function finishThinking(v: AnswerVersion): void {
    if (v.thinkingStartedAt !== null && v.thinkingMs === null) {
      v.thinkingMs = Date.now() - v.thinkingStartedAt;
    }
  }

  function onDelta(turn: Turn, v: AnswerVersion, d: ChatDelta): void {
    options.on?.onMessage?.(d);
    const view = turn.view;
    switch (d.type) {
      case "thinking": {
        if (v.thinkingStartedAt === null) v.thinkingStartedAt = Date.now();
        v.thinkingText += d.text ?? "";
        if (!view.thinkingFold) {
          const fold = makeFold(T.thinking, true);
          view.folds.prepend(fold.wrap);
          view.thinkingFold = fold;
        }
        view.thinkingFold.body.textContent = v.thinkingText;
        break;
      }
      case "delta": {
        if (v.thinkingStartedAt !== null && v.thinkingMs === null) {
          finishThinking(v);
          if (view.thinkingFold) {
            view.thinkingFold.btn.classList.remove("live");
            view.thinkingFold.label.textContent = T.thoughtFor(Math.max(1, Math.round((v.thinkingMs ?? 0) / 1000)));
          }
        }
        v.text += d.text ?? "";
        const from = v.mounts.length ? v.mounts[v.mounts.length - 1].at : 0;
        if (view.seg) view.seg.textContent = v.text.slice(from);
        if (d.text) events.emit("answerDelta", { answer: answerView(turn, v), text: d.text });
        break;
      }
      case "tool_use_start": {
        const step: ToolStep = {
          id: d.tool?.id,
          name: d.tool?.name ?? "tool",
          input: d.tool?.input,
          arg: summarizeInput(d.tool?.input),
          status: "running",
        };
        v.tools.push(step);
        if (!view.toolsFold) {
          const fold = makeFold(T.toolsWorking, true);
          view.folds.appendChild(fold.wrap);
          view.toolsFold = fold;
        }
        view.toolsFold.body.appendChild(toolRow(step));
        break;
      }
      case "tool_result": {
        const step = v.tools.find((s) => s.id && s.id === d.toolResult?.tool_use_id);
        if (step) {
          step.status = d.toolResult?.is_error ? "failed" : "done";
          step.output = excerpt(d.toolResult?.output);
        }
        if (view.toolsFold) {
          view.toolsFold.body.innerHTML = "";
          for (const s of v.tools) view.toolsFold.body.appendChild(toolRow(s));
        }
        break;
      }
      case "done": {
        v.turnId = d.done?.turn_id;
        v.turnSeq = d.done?.turn_seq;
        v.model = d.done?.model;
        v.citations = d.done?.citations ?? [];
        v.artifacts = d.done?.artifacts ?? [];
        v.extra = d.done?.extra ?? {};
        v.at = new Date();
        break;
      }
      case "error": {
        // CR-177: 응답 도중 서버가 보낸 오류. 받은 글은 남기고 오류로 끝낸다. 다시 시도 단추는 두지 않는다.
        v.error = codeText(d.errorCode) ?? d.error ?? d.errorCode ?? "error";
        break;
      }
      case "event": {
        if (!d.event) break;
        events.emit("streamEvent", {
          name: d.event.name,
          data: d.event.data,
          answer: answerView(turn, v),
          mount: (node) => mountInto(turn, v, node),
        });
        break;
      }
    }
    scrollToBottom();
  }

  async function loadFollowUps(turn: Turn, v: AnswerVersion): Promise<void> {
    if (!settings?.follow_ups_enabled || !v.turnId || v.stopped || v.error || !v.text.trim()) return;
    const askedIn = sessionId;
    try {
      const res = await api.followUps(askedIn, v.turnId, target());
      if (askedIn !== sessionId) return;
      v.followUps = (res.follow_ups ?? []).filter((q) => q && q.trim());
      if (res.title) {
        titleFromServer = true;
        setTitle(res.title);
        events.emit("titleChange", { sessionId, title: res.title });
      }
      if (turns.includes(turn)) {
        renderFollowUps(turn);
        scrollToBottom();
      }
    } catch {
      // 후속 질문은 덧붙이는 기능이라 실패해도 답은 그대로 둔다.
    }
  }

  async function stop(): Promise<void> {
    if (!busy || !live) return;
    live.version.stopped = true;
    if (stopWaiting) {
      stopWaiting();
      return;
    }
    await chat.stop(options.baseUrl, sessionId);
  }

  /** 첨부해 둔 파일을 서버에서 지운다. 대화를 떠날 때 쓴다. */
  function discardDrafts(inSession: string): void {
    for (const draft of draftAttachments) {
      if (draft.serverMeta) {
        void attachments.delete({ baseUrl: options.baseUrl, sessionId: inSession, attachmentId: draft.serverMeta.attachment_id }).catch(() => undefined);
      }
    }
    draftAttachments = [];
    renderChips();
  }

  /** 대화 칸을 비운다. 새 대화와 지난 대화 열기가 같이 쓴다. */
  function resetThread(): void {
    turns = [];
    live = null;
    setBusy(false);
    thread.innerHTML = "";
    workflowRuns = new Map();
    relabelers = [];
  }

  async function startNewConversation(): Promise<void> {
    if (busy) await chat.abort(options.baseUrl, sessionId);
    const previousSessionId = sessionId;
    sessionId = genId();
    resetThread();
    titleFromServer = false;
    thread.appendChild(emptyEl);
    discardDrafts(previousSessionId);
    clearMode();
    setDefaultTitle();
    textarea.value = "";
    autosize(textarea);
    updateSendButton();
    textarea.focus();
    options.on?.onNewConversation?.({ previousSessionId, sessionId });
    events.emit("newConversation", { previousSessionId, sessionId });
  }

  /** CR-177: 지난 대화를 대화 칸에 그린다. 새 대화 알림과 응답 끝 알림은 보내지 않는다. */
  async function openConversation(view: ConversationView): Promise<void> {
    if (busy) await chat.abort(options.baseUrl, sessionId);
    discardDrafts(sessionId);
    clearMode();
    panes.closeSide();
    sessionId = view.sessionId;
    resetThread();
    if (view.notice) thread.appendChild(el("div", "notice info", view.notice));
    for (const t of view.turns) {
      const names = (t.question.attachments ?? []).map((a) => a.filename);
      const turn = buildTurn(t.question.text, names, [], t.answer.requestBody ?? {});
      turn.askedAt = t.question.at ?? new Date();
      if (t.question.asker) turn.asker = t.question.asker;
      const v = newVersion();
      v.live = false;
      v.text = t.answer.text;
      v.model = t.answer.model;
      v.at = t.answer.at ?? turn.askedAt;
      v.stopped = t.answer.stopped ?? false;
      v.tools = (t.answer.tools ?? []).map((name) => ({ name, arg: "", status: "done" as const }));
      v.extra = t.answer.extra ?? {};
      v.turnId = t.turnId;
      v.turnSeq = t.turnSeq;
      v.rating = t.feedback?.rating;
      turn.versions = [v];
      turns.push(turn);
      thread.appendChild(turn.el);
    }
    turns.forEach((turn, i) => {
      renderUser(turn, i);
      renderAnswer(turn);
    });
    if (!turns.length) thread.appendChild(emptyEl);
    if (view.title) {
      setTitle(view.title);
      titleFromServer = true;
    } else {
      setDefaultTitle();
      titleFromServer = false;
    }
    updateSendButton();
    scrollToBottom(true);
  }

  // ── CR-131: 도구 이름과 입력 요약 ─────────────────────────
  /** `mcp__aimbase-server__web_search` 를 `web_search` 로 줄여 읽기 쉽게 한다. */
  function prettyToolName(name: string): string {
    if (!name) return "tool";
    const parts = name.split("__");
    return parts[parts.length - 1] || name;
  }

  function excerpt(text?: string): string | undefined {
    const flat = (text ?? "").replace(/\s+/g, " ").trim();
    if (!flat) return undefined;
    return flat.length > TOOL_OUTPUT_EXCERPT ? `${flat.slice(0, TOOL_OUTPUT_EXCERPT)}…` : flat;
  }

  function summarizeInput(input?: Record<string, unknown>): string {
    if (!input || typeof input !== "object") return "";
    const keys = Object.keys(input);
    if (!keys.length) return "";
    const first = input[keys[0]];
    let val = typeof first === "string" ? first : JSON.stringify(first);
    if (val && val.length > 48) val = val.slice(0, 48) + "…";
    return val ?? "";
  }

  // ── 출처와 산출물 ─────────────────────────
  function citationChips(citations: Citation[]): HTMLDivElement {
    const wrap = el("div", "citations");
    citations.forEach((c, idx) => {
      const badge = el("button", "citation", `[${c.index ?? idx + 1}] ${c.document_name ?? c.source_id}`);
      badge.type = "button";
      badge.title = c.content_preview;
      badge.addEventListener("click", () => void openCitationPreview(c));
      wrap.appendChild(badge);
    });
    return wrap;
  }

  /** CR-132: CLI 산출물 칩. CR-177: 기능의 열기가 받으면 그쪽으로 열고, 칩 끝에 기능 단추를 붙인다. */
  function artifactChips(turn: Turn, v: AnswerVersion): HTMLDivElement {
    const wrap = el("div", "artifacts");
    const av = answerView(turn, v);
    v.artifacts.forEach((a) => {
      const item = el("span", "artifact-item");
      const chip = el("button", "artifact");
      chip.type = "button";
      chip.innerHTML = icon("attach", 13);
      chip.appendChild(el("span", "", `${a.name} (${formatBytes(a.size)})`));
      chip.title = T.download(a.name);
      chip.addEventListener("click", () => {
        const opener = byOrder(artifactOpeners).find((o) => guarded(`artifact opener ${o.id}`, () => o.canOpen(a)));
        if (opener) guarded(`artifact opener ${opener.id}`, () => opener.open(a, av));
        else void downloadArtifact(a);
      });
      item.appendChild(chip);
      for (const action of byOrder(artifactActions)) {
        const node = guarded(`artifact action ${action.id}`, () => action.render(a, av));
        if (node) item.appendChild(node);
      }
      wrap.appendChild(item);
    });
    return wrap;
  }

  /** CR-132: 위젯 토큰으로 산출물을 받아 저장한다. download_url 은 서버 상대경로다. */
  async function downloadArtifact(a: ChatArtifact): Promise<void> {
    try {
      const token = await tokens.getToken();
      const res = await fetch(`${options.baseUrl}${a.download_url}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!res.ok) throw new Error(`download ${res.status}`);
      const blob = await res.blob();
      const objectUrl = URL.createObjectURL(blob);
      const anchor = document.createElement("a");
      anchor.href = objectUrl;
      anchor.download = a.name;
      anchor.click();
      // 브라우저가 내려받기를 시작할 시간을 준 뒤 해제한다.
      setTimeout(() => URL.revokeObjectURL(objectUrl), 10_000);
    } catch (e) {
      appendNotice(T.downloadFailed((e as Error).message));
    }
  }

  function formatBytes(bytes: number): string {
    if (!Number.isFinite(bytes) || bytes < 0) return "";
    if (bytes < 1024) return `${bytes}B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(0)}KB`;
    return `${(bytes / (1024 * 1024)).toFixed(1)}MB`;
  }

  async function openCitationPreview(c: Citation): Promise<void> {
    panel.querySelector(".citation-preview")?.remove();
    const preview = el("div", "citation-preview");
    const closeBtn = iconButton("x", T.close, "close");
    closeBtn.addEventListener("click", () => preview.remove());
    preview.appendChild(closeBtn);
    preview.appendChild(el("h4", "", c.document_name ?? c.source_id));
    preview.appendChild(el("div", "meta", `score ${c.score.toFixed(2)}${c.page_number ? ` · page ${c.page_number}` : ""}`));
    const contentDiv = el("div", "content", c.content_preview);
    preview.appendChild(contentDiv);
    panel.appendChild(preview);
    if (c.chunk_id) {
      try {
        const detail = await workflow.fetchChunk(options.baseUrl, c.source_id, c.chunk_id);
        if (typeof detail.content === "string") contentDiv.textContent = detail.content;
      } catch {
        // 미리보기는 이미 보이고 있다.
      }
    }
  }

  // ── CR-061: 첨부 ─────────────────────────
  function genLocalId(): string { return `att-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`; }

  // 받는 종류와 크기 상한은 위젯 설정 조회 응답에서 온다(CR-183). 설정을 못 읽었으면 서버가 본다.
  // 틀 ctx.chat.checkAttachment 도 이 검사를 쓴다. 프로젝트 자료처럼 이미 서버에 있는 파일도 이름, 종류, 크기만으로 본다.
  function validateFile(file: Pick<File, "name" | "type" | "size">): string | null {
    const rules = settings?.attachments;
    if (!rules) return null;
    if (!rules.accept.includes(extensionOf(file.name))) return T.fileTypeNotAllowed;
    const group = groupOf(file.name);
    const limit = group ? rules.max_bytes[group] : undefined;
    if (limit && file.size > limit) return T.fileTooLarge(limitMb(limit));
    return null;
  }

  /** 서버가 거절한 첨부는 오류 코드로 문구를 고른다. 크기 상한은 바이트로 오므로 MB 로 바꾼다. */
  function uploadErrorText(e: unknown): string {
    if (e instanceof AttachmentUploadError && e.code) {
      const text = T.attachErrors[e.code];
      if (text) return text(e.code === "FG-ATT-4002" && e.limit ? limitMb(e.limit) : e.limit);
      const other = codeText(e.code);
      if (other) return other;
    }
    return (e as Error)?.message ?? String(e);
  }

  function renderChips(): void {
    attachmentsEl.innerHTML = "";
    for (const draft of draftAttachments) {
      const chip = el("div", `chip ${draft.status}`);
      const group = groupOf(draft.file.name);
      if (draft.previewDataUrl) {
        const img = document.createElement("img");
        img.className = "chip-thumb";
        img.src = draft.previewDataUrl;
        img.alt = draft.file.name;
        chip.appendChild(img);
      } else if (group === "pdf" || draft.file.type === "application/pdf") {
        chip.appendChild(el("span", "chip-thumb pdf", "PDF"));
      } else {
        const thumb = el("span", "chip-thumb pdf");
        thumb.innerHTML = groupIcon(group, 14);
        chip.appendChild(thumb);
      }
      const label = el("span", "chip-label");
      label.textContent = draft.status === "error"
        ? `${draft.file.name}: ${draft.error ?? T.uploadFailed}`
        : draft.file.name;
      label.title = label.textContent ?? "";
      chip.appendChild(label);
      if (draft.status !== "error") {
        const size = draft.serverMeta?.size_bytes ?? draft.file.size;
        const pages = draft.serverMeta?.pages;
        const meta = [size ? formatSize(size) : "", pages ? `${pages}p` : ""].filter(Boolean).join(" · ");
        if (meta) chip.appendChild(el("span", "chip-size", meta));
      }
      if (draft.status === "uploading") {
        chip.appendChild(el("span", "chip-spinner"));
      } else {
        const rm = el("button", "chip-remove", "×");
        rm.type = "button";
        rm.setAttribute("aria-label", T.removeAttachment);
        rm.addEventListener("click", () => void removeAttachment(draft.localId));
        chip.appendChild(rm);
      }
      attachmentsEl.appendChild(chip);
    }
    updateSendButton();
  }

  async function readThumb(file: File): Promise<string | undefined> {
    if (!file.type.startsWith("image/")) return undefined;
    return new Promise<string | undefined>((resolve) => {
      const reader = new FileReader();
      reader.onload = () => resolve(typeof reader.result === "string" ? reader.result : undefined);
      reader.onerror = () => resolve(undefined);
      reader.readAsDataURL(file);
    });
  }

  async function addAttachment(file: File): Promise<void> {
    const err = validateFile(file);
    if (err) {
      options.on?.onError?.(new Error(err));
      draftAttachments.push({ localId: genLocalId(), file, status: "error", error: err });
      renderChips();
      return;
    }
    const draft: AttachmentDraft = {
      localId: genLocalId(),
      file,
      status: "uploading",
      previewDataUrl: await readThumb(file),
    };
    draftAttachments.push(draft);
    renderChips();
    const uploadSession = sessionId;
    try {
      const meta = await attachments.upload({ baseUrl: options.baseUrl, sessionId: uploadSession, file });
      draft.serverMeta = meta;
      draft.status = "ready";
    } catch (e) {
      draft.status = "error";
      draft.error = uploadErrorText(e);
      options.on?.onError?.(e as Error);
    } finally {
      renderChips();
    }
  }

  /** CR-177: 기능이 이미 서버에 올린 파일을 첨부 칩으로 더한다. */
  function attachUploaded(meta: Attachment): void {
    draftAttachments.push({
      localId: genLocalId(),
      file: new File([], meta.filename, { type: meta.media_type }),
      status: "ready",
      serverMeta: meta,
    });
    renderChips();
  }

  async function removeAttachment(localId: string): Promise<void> {
    const idx = draftAttachments.findIndex((a) => a.localId === localId);
    if (idx < 0) return;
    const draft = draftAttachments[idx];
    draftAttachments.splice(idx, 1);
    renderChips();
    if (draft.serverMeta) {
      try {
        await attachments.delete({ baseUrl: options.baseUrl, sessionId, attachmentId: draft.serverMeta.attachment_id });
      } catch {
        // 서버 정리 작업이 지운다.
      }
    }
  }

  fileInput.addEventListener("change", () => {
    const files = fileInput.files ? Array.from(fileInput.files) : [];
    for (const f of files) void addAttachment(f);
    fileInput.value = "";
  });

  let dragCounter = 0;
  let dropOverlay: HTMLDivElement | null = null;
  function hasFile(e: DragEvent): boolean {
    return !!e.dataTransfer && Array.from(e.dataTransfer.types ?? []).includes("Files");
  }
  panel.addEventListener("dragenter", (e) => {
    if (!hasFile(e)) return;
    e.preventDefault();
    dragCounter += 1;
    if (!dropOverlay) {
      dropOverlay = el("div", "drop-overlay", T.dropHere);
      panel.appendChild(dropOverlay);
    }
  });
  panel.addEventListener("dragover", (e) => {
    if (hasFile(e)) e.preventDefault();
  });
  panel.addEventListener("dragleave", (e) => {
    if (!hasFile(e)) return;
    dragCounter -= 1;
    if (dragCounter <= 0) {
      dragCounter = 0;
      dropOverlay?.remove();
      dropOverlay = null;
    }
  });
  panel.addEventListener("drop", (e) => {
    if (!hasFile(e)) return;
    e.preventDefault();
    dragCounter = 0;
    dropOverlay?.remove();
    dropOverlay = null;
    const files = e.dataTransfer ? Array.from(e.dataTransfer.files) : [];
    for (const f of files) void addAttachment(f);
  });

  // ── CR-060: 음성 입력 ─────────────────────────
  const stt = new SttClient(tokens);
  let recorder: MediaRecorder | null = null;
  let recordedChunks: Blob[] = [];
  let micStream: MediaStream | null = null;
  let recStartedAt = 0;
  let recTickTimer: ReturnType<typeof setInterval> | null = null;
  let recAutoStopTimer: ReturnType<typeof setTimeout> | null = null;
  let recState: SttRecordingState = "idle";
  const MAX_RECORD_MS = 60_000; // 서버와 같은 기본값. 넘으면 서버가 400.

  function sttSupported(): boolean {
    return (
      typeof window !== "undefined"
      && !!window.isSecureContext
      && !!navigator.mediaDevices?.getUserMedia
      && typeof MediaRecorder !== "undefined"
    );
  }

  function pickMimeType(): string | undefined {
    for (const m of ["audio/webm;codecs=opus", "audio/webm", "audio/mp4"]) {
      try {
        if (MediaRecorder.isTypeSupported(m)) return m;
      } catch {
        // 다음 후보를 본다.
      }
    }
    return undefined;
  }

  function setRecState(next: SttRecordingState): void {
    recState = next;
    const recording = next === "recording";
    micBtn.setAttribute("aria-pressed", String(recording));
    setLabel(micBtn, recording ? T.micStop : T.micStart);
    micBtn.innerHTML = icon(recording ? "stop" : "mic");
    micBtn.classList.toggle("rec-on", recording);
    recordingOverlay.classList.toggle("hidden", !recording);
  }

  function formatTimer(ms: number): string {
    const sec = Math.floor(ms / 1000);
    return `${Math.floor(sec / 60)}:${(sec % 60).toString().padStart(2, "0")}`;
  }

  function clearRecTimers(): void {
    if (recTickTimer) { clearInterval(recTickTimer); recTickTimer = null; }
    if (recAutoStopTimer) { clearTimeout(recAutoStopTimer); recAutoStopTimer = null; }
  }

  function releaseMic(): void {
    micStream?.getTracks().forEach((t) => t.stop());
    micStream = null;
  }

  async function startRecording(): Promise<void> {
    if (recState !== "idle") return;
    if (!sttSupported()) {
      appendNotice(T.sttUnsupported);
      return;
    }
    setRecState("requesting-permission");
    try {
      micStream = await navigator.mediaDevices.getUserMedia({ audio: true });
    } catch (e) {
      appendNotice(T.micPermission);
      options.on?.onError?.(e as Error);
      setRecState("idle");
      return;
    }
    const mimeType = pickMimeType();
    try {
      recorder = new MediaRecorder(micStream, mimeType ? { mimeType } : undefined);
    } catch (e) {
      releaseMic();
      setRecState("idle");
      appendNotice(T.recorderFormat);
      options.on?.onError?.(e as Error);
      return;
    }
    recordedChunks = [];
    recorder.ondataavailable = (e) => { if (e.data.size > 0) recordedChunks.push(e.data); };
    recorder.onstop = () => void finalizeRecording();
    recorder.onerror = (ev) => {
      options.on?.onError?.(new Error("recorder error: " + (ev as Event).type));
    };
    recorder.start();
    recStartedAt = Date.now();
    setRecState("recording");
    timer.textContent = "0:00";
    recTickTimer = setInterval(() => {
      timer.textContent = formatTimer(Date.now() - recStartedAt);
    }, 250);
    recAutoStopTimer = setTimeout(() => {
      if (recState === "recording") stopRecordingAndSend();
    }, MAX_RECORD_MS);
  }

  function stopRecordingAndSend(): void {
    if (recState !== "recording") return;
    clearRecTimers();
    try { recorder?.stop(); } catch { /* 이미 멈췄다 */ }
    setRecState("uploading");
  }

  function cancelRecording(): void {
    clearRecTimers();
    if (recorder && recorder.state !== "inactive") {
      recorder.onstop = null;
      try { recorder.stop(); } catch { /* 이미 멈췄다 */ }
    }
    releaseMic();
    recorder = null;
    recordedChunks = [];
    setRecState("idle");
  }

  async function finalizeRecording(): Promise<void> {
    const chunks = recordedChunks;
    recordedChunks = [];
    releaseMic();
    if (!chunks.length) {
      setRecState("idle");
      return;
    }
    const type = recorder?.mimeType || "audio/webm";
    recorder = null;
    const blob = new Blob(chunks, { type });
    try {
      const result = await stt.transcribe({ baseUrl: options.baseUrl, sessionId, blob });
      insertTextAtCursor(textarea, result.text);
      textarea.focus();
      autosize(textarea);
      updateSendButton();
    } catch (e) {
      const err = e instanceof SttError ? e : new Error(String(e));
      appendNotice(sttErrorMessage(err));
      options.on?.onError?.(err);
    } finally {
      setRecState("idle");
    }
  }

  function sttErrorMessage(err: SttError | Error): string {
    if (err instanceof SttError && T.sttErrors[err.code]) return T.sttErrors[err.code];
    return T.sttFailed(err.message);
  }

  function insertTextAtCursor(ta: HTMLTextAreaElement, text: string): void {
    const start = ta.selectionStart ?? ta.value.length;
    const end = ta.selectionEnd ?? ta.value.length;
    const before = ta.value.slice(0, start);
    const after = ta.value.slice(end);
    const sep = before.length > 0 && !/\s$/.test(before) ? " " : "";
    const insert = sep + text;
    ta.value = before + insert + after;
    const caret = (before + insert).length;
    ta.setSelectionRange(caret, caret);
  }

  micBtn.addEventListener("click", () => {
    if (recState === "idle") void startRecording();
    else if (recState === "recording") stopRecordingAndSend();
  });
  stopRec.addEventListener("click", () => stopRecordingAndSend());
  cancelRec.addEventListener("click", () => cancelRecording());

  // ── 입력과 단축키 ─────────────────────────
  function submitComposer(): void {
    if (busy) return;
    const text = textarea.value;
    void sendMessage(text);
    textarea.value = "";
    autosize(textarea);
    updateSendButton();
  }

  sendBtn.addEventListener("click", () => {
    if (busy) void stop();
    else submitComposer();
  });
  textarea.addEventListener("keydown", (e) => {
    // CR-080: 한글 조합을 끝내는 Enter 는 보내지 않는다. isComposing(W3C) 과 keyCode 229(옛 WebKit, Gecko) 를 함께 본다.
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    if ((e as any).isComposing || e.keyCode === 229) return;
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      submitComposer();
    } else if (e.key === "ArrowUp" && !textarea.value && !busy && turns.length) {
      e.preventDefault();
      beginEdit(turns.length - 1);
    }
  });
  textarea.addEventListener("input", () => {
    autosize(textarea);
    updateSendButton();
  });
  // CR-061: 클립보드 이미지 붙여넣기
  textarea.addEventListener("paste", (e) => {
    const items = e.clipboardData?.items;
    if (!items) return;
    for (const item of items) {
      if (item.kind === "file") {
        const f = item.getAsFile();
        if (f) void addAttachment(f);
      }
    }
  });

  // Esc 순서: 기능(나중에 등록한 것 먼저), 녹음 취소, 응답 중지, 열린 메뉴, 겹친 왼쪽 칸, 옆 창, 크게 보기
  panel.addEventListener("keydown", (e) => {
    if (e.key !== "Escape") return;
    const handled = [...escapeHandlers].reverse().some((fn) => guarded("escape handler", fn) === true)
      || (recState === "recording" && (cancelRecording(), true))
      || (busy && (void stop(), true))
      || closePops()
      || panes.closeOverlayLeft()
      || panes.closeSide()
      || (expanded && (setExpanded(false), true));
    if (handled) e.stopPropagation();
  });

  // ── 워크플로우 ─────────────────────────
  async function subscribeWorkflow(runId: string): Promise<() => void> {
    const wfPanel = el("div", "workflow-panel");
    const wfTitle = el("div", "title");
    wfPanel.appendChild(wfTitle);
    const stepsList = el("div", "steps");
    wfPanel.appendChild(stepsList);
    emptyEl.remove();
    thread.appendChild(wfPanel);
    const steps = new Map<string, HTMLElement>();
    workflowRuns.set(runId, { stepEl: wfPanel, steps });
    let titleText = () => T.workflowTitle(`${runId.slice(0, 8)}…`);
    const renderWfTitle = () => { wfTitle.textContent = titleText(); };
    renderWfTitle();
    relabelers.push(renderWfTitle);

    return workflow.subscribe(options.baseUrl, runId, {
      onSnapshot: (snap) => {
        titleText = () => `${T.workflowTitle(String(snap.workflow_id ?? runId.slice(0, 8)))} · ${snap.status}`;
        renderWfTitle();
      },
      onStep: (ev: WorkflowStepEvent) => {
        options.on?.onWorkflowStep?.(ev);
        let stepEl = steps.get(ev.step_id);
        if (!stepEl) {
          stepEl = el("div", "workflow-step");
          steps.set(ev.step_id, stepEl);
          stepsList.appendChild(stepEl);
        }
        const dotClass = ev.status === "running" ? "running" : ev.status === "completed" ? "completed" : "failed";
        stepEl.innerHTML = "";
        stepEl.appendChild(el("span", `dot ${dotClass}`));
        stepEl.appendChild(el("span", "label", `${ev.step_id}${ev.duration_ms ? ` · ${ev.duration_ms}ms` : ""}`));
        if (ev.sub_workflow_id) {
          const sub = el("span", "sub", ` · ${ev.sub_workflow_id}`);
          sub.style.color = "var(--aimbase-muted)";
          stepEl.appendChild(sub);
        }
      },
      onApproval: (ev: ApprovalEvent) => {
        options.on?.onApprovalRequired?.(ev);
        const note = el("div", "workflow-step");
        const renderNote = () => { note.textContent = T.approvalWaiting(ev.step_id, ev.reason ?? ev.policy_id); };
        renderNote();
        relabelers.push(renderNote);
        const holder = el("div", "workflow-approval");
        stepsList.append(note, holder);
        events.emit("workflowApproval", {
          runId: ev.run_id,
          stepId: ev.step_id,
          policyId: ev.policy_id,
          reason: ev.reason,
          approvers: ev.approvers ?? [],
          timeoutAt: ev.timeout_at,
          mount: (node) => {
            if (!holder.isConnected) return false;
            holder.appendChild(node);
            return true;
          },
        });
      },
      onDone: (ev) => {
        titleText = () => `${T.workflowTitle(`${runId.slice(0, 8)}…`)} · ${ev.status} (${ev.duration_ms}ms)`;
        renderWfTitle();
        workflowRuns.delete(runId);
        events.emit("workflowDone", {
          runId: ev.run_id,
          status: ev.status === "completed" || ev.status === "cancelled" ? ev.status : "failed",
          reason: failureReason(ev.error),
          code: typeof ev.error?.reason === "string" ? ev.error.reason : undefined,
        });
      },
      onError: (e) => {
        options.on?.onError?.(e);
      },
    });
  }

  // ── CR-230: 화면 조작 ─────────────────────────
  /** 붙이는 앱이 켰고, iframe 방식이면 부모 화면의 붙이는 쪽 스크립트가 받을 수 있을 때 */
  function screenEnabled(): boolean {
    return options.screenActions === true && (!framed || !!framed.screen);
  }

  function ownScreenAgent(): ScreenAgent {
    screenAgent ??= new ScreenAgent({
      win: window,
      isOwn: (node) => node === host || host.contains(node),
      // 열린 위젯 창에 말풍선이 가리지 않게 한다. 닫힌 떠 있는 창은 말풍선 단추만 남는다
      avoid: () => (panel.classList.contains("hidden") ? null : panel.getBoundingClientRect()),
      closeLabel: () => T.close,
    });
    return screenAgent;
  }

  async function runScreen(req: ScreenRequest): Promise<ScreenOutcome> {
    if (!screenEnabled()) return { status: "failed", code: "not_allowed" };
    if (framed?.screen) return framed.screen.run(req);
    return ownScreenAgent().run(req);
  }

  function clearScreenHighlight(): void {
    if (framed?.screen) framed.screen.clearHighlight();
    else screenAgent?.clearHighlight();
  }

  function dropScreenAgent(): void {
    clearScreenHighlight();
    screenAgent?.destroy();
    screenAgent = null;
  }

  /** 화면 키가 바뀌었을 때. AI 가 화면을 옮기는 중이면 지금 대화를 그대로 두고 화면 키만 바꾼다(BIZ-336) */
  function keepScreenKey(next: string | null): boolean {
    if (!screenEnabled() || !screenKeyHold) return false;
    const hold = screenKeyHold;
    if (guarded("screen key hold", () => hold()) !== true) return false;
    options.screenKey = next || undefined;
    screenKeyKept = true;
    events.emit("optionsChange", undefined);
    return true;
  }

  /** 이어 간 대화를 이 화면의 토큰이 이어 쓸 수 없다. 이 화면의 토큰과 새 대화로 다시 뜬다(4.2 10번) */
  async function restartOnScreen(): Promise<void> {
    screenKeyKept = false;
    tokens.reset();
    await startNewConversation();
    appendInfo(T.screenChanged);
  }

  // ── 기능에 주는 자리(CR-177) ─────────────────────────
  const ctx: WidgetContext = {
    locale: () => locale,
    setLocale: (next) => setLocale(next),
    strings: (pack) => stringsView(pack, () => locale),
    text: (value) => pickText(value, locale),
    list: (value) => pickList(value, locale),
    sessionId: () => sessionId,
    givenSessionId: () => options.sessionId ?? null,
    isBusy: () => busy,
    isRecording: () => recState !== "idle",
    widgetSettings: () => settings,
    connectionId: () => options.connectionId ?? null,
    screenKey: () => options.screenKey || null,
    historyList: () => options.historyList !== false,
    allowApproval: () => options.allowApproval !== false,
    on: (name, cb) => events.on(name, cb),
    ui: {
      plusMenu,
      moreMenu,
      leftPane: { mount: (spec) => panes.mountLeft(spec) },
      sidePane: {
        open: (spec) => {
          closePops();
          panes.openSide(spec);
        },
        close: () => void panes.closeSide(),
        currentId: () => panes.currentSideId(),
      },
      composer: {
        addTool: (spec) => addComposerTool(spec),
        setMode: (spec) => setMode(spec),
        clearMode: () => clearMode(),
        currentMode: () => composerMode?.id ?? null,
      },
      answer: {
        addAction: (spec) => void answerActions.push(spec),
        addDecorator: (spec) => void answerDecorators.push(spec),
        addArtifactOpener: (spec) => void artifactOpeners.push(spec),
        addArtifactAction: (spec) => void artifactActions.push(spec),
        addMarkdownExtension: (spec) => {
          markdownExtensions.push(spec.extension);
          markedInstance = createMarked(markdownExtensions);
        },
        addToolLabel: (labeler) => void toolLabelers.push(labeler),
      },
      header: {
        setTitleTag: (spec) => {
          titleTag = spec;
          renderTitleTag();
        },
        setStatusTag: (spec) => {
          statusTag = spec;
          renderTitleTag();
        },
        setNotice: (text) => {
          headerNotice = text;
          renderHeaderNotice();
        },
        setNewConversationVisible: (visible) => {
          newBtn.hidden = !visible;
        },
      },
      question: {
        addDecorator: (render) => {
          questionDecorators.push(render);
          turns.forEach((turn, i) => renderUser(turn, i));
        },
      },
      addErrorTexts: (map) => void Object.assign(featureErrorTexts, map),
      renderMarkdown: (target, text) => rich(target, text),
      fontSize: () => fontSize,
      setFontSize: (size) => {
        applyFontSize(size);
        storeFontSize(size);
      },
      layer: panel,
      toast: (text) => showToast(text),
      notice: (text, action) => appendInfo(text, action),
      onEscape: (fn) => {
        escapeHandlers.push(fn);
        return () => {
          const i = escapeHandlers.indexOf(fn);
          if (i >= 0) escapeHandlers.splice(i, 1);
        };
      },
    },
    chat: {
      send: (text, opts) => sendMessage(text, opts?.body),
      abort: () => stop(),
      open: (view) => openConversation(view),
      selectModel: (id) => selectModel(id, false),
      setThinking: (on) => setThinking(on, false),
      setTitle: (text) => {
        setTitle(text);
        titleFromServer = true;
      },
      newConversation: () => startNewConversation(),
      attach: (file) => addAttachment(file),
      attachUploaded: (meta) => attachUploaded(meta),
      checkAttachment: (file) => validateFile(file),
      addRequestFields: (fn) => void requestFieldFns.push(fn),
      waitBeforeSend: (task) => startup.hold(task),
      setAsker: (next) => {
        asker = next;
      },
      setRewindGuard: (allow) => {
        rewindGuard = allow;
        turns.forEach((turn, i) => {
          renderUser(turn, i);
          renderAnswer(turn);
        });
      },
    },
    screen: {
      enabled: () => screenEnabled(),
      run: (req) => runScreen(req),
      clearHighlight: () => clearScreenHighlight(),
      holdScreenKey: (hold) => {
        screenKeyHold = hold;
      },
    },
    api: {
      request: (method, path, body) => api.request(method, path, body),
      requestBlob: (method, path, body, opts) => api.requestBlob(method, path, body, opts),
      requestStream: (method, path, body, opts) => api.requestStream(method, path, body, opts),
      hasScope: (scope) => tokens.hasScope(scope),
      hasUserRef: () => tokens.hasUserRef(),
      userRef: () => tokens.userRef(),
      wsUrl: (path) => api.wsUrl(path),
    },
  };

  // ── 시작 ─────────────────────────
  applyFontSize(readStoredFontSize() ?? (FONT_SIZES.includes(options.fontSize as FontSize) ? (options.fontSize as FontSize) : "medium"));
  relabel();
  for (const feature of FEATURES) {
    if (feature.css) featureStyles.textContent += `\n${feature.css}`;
    guarded(`feature ${feature.id} install`, () => feature.install(ctx));
  }
  refreshMenus();
  events.on("settingsLoaded", () => refreshMenus());

  /**
   * 뜰 때 받는 것. 토큰을 받고 위젯 설정을 읽는다. 기능의 첫 조회(지난 대화, 선호)는 설정을 받은 뒤 돈다.
   * CR-246: tokenOnOpen 이면 처음 창을 열 때나 열기 전 sendMessage 때 부르고, 그때의 옵션 값으로 받는다(BIZ-360)
   */
  function begin(): void {
    if (startState !== "idle") return;
    startState = "running";
    startup.hold(
      (async () => {
        let loaded = false;
        try {
          await tokens.ensureLoaded();
          loaded = true;
          if (sttSupported() && tokens.hasScope("chat:stt")) micBtn.hidden = false;
        } catch {
          // 토큰을 못 읽으면 첫 요청에서 오류로 보인다.
        }
        await loadSettings();
        // 처음 열 때 받지 못했으면 다시 열 때 다시 받는다. 붙을 때 받는 위젯은 지금처럼 다시 받지 않는다
        startState = loaded || !options.tokenOnOpen ? "done" : "idle";
      })(),
    );
    void startup.finish();
  }
  if (!options.tokenOnOpen || open) begin();

  /** CR-194: 붙이는 앱이 위젯 요소를 다시 만들지 않고 바꾼 옵션(T3-4 속성 변경). */
  function update(patch: WidgetUpdate): void {
    let reload = false;
    if ("connectionId" in patch) {
      const next = patch.connectionId || undefined;
      if (next !== options.connectionId) {
        options.connectionId = next;
        reload = true;
      }
    }
    if ("connectionGroupId" in patch) {
      const next = patch.connectionGroupId || undefined;
      if (next !== options.connectionGroupId) {
        options.connectionGroupId = next;
        reload = true;
      }
    }
    // 고를 수 있는 모델과 깊게 생각하기가 연결과 묶음마다 달라 설정을 다시 받는다.
    // CR-246: 받기 시작하기 전이면 값만 바꾸고 처음 열 때 이 연결로 받는다
    if (reload && startState !== "idle") void loadSettings();
    if ("emptySubtitle" in patch) {
      options.emptySubtitle = patch.emptySubtitle ?? undefined;
      renderEmpty();
    }
    if ("historyList" in patch && patch.historyList !== undefined) {
      options.historyList = patch.historyList;
    }
    // CR-202: 머리 안내 문구와 말풍선 숨김은 그 자리에서 바꾼다. 창이 열려 있는지는 그대로 둔다
    if ("headerNotice" in patch) {
      options.headerNotice = patch.headerNotice ?? undefined;
      renderHeaderNotice();
    }
    if ("bubbleButton" in patch && patch.bubbleButton !== undefined) {
      options.bubbleButton = patch.bubbleButton;
      if (bubbleBtn) bubbleBtn.hidden = !patch.bubbleButton;
    }
    // CR-230: 다음 질문부터 요청 칸이 바뀐다. 끄면 남은 위치 안내도 지운다
    if ("screenActions" in patch && patch.screenActions !== undefined) {
      options.screenActions = patch.screenActions;
      if (!patch.screenActions) dropScreenAgent();
    }
    events.emit("optionsChange", undefined);
  }

  return {
    open: () => setOpen(true),
    close: () => setOpen(false),
    isOpen: () => open,
    update: (patch: WidgetUpdate) => update(patch),
    keepScreenKey: (next: string | null) => keepScreenKey(next),
    sendMessage: (text: string) => sendMessage(text),
    hasStarted: () => startState !== "idle",
    abort: () => stop(),
    subscribeWorkflow: (runId: string) => {
      let unsub: (() => void) | null = null;
      void subscribeWorkflow(runId).then((u) => (unsub = u));
      return () => unsub?.();
    },
    destroy: () => {
      events.emit("destroy", undefined);
      events.clear();
      dropScreenAgent();
      panes.destroy();
      windowDrag?.destroy();
      frameDrag?.destroy();
      bubbleMover?.destroy();
      bubbleDrag?.destroy();
      cancelRecording();
      if (busy) void chat.abort(options.baseUrl, sessionId);
      tokens.destroy();
      host.remove();
    },
  };
}

function displayClass(d: DisplayMode): string {
  if (d === "bubble") return "floating";
  if (d === "panel") return "side";
  return "inline";
}
