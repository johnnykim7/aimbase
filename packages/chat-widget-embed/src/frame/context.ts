/**
 * 위젯 틀이 기능에 주는 자리(CR-177, PRD-400, BIZ-162).
 * 쓰는 법은 docs/guides/chat-widget-frame.md 다. 이 파일의 모양을 바꾸면 그 문서도 같이 고친다.
 */
import type { TokenizerAndRendererExtension } from "marked";
import type { Attachment, ChatArtifact, Citation, FeedbackRating, FontSize, WidgetSettings } from "../types";
import type { LocalizedList, LocalizedText, Locale, StringPack } from "./i18n";
import type { ScreenOutcome, ScreenRequest } from "./screen-agent";

export interface WidgetFeature {
  id: string;
  /** 위젯 그림자 영역 안에 덧붙는 이 기능의 스타일 */
  css?: string;
  install(ctx: WidgetContext): void;
}

export interface MenuItemSpec {
  id: string;
  /** 같은 group 안에서 작은 수가 위 */
  order: number;
  /** group 이 바뀌는 곳에 구분선. 기본 0 */
  group?: number;
  icon?: string;
  /** 메뉴를 열 때마다 불러 지금 언어로 그린다 */
  label: () => string;
  /** 오른쪽 회색 보조 글 */
  hint?: () => string;
  /** 거짓이면 이번에 열 때 빠진다 */
  visible?: () => boolean;
  /** 메뉴를 닫은 뒤 불린다 */
  onSelect: () => void;
}

/** 글자 크기 줄처럼 안에 단추가 있는 줄 */
export interface MenuRowSpec {
  id: string;
  order: number;
  group?: number;
  visible?: () => boolean;
  /** 열 때마다 새로 만든다 */
  render: () => HTMLElement;
}

export interface MenuSlot {
  addItem(spec: MenuItemSpec): void;
  addRow(spec: MenuRowSpec): void;
  close(): void;
}

export interface LeftPaneSpec {
  /** 머리줄 여닫기 단추의 도움말 */
  label: () => string;
  /** 빈 칸을 받아 그린다. 언어가 바뀌면 다시 그리는 것은 기능이 한다 */
  render: (body: HTMLElement) => void;
  /**
   * CR-194: 떠 있는 창(bubble)에서 칸을 열면 대화를 덮지 않고 옆에 붙이고 판을 넓힌다. 크게 보기와 브라우저 창 폭이
   * 모자랄 때는 CR-177 그대로다
   */
  dock?: boolean;
}

export interface LeftPaneHandle {
  open(): void;
  close(): void;
  isOpen(): boolean;
  /** CR-194: 거짓이면 칸을 닫고 머리줄 여닫기 단추를 숨긴다 */
  setAvailable(available: boolean): void;
  /** CR-194: 지금 열면 대화 옆에 붙는지(dock 칸, 떠 있는 창, 크게 보기 아님, 브라우저 창 폭 충분) */
  docks(): boolean;
}

export interface SidePaneSpec {
  /** 같은 id 로 다시 열면 내용만 새로 그린다 */
  id: string;
  title: () => string;
  icon?: string;
  /** 머리줄 닫기 단추 앞 단추 */
  tools?: HTMLElement[];
  render: (body: HTMLElement) => void;
  /** 아래 줄 */
  footer?: (foot: HTMLElement) => void;
  onClose?: () => void;
}

export interface ComposerToolSpec {
  id: string;
  order: number;
  render: () => HTMLElement;
}

export interface ComposerModeSpec {
  id: string;
  /** 입력칸 위 표시 글. 옆에 × 가 붙는다 */
  label: () => string;
  icon?: string;
  /** 보낼 때마다 대화 요청 본문에 더한다 */
  requestFields: () => Record<string, unknown>;
  /** × 또는 새 대화로 꺼졌을 때 */
  onClear?: () => void;
}

/** 응답 하나. 읽기 전용이다. */
export interface AnswerView {
  sessionId: string;
  turnId?: string;
  turnSeq?: number;
  question: string;
  /** 응답 원문(마크다운) */
  text: string;
  model?: string;
  citations: Citation[];
  artifacts: ChatArtifact[];
  stopped: boolean;
  error?: string;
  /** CR-194: 서버가 요청을 거절한 오류 코드. 없으면 비운다 */
  errorCode?: string;
  /** 마지막 질문의 마지막 버전 */
  latest: boolean;
  at: Date;
  /** 이 응답을 만든 요청에 더한 칸. 없으면 {} */
  requestBody: Readonly<Record<string, unknown>>;
  /** 끝 이벤트(done)에서 위젯 본체가 쓰지 않는 칸 그대로. 없으면 {} */
  extra: Readonly<Record<string, unknown>>;
}

export interface AnswerActionSpec {
  id: string;
  order: number;
  render: (a: AnswerView) => HTMLElement | null;
}

export interface AnswerDecoratorSpec {
  id: string;
  order: number;
  decorate: (body: HTMLElement, a: AnswerView) => void;
  /** 이 손질이 그릴 수 있는 형식 이름. 모아서 대화 요청 render_features 로 싣는다 */
  renderFeatures?: string[];
}

export interface ArtifactOpenerSpec {
  id: string;
  order: number;
  canOpen: (f: ChatArtifact) => boolean;
  open: (f: ChatArtifact, a: AnswerView) => void;
}

export interface ArtifactActionSpec {
  id: string;
  order: number;
  render: (f: ChatArtifact, a: AnswerView) => HTMLElement | null;
}

export interface MarkdownExtensionSpec {
  id: string;
  extension: TokenizerAndRendererExtension;
}

/**
 * CR-230: 응답 안 도구 줄의 이름과 입력 요약. 도구 이름(접두어 붙은 이름 그대로)과 입력을 받아 돌려준다.
 * 이 기능이 모르는 도구면 null 이다
 */
export interface ToolLabel {
  name: string;
  /** 이름 옆 회색 글. 없으면 입력의 첫 값 */
  arg?: string;
  /** 참이면 성공한 결과의 글을 보이지 않는다. 실패한 결과는 보인다 */
  hideOutput?: boolean;
}

export type ToolLabeler = (name: string, input: Record<string, unknown> | undefined) => ToolLabel | null;

export interface TitleTagSpec {
  text: string;
  icon?: string;
  onClick?: () => void;
}

/** CR-194: 질문한 사람(BIZ-278). 이름이 없으면 userRef 를 보인다 */
export interface Asker {
  userRef: string;
  userName?: string;
}

/** CR-194: 질문 보기. 질문 위 꾸밈과 되감기 허용을 기능이 정할 때 받는다 */
export interface QuestionView {
  sessionId: string;
  turnId?: string;
  asker?: Asker;
  /** 마지막 질문 */
  last: boolean;
}

export interface ConversationView {
  sessionId: string;
  title?: string;
  /** 맨 위 회색 줄 한 줄. 문구는 부르는 건이 준다 */
  notice?: string;
  turns: Array<{
    /** 없으면 그 응답의 다시 생성, 질문 수정, 평가를 숨긴다 */
    turnId?: string;
    turnSeq?: number;
    question: {
      text: string;
      at?: Date;
      attachments?: Array<{ filename: string; mediaType: string; available: boolean }>;
      asker?: Asker;
    };
    answer: {
      text: string;
      model?: string;
      at?: Date;
      stopped?: boolean;
      tools?: string[];
      extra?: Record<string, unknown>;
      requestBody?: Record<string, unknown>;
    };
    feedback?: { rating: FeedbackRating; reasonCodes?: string[]; comment?: string };
  }>;
}

export interface WorkflowApprovalEvent {
  runId: string;
  stepId: string;
  policyId: string;
  reason?: string;
  approvers: string[];
  timeoutAt?: string;
  /** 그 워크플로우 진행 칸의 승인 대기 줄 바로 아래에 끼운다 */
  mount: (el: HTMLElement) => boolean;
}

export interface WorkflowDoneEvent {
  runId: string;
  status: "completed" | "failed" | "cancelled";
  /** 실패나 거절 이유. 서버가 준 글 그대로이고 없으면 비운다 */
  reason?: string;
  /** 서버 error.reason 원문(approval_timeout, Human approval rejected, step_budget_exceeded 등). 기능이 이것으로 문구를 고른다. 없으면 비운다 */
  code?: string;
}

export interface WidgetEvents {
  /** 위젯 창을 열거나 닫았을 때. 늘 열려 있는 inline 은 오지 않는다 */
  panelToggle: { open: boolean };
  localeChange: { locale: Locale };
  newConversation: { previousSessionId: string; sessionId: string };
  answerStart: AnswerView;
  answerDelta: { answer: AnswerView; text: string };
  answerDone: AnswerView;
  streamEvent: {
    name: string;
    data: unknown;
    answer: AnswerView;
    /** 도는 중인 응답의 지금 위치에 끼운다. 응답이 끝났으면 거짓 */
    mount: (el: HTMLElement) => boolean;
  };
  modelChange: { model: string | undefined; thinking: boolean };
  titleChange: { sessionId: string; title: string };
  settingsLoaded: WidgetSettings;
  /** CR-194: 붙이는 앱이 위젯 요소를 다시 만들지 않고 속성(history-list 등)을 바꿨을 때 */
  optionsChange: void;
  workflowApproval: WorkflowApprovalEvent;
  /** 워크플로우 진행 칸의 런이 끝났을 때 */
  workflowDone: WorkflowDoneEvent;
  destroy: void;
}

export interface WidgetContext {
  locale(): Locale;
  /** 화면 언어를 바꾸고 그 브라우저에 기억한다 */
  setLocale(locale: Locale): void;
  strings<S extends object>(pack: StringPack<S>): S;
  text(value: LocalizedText | undefined): string | undefined;
  list(value: LocalizedList | undefined): string[];
  sessionId(): string;
  /** 붙이는 앱이 준 대화 번호(session-id). 주지 않았으면 null */
  givenSessionId(): string | null;
  isBusy(): boolean;
  isRecording(): boolean;
  widgetSettings(): WidgetSettings | null;
  connectionId(): string | null;
  /** CR-194: 붙이는 앱이 준 화면 키(screen-key). 없으면 null */
  screenKey(): string | null;
  /** CR-194: 붙이는 앱이 대화 목록을 끄지 않았으면 참(history-list) */
  historyList(): boolean;
  /** 붙이는 앱 옵션 allowApproval(속성 allow-approval). 기본 참 */
  allowApproval(): boolean;
  on<K extends keyof WidgetEvents>(name: K, cb: (payload: WidgetEvents[K]) => void): () => void;
  ui: {
    plusMenu: MenuSlot;
    moreMenu: MenuSlot;
    leftPane: { mount(spec: LeftPaneSpec): LeftPaneHandle };
    sidePane: { open(spec: SidePaneSpec): void; close(): void; currentId(): string | null };
    composer: {
      addTool(spec: ComposerToolSpec): void;
      setMode(spec: ComposerModeSpec): void;
      clearMode(): void;
      currentMode(): string | null;
    };
    answer: {
      addAction(spec: AnswerActionSpec): void;
      addDecorator(spec: AnswerDecoratorSpec): void;
      addArtifactOpener(spec: ArtifactOpenerSpec): void;
      addArtifactAction(spec: ArtifactActionSpec): void;
      addMarkdownExtension(spec: MarkdownExtensionSpec): void;
      /** CR-230: 도구 줄 이름. 먼저 건 것부터 묻고 처음 돌려준 이름을 쓴다 */
      addToolLabel(labeler: ToolLabeler): void;
    };
    header: {
      setTitleTag(spec: TitleTagSpec | null): void;
      /**
       * CR-230: 잠깐 보이는 상태 꼬리표(「화면 조작 중」 등). 있는 동안 제목 꼬리표 자리에 대신 보이고, null 이면 제목 꼬리표로
       * 돌아간다
       */
      setStatusTag(spec: TitleTagSpec | null): void;
      /** CR-194: 머리줄 아래 회색 띠 한 줄. null 이면 없앤다. 언어가 바뀌면 다시 부른다 */
      setNotice(text: (() => string) | null): void;
      /** CR-194: 머리줄 새 대화 단추 */
      setNewConversationVisible(visible: boolean): void;
    };
    /** CR-194: 질문 풍선 위에 붙인다. 돌려준 요소가 없으면 붙이지 않는다 */
    question: { addDecorator(render: (q: QuestionView) => HTMLElement | null): void };
    addErrorTexts(map: Record<string, () => string>): void;
    /** 응답 본문과 같은 모양(표 단추, 코드 강조, 등록된 마크다운 확장, 지금 언어 문구)으로 마크다운을 그린다 */
    renderMarkdown(target: HTMLElement, text: string): void;
    fontSize(): FontSize;
    /** 글자 크기를 바꾸고 그 브라우저에 기억한다 */
    setFontSize(size: FontSize): void;
    layer: HTMLElement;
    toast(text: string): void;
    /** 대화 칸 회색 안내 줄. action 을 주면 줄 끝에 단추를 단다(CR-194) */
    notice(text: string, action?: { label: string; run: () => void }): void;
    onEscape(fn: () => boolean): () => void;
  };
  chat: {
    send(text: string, opts?: { body?: Record<string, unknown> }): Promise<void>;
    abort(): Promise<void>;
    open(view: ConversationView): Promise<void>;
    selectModel(id: string): boolean;
    setThinking(on: boolean): boolean;
    setTitle(text: string): void;
    newConversation(): Promise<void>;
    attach(file: File): Promise<void>;
    attachUploaded(meta: Attachment): void;
    /** + 메뉴 「파일 올리기」와 같은 기준으로 본다. 받으면 null, 아니면 지금 언어 거절 문구 */
    checkAttachment(file: { name: string; type: string; size: number }): string | null;
    addRequestFields(fn: () => Record<string, unknown>): void;
    /**
     * 위젯이 뜰 때 받아야 대화 요청에 실을 수 있는 것(내 선호의 지난 모델 등)을 건다. 첫 질문은 이것이 끝나거나
     * 시한이 지날 때까지 기다렸다 보낸다(CR-188). 위젯 설정을 처음 받을 때(settingsLoaded)까지 건 것만 기다린다
     */
    waitBeforeSend(task: Promise<unknown>): void;
    /** CR-194: 이 위젯에서 보내는 질문의 묻는 사람. 질문 보기(QuestionView)에 실린다 */
    setAsker(asker: Asker | null): void;
    /** CR-194: 질문 수정과 다시 생성을 그 질문에 둘지. 거짓이면 숨긴다. null 이면 위젯 기본 */
    setRewindGuard(allow: ((q: QuestionView) => boolean) | null): void;
  };
  /** CR-230: 붙이는 앱 화면 조작(PRD-680). 위젯이 붙은 문서나, iframe 방식이면 부모 화면에서 돈다 */
  screen: {
    /** 붙이는 앱이 화면 조작을 켰고 실행할 길이 있으면 참 */
    enabled(): boolean;
    run(req: ScreenRequest): Promise<ScreenOutcome>;
    clearHighlight(): void;
    /**
     * 화면 키가 바뀔 때 위젯을 다시 띄우지 않고 지금 대화를 이어 갈지 묻는 함수를 건다(BIZ-336). 참을 돌려주면 이어 간다.
     * 하나만 건다. null 이면 뗀다
     */
    holdScreenKey(hold: (() => boolean) | null): void;
  };
  api: {
    /** body 가 FormData 면 multipart 로 그대로, 그 밖에는 JSON 으로 싣는다 */
    request<R>(method: string, path: string, body?: unknown): Promise<R>;
    /** body 는 request 와 같이 싣는다. signal 로 받는 중인 요청을 끊는다 */
    requestBlob(method: string, path: string, body?: unknown, opts?: { signal?: AbortSignal }): Promise<Blob>;
    /** CR-259: 본문을 오는 대로 받는다. 나머지는 requestBlob 과 같다 */
    requestStream(
      method: string,
      path: string,
      body?: unknown,
      opts?: { signal?: AbortSignal },
    ): Promise<ReadableStream<Uint8Array>>;
    /** 위젯 토큰에 그 scope 가 있으면 참. 토큰을 받기 전에는 거짓이라 settingsLoaded 뒤나 쓰는 때에 묻는다 */
    hasScope(scope: string): boolean;
    /** 위젯 토큰에 사용자 식별값(user_ref)이 있으면 참. hasScope 와 같이 토큰을 받기 전에는 거짓 */
    hasUserRef(): boolean;
    /** CR-194: 위젯 토큰의 user_ref. 없거나 토큰을 받기 전이면 null */
    userRef(): string | null;
    /** 위젯 서버 주소로 만든 절대 웹소켓 주소. http 는 ws, https 는 wss */
    wsUrl(path: string): string;
  };
}
