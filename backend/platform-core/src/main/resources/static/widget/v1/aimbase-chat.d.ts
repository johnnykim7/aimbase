import { TokenizerAndRendererExtension } from 'marked';

/**
 * 화면 언어와 문구표(CR-177, BIZ-160, BIZ-161).
 * 받는 언어는 ko, en 둘이다. 그 밖의 값은 없는 것으로 본다.
 */
type Locale = "ko" | "en";
/** 붙이는 앱이 주는 글. 글 하나이거나 언어별 값이다. */
type LocalizedText = string | Partial<Record<Locale, string>>;
type LocalizedList = string[] | Partial<Record<Locale, string[]>>;
interface StringPack<S> {
    readonly ko: S;
    readonly en: S;
}

/**
 * CR-230: 붙이는 앱 화면에서 AI 의 화면 지시를 실행한다(PRD-680, PRD-681). 위젯이 붙은 문서에서 돈다.
 * iframe 방식에서는 붙이는 쪽 스크립트(frame-host)가 같은 코드를 쓴다. 위젯 본체를 끌어오지 않는다.
 *
 * 조작은 프로그램 이벤트(포인터, 마우스, 키, input, change)로만 한다. 12/06 시험에서 백오피스2 주문 관리 화면의
 * 입력, 선택 목록, 달력, 탭, 조회, 팝업, 메뉴 이동이 이 방식으로 사람이 한 것처럼 동작했다.
 */
type ScreenActionName = "read" | "click" | "type" | "press" | "highlight";
type ScreenErrorCode = "not_found" | "disabled" | "not_allowed" | "no_option" | "failed";
interface ScreenRequest {
    action: ScreenActionName;
    args: Record<string, unknown>;
    /** 승인을 받은 뒤 다시 보낸 누르기면 참. 승인 표시 요소도 누른다 */
    approved: boolean;
    /** 화면 상태 하나에 싣는 요소 최대 개수 */
    maxItems: number;
}
type ScreenOutcome = {
    status: "done";
    result: Record<string, unknown>;
} | {
    status: "failed";
    code: ScreenErrorCode;
    message?: string;
} | {
    status: "needs_approval";
    label: string;
};

/**
 * Aimbase Chat Widget — 공개 타입
 */

interface TokenResponse {
    token: string;
    /** ISO-8601 또는 epoch ms */
    expires_at: string | number;
    /** exp - 300초. 위젯이 이 시점에 authResolver 재호출 */
    refresh_after: number;
    scopes?: string[];
}
type AuthResolver = () => Promise<TokenResponse>;
type DisplayMode = "bubble" | "inline" | "panel";
/**
 * 질문을 보낼 때 함께 실을 화면 자료. 바로 돌려줘도 되고 Promise 로 돌려줘도 된다(CR-203: iframe 방식은
 * 부모 화면에 메시지로 묻기 때문에 기다려야 한다). 돌려준 값이 없으면 자료 없이 보낸다.
 */
interface ContextProvider {
    (): Record<string, unknown> | undefined | Promise<Record<string, unknown> | undefined>;
}
/** CR-203: 열림, 크게 보기, 왼쪽 칸 붙임. 전용 페이지가 부모 화면에 알린다. */
interface FrameWindowState {
    open: boolean;
    expanded: boolean;
    docked: boolean;
}
/**
 * CR-203: 채팅창 전용 페이지(frame.html) 안에서 뜰 때 위젯이 부모 화면과 잇는 길.
 * 이것을 주면 위젯은 창을 꽉 채우고, 자리와 크기, 그림자, 뒷막, 잡는 자리는 부모 화면이 그린다.
 */
interface FrameBridge {
    stateChanged(state: FrameWindowState): void;
    /** 머리줄 끌기. 화면 좌표다. 상자가 움직여도 값이 흔들리지 않는다 */
    drag(phase: "start" | "move" | "end", screenX: number, screenY: number): void;
    /** 부모 화면의 폭. 왼쪽 칸을 붙여 창을 넓힐 자리가 있는지 이것으로 본다. iframe 창 폭은 채팅창 폭일 뿐이다 */
    viewportWidth?(): number;
    /**
     * 위젯이 뜰 때마다 한 번. 부모 화면의 뒷막을 누르면 크게 보기를 끄고,
     * 부모 화면 크기가 바뀌면 왼쪽 칸을 붙일지 다시 본다
     */
    attach?(controls: {
        setExpanded(v: boolean): void;
        viewportChanged(): void;
    }): void;
    /**
     * CR-230: 부모 화면에서 화면 조작을 실행하는 길. 부모 화면의 붙이는 쪽 스크립트가 화면 조작을 받을 수 있을 때만
     * 있다(init 의 screen). 없으면 속성 screen-actions 를 켜도 화면 조작은 꺼진 채다
     */
    screen?: {
        run(req: ScreenRequest): Promise<ScreenOutcome>;
        clearHighlight(): void;
    };
}
interface Citation {
    index?: number;
    chunk_id?: string;
    source_id: string;
    document_name?: string;
    score: number;
    content_preview: string;
    page_number?: number;
    metadata?: Record<string, unknown>;
}
/** CR-132: CLI 가 생성한 다운로드 산출물(pptx/xlsx/pdf/docx …) 메타. */
interface ChatArtifact {
    name: string;
    size: number;
    /** 서버 상대 경로. 위젯이 baseUrl 앞에 붙여 위젯 토큰으로 GET. */
    download_url: string;
}
interface ChatDelta {
    type: "delta" | "thinking" | "tool_use_start" | "tool_result" | "done" | "error" | "event";
    text?: string;
    tool?: {
        id?: string;
        name?: string;
        input?: Record<string, unknown>;
    };
    toolResult?: {
        tool_use_id: string;
        output: string;
        is_error: boolean;
    };
    done?: {
        rag_used?: boolean;
        citations?: Citation[];
        /** CR-132: 이 턴에 생성된 산출물. 위젯이 다운로드 칩으로 렌더. */
        artifacts?: ChatArtifact[];
        /** CR-175: 이 답의 번호. 평가와 후속 질문이 이 번호로 답을 가리킨다. */
        turn_id?: string;
        /** CR-175: 이 답을 이룬 메시지 묶음의 첫 순번. 다시 생성, 질문 수정이 이 순번부터 되감는다. */
        turn_seq?: number;
        /** CR-175: 실제로 답한 모델. */
        model?: string;
        /** CR-177: 위젯 본체가 쓰지 않는 끝 이벤트 칸. 기능이 응답 보기(extra)로 읽는다. */
        extra?: Record<string, unknown>;
    };
    error?: string;
    /** CR-177: 응답 중 서버가 보낸 오류 이벤트의 코드 */
    errorCode?: string;
    /** CR-177: 위젯 본체가 모르는 이벤트. 기능에 그대로 알린다. */
    event?: {
        name: string;
        data: unknown;
    };
}
interface WorkflowStepEvent {
    run_id: string;
    parent_run_id?: string;
    step_id: string;
    status: "running" | "completed" | "failed";
    started_at?: string;
    completed_at?: string;
    duration_ms?: number;
    sub_workflow_id?: string;
    output_preview?: Record<string, unknown>;
    error?: string;
}
interface ApprovalEvent {
    run_id: string;
    step_id: string;
    policy_id: string;
    reason?: string;
    approvers: string[];
    timeout_at?: string;
    /** 승인 번호. 구독 때 다시 받은 승인과 실시간으로 받은 승인이 같은지 이것으로 가린다. 옛 서버는 보내지 않는다 */
    approval_id?: string;
}
interface WidgetOptions {
    /** Aimbase 서버 베이스 URL (예: https://aimbase.company.com) */
    baseUrl: string;
    /** 소비앱 BFF 프록시를 호출하여 단기 위젯 토큰을 가져오는 함수 */
    authResolver: AuthResolver;
    /** 요청마다 주입할 컨텍스트 (현재 화면 orderId 등) */
    contextProvider?: ContextProvider;
    /** 기본 bubble (우하단). inline 은 target 필수. panel 은 측면 고정 */
    display?: DisplayMode;
    /** CR-203: 전용 페이지 안에서 뜰 때만. target 없이 창을 꽉 채운다 */
    frame?: FrameBridge;
    /** display === 'inline' 또는 'panel' 일 때 마운트할 컨테이너 */
    target?: string | HTMLElement;
    /** 초기 session_id. 미지정 시 crypto.randomUUID() 생성 */
    sessionId?: string;
    /** 대상 RAG 소스 ID — chat request 의 rag_source_id 로 전달 */
    ragSourceId?: string;
    /** 사용할 Connection ID — chat request 의 connection_id 로 전달. 미지정 시 테넌트 default. */
    connectionId?: string;
    /**
     * CR-194: 계정 묶음 번호. 주면 대화, 위젯 설정, 다음 질문 제안이 그 묶음으로 가고 한 계정의 사용 한도가 차면
     * 다음 계정이 답한다. connectionId 와 같이 주면 묶음을 쓰고 요청에 connection_id 를 싣지 않는다(BIZ-281).
     */
    connectionGroupId?: string;
    /** MCP 도구 자동 호출 활성화 — chat request 의 actions_enabled=true 로 전달. 기본 false. */
    actionsEnabled?: boolean;
    /** 모델 명시 지정 — chat request 의 model 로 전달. 미지정 시 "auto". */
    model?: string;
    /** CR-175: 첫 화면 추천 질문. 최대 4개까지 보인다. CR-177: 언어별 목록({ ko: [...], en: [...] })도 받는다. */
    suggestions?: LocalizedList;
    /** CR-175: 첫 화면 안내 제목. 없으면 위젯 기본 문구. CR-177: 언어별 값({ ko, en })도 받는다. */
    emptyTitle?: LocalizedText;
    /** CR-175: 첫 화면 안내 한 줄. 없으면 비운다. CR-177: 언어별 값({ ko, en })도 받는다. */
    emptySubtitle?: LocalizedText;
    /** CR-177: 화면 언어 기본값(ko, en). 사용자가 더 보기에서 바꾸면 그 브라우저에서는 그 값을 따른다. */
    locale?: string;
    /** CR-175: 글자 크기 기본값. 사용자가 더보기에서 바꾸면 그 브라우저에서는 그 값을 따른다. */
    fontSize?: FontSize;
    /**
     * CR-194: 화면 키(BIZ-277). 주면 대화 목록을 이 화면의 대화로 거르고, 위젯이 뜰 때 이 탭이 이 화면에서 보던 대화나
     * 가장 최근 대화를 연다. 새 대화는 첫 질문에 이 키를 남긴다
     */
    screenKey?: string;
    /** CR-194: false 면 대화 목록과 목록 단추를 숨긴다. 기본 true */
    historyList?: boolean;
    /** CR-202: 떠 있는 위젯 말풍선의 오른쪽, 아래 여백(px). 0 이상, 기본 20. 기억한 창 자리가 없으면 창도 이 여백에 맞춰 연다 */
    bubbleOffset?: {
        right?: number;
        bottom?: number;
    };
    /** CR-202: 주 색(CSS 색). 어두운 테마에도 같다. theme.cssVars 에 같은 변수가 있으면 그 값이 이긴다 */
    primaryColor?: string;
    /** CR-202: 머리줄 아래 안내 문구. 기능 틀 안내(함께 보는 대화)보다 먼저다. 언어별 값({ ko, en })도 받는다 */
    headerNotice?: LocalizedText;
    /** CR-202: false 면 말풍선을 숨긴다. 창은 open(), close() 로 연다. 기본 true */
    bubbleButton?: boolean;
    /** 위젯 안에서 승인과 거절 단추를 둘지. 기본 true(CR-185). false 면 붙이는 앱이 onApprovalRequired 로 자기 결재 화면을 쓴다 */
    allowApproval?: boolean;
    /**
     * CR-230: AI 가 이 화면을 읽고 누르고 입력하고 위치를 안내한다(PRD-680). 기본 false. 요소에 data-aimbase-hidden 을
     * 달면 그 안은 읽지도 만지지도 않고, data-aimbase-confirm 을 달면 누르기 전에 승인 요청 카드로 묻는다
     */
    screenActions?: boolean;
    /**
     * CR-246: 참이면 창을 처음 열 때(말풍선 누름, open(), 열기 전 sendMessage)까지 토큰을 받지 않고 서버를 부르지 않는다
     * (BIZ-360). 붙을 때 열려 있는 옆 칸과 칸 안은 붙을 때 받는다. 기본 false
     */
    tokenOnOpen?: boolean;
    theme?: {
        mode?: "light" | "dark" | "auto";
        cssVars?: Record<string, string>;
    };
    on?: {
        onMessage?: (delta: ChatDelta) => void;
        onWorkflowStep?: (ev: WorkflowStepEvent) => void;
        onApprovalRequired?: (ev: ApprovalEvent) => void;
        onError?: (err: Error) => void;
        onTokenExpiring?: () => void;
        /** CR-175: 새 대화를 시작했을 때. 앞 대화는 서버에 남는다. */
        onNewConversation?: (ev: {
            previousSessionId: string;
            sessionId: string;
        }) => void;
    };
}
type FontSize = "small" | "medium" | "large";
type FeedbackRating = "UP" | "DOWN";
/** CR-175: GET /api/v1/chat/widget-settings 응답. */
interface WidgetSettings {
    models: Array<{
        id: string;
        label: string;
    }>;
    default_model: string;
    thinking_supported: boolean;
    /** 깊게 생각하기 단추의 처음 상태. 연결 설정, 없으면 연결 방식의 기본(Claude CLI 는 켬). */
    thinking_default?: boolean;
    feedback_reasons: Array<{
        code: string;
        label: string;
    }>;
    feedback_comment_max_chars: number;
    follow_ups_enabled: boolean;
    /** CR-183: 받는 확장자와 묶음(image, pdf, data, text)별 크기 상한(바이트). 없는 서버면 검사는 서버가 한다 */
    attachments?: {
        accept: string[];
        max_bytes: Partial<Record<"image" | "pdf" | "data" | "text", number>>;
    };
}
/** CR-194: 위젯 요소를 다시 만들지 않고 바꾸는 옵션. 준 칸만 바꾼다 */
interface WidgetUpdate {
    connectionId?: string | null;
    connectionGroupId?: string | null;
    historyList?: boolean;
    emptySubtitle?: LocalizedText | null;
    /** CR-202: null 이면 기능 틀 안내로 돌아간다 */
    headerNotice?: LocalizedText | null;
    /** CR-202 */
    bubbleButton?: boolean;
    /** CR-230 */
    screenActions?: boolean;
}
interface WidgetHandle {
    open(): void;
    close(): void;
    /** CR-194 */
    isOpen(): boolean;
    /** CR-194: 다음 질문부터 바뀐 옵션을 쓴다 */
    update(patch: WidgetUpdate): void;
    /**
     * CR-230 BIZ-336: 화면 키가 바뀌었을 때 위젯을 다시 띄우지 않고 지금 대화를 이어 갈지. AI 가 화면을 옮기는 중이면
     * 화면 키만 바꾸고 참을 돌려준다. 거짓이면 붙이는 쪽이 CR-194 계약 6-1 대로 다시 띄운다
     */
    keepScreenKey(next: string | null): boolean;
    sendMessage(text: string): Promise<void>;
    /** CR-246: 토큰 받기를 시작했는지. tokenOnOpen 위젯을 다시 만들 때 처음 열기를 다시 기다리지 않게 붙이는 쪽이 본다 */
    hasStarted(): boolean;
    abort(): Promise<void>;
    subscribeWorkflow(runId: string): () => void;
    destroy(): void;
}
/** CR-061: 업로드된 첨부 파일의 서버 응답 메타 */
interface Attachment {
    attachment_id: string;
    filename: string;
    media_type: string;
    size_bytes: number;
    /** PDF 업로드 시에만 채워짐 (업로드 즉시 추출 정책에 따라 null 가능) */
    pages?: number | null;
    expires_at: string;
}
/** CR-060: STT 변환 결과 (POST /api/v1/chat/stt 응답) */
interface SttResult {
    text: string;
    /** Whisper 자동 감지 or 요청한 language */
    language: string;
    /** verbose_json duration (seconds). 일부 응답에서 누락 가능 */
    duration_sec?: number;
}
/** CR-060: 위젯 STT 녹음 상태 머신 */
type SttRecordingState = "idle" | "requesting-permission" | "recording" | "uploading" | "error";

declare function createWidget(initialOptions: WidgetOptions): WidgetHandle;

/**
 * <aimbase-chat> 커스텀 엘리먼트.
 *
 * 기본 사용 — 스크립트에 baseUrl / token-endpoint 속성만 주면 동작.
 *   <aimbase-chat base-url="https://aimbase.company.com" token-endpoint="/my-bff/aimbase-token"></aimbase-chat>
 *
 * 고급 사용 — JS 에서 프로퍼티로 authResolver 직접 주입 가능:
 *   document.querySelector('aimbase-chat').authResolver = async () => ({ ... });
 */
declare class AimbaseChatElement extends HTMLElement {
    private handle;
    /**
     * CR-246: 이 요소의 위젯이 토큰 받기를 시작했다. 화면 키로 다시 만들거나 다시 붙여도 처음 열기를 다시 기다리지 않고
     * 지금처럼 바로 받는다(BIZ-360)
     */
    private started;
    /** 사용자가 JS 로 직접 설정할 수 있는 프로퍼티 */
    authResolver: WidgetOptions["authResolver"] | null;
    contextProvider: WidgetOptions["contextProvider"] | null;
    ragSourceId: string | null;
    /** CR-203: 전용 페이지(frame.html)가 넣는다. 붙이는 앱은 쓰지 않는다 */
    frameBridge: FrameBridge | null;
    constructor();
    static get observedAttributes(): string[];
    /**
     * CR-194 계약 6-1: 붙이는 앱은 화면을 옮겨도 위젯 요소 하나를 그대로 두고 속성만 바꾼다. 화면 키가 바뀌면 그 화면의
     * 토큰과 대화로 위젯을 다시 띄운다(응답 멈춤, 토큰 다시 받기, 위젯 설정 다시 읽기). 열려 있던 창은 연 채로 둔다.
     * 연결, 계정 묶음, 대화 목록 끄기, 첫 화면 안내 줄은 그 자리에서 바꾼다. 그 밖의 속성은 지금처럼 붙을 때만 읽는다.
     * CR-202: 머리 안내 문구와 말풍선 숨김도 그 자리에서 바꾼다. 말풍선 여백과 주 색은 붙을 때만 읽는다.
     * CR-230: AI 가 화면을 옮기는 중에 바뀐 화면 키는 위젯을 다시 띄우지 않고 지금 대화를 이어 간다(BIZ-336).
     * 화면 조작 켜기도 그 자리에서 바꾼다.
     */
    attributeChangedCallback(name: string, oldValue: string | null, newValue: string | null): void;
    connectedCallback(): void;
    disconnectedCallback(): void;
    /** JS 에서 프로그램적으로 워크플로우 구독 */
    subscribeWorkflow(runId: string): () => void;
    open(): void;
    close(): void;
}
/** 엘리먼트 등록 — 중복 등록 방지. */
declare function defineAimbaseChat(): void;

/**
 * 위젯 틀이 기능에 주는 자리(CR-177, PRD-400, BIZ-162).
 * 쓰는 법은 docs/guides/chat-widget-frame.md 다. 이 파일의 모양을 바꾸면 그 문서도 같이 고친다.
 */

interface WidgetFeature {
    id: string;
    /** 위젯 그림자 영역 안에 덧붙는 이 기능의 스타일 */
    css?: string;
    install(ctx: WidgetContext): void;
}
interface MenuItemSpec {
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
interface MenuRowSpec {
    id: string;
    order: number;
    group?: number;
    visible?: () => boolean;
    /** 열 때마다 새로 만든다 */
    render: () => HTMLElement;
}
interface MenuSlot {
    addItem(spec: MenuItemSpec): void;
    addRow(spec: MenuRowSpec): void;
    close(): void;
}
interface LeftPaneSpec {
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
interface LeftPaneHandle {
    open(): void;
    close(): void;
    isOpen(): boolean;
    /** CR-194: 거짓이면 칸을 닫고 머리줄 여닫기 단추를 숨긴다 */
    setAvailable(available: boolean): void;
    /** CR-194: 지금 열면 대화 옆에 붙는지(dock 칸, 떠 있는 창, 크게 보기 아님, 브라우저 창 폭 충분) */
    docks(): boolean;
}
interface SidePaneSpec {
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
interface ComposerToolSpec {
    id: string;
    order: number;
    render: () => HTMLElement;
}
interface ComposerModeSpec {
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
interface AnswerView {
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
interface AnswerActionSpec {
    id: string;
    order: number;
    render: (a: AnswerView) => HTMLElement | null;
}
interface AnswerDecoratorSpec {
    id: string;
    order: number;
    decorate: (body: HTMLElement, a: AnswerView) => void;
    /** 이 손질이 그릴 수 있는 형식 이름. 모아서 대화 요청 render_features 로 싣는다 */
    renderFeatures?: string[];
}
interface ArtifactOpenerSpec {
    id: string;
    order: number;
    canOpen: (f: ChatArtifact) => boolean;
    open: (f: ChatArtifact, a: AnswerView) => void;
}
interface ArtifactActionSpec {
    id: string;
    order: number;
    render: (f: ChatArtifact, a: AnswerView) => HTMLElement | null;
}
interface MarkdownExtensionSpec {
    id: string;
    extension: TokenizerAndRendererExtension;
}
/**
 * CR-230: 응답 안 도구 줄의 이름과 입력 요약. 도구 이름(접두어 붙은 이름 그대로)과 입력을 받아 돌려준다.
 * 이 기능이 모르는 도구면 null 이다
 */
interface ToolLabel {
    name: string;
    /** 이름 옆 회색 글. 없으면 입력의 첫 값 */
    arg?: string;
    /** 참이면 성공한 결과의 글을 보이지 않는다. 실패한 결과는 보인다 */
    hideOutput?: boolean;
}
type ToolLabeler = (name: string, input: Record<string, unknown> | undefined) => ToolLabel | null;
interface TitleTagSpec {
    text: string;
    icon?: string;
    onClick?: () => void;
}
/** CR-194: 질문한 사람(BIZ-278). 이름이 없으면 userRef 를 보인다 */
interface Asker {
    userRef: string;
    userName?: string;
}
/** CR-194: 질문 보기. 질문 위 꾸밈과 되감기 허용을 기능이 정할 때 받는다 */
interface QuestionView {
    sessionId: string;
    turnId?: string;
    asker?: Asker;
    /** 마지막 질문 */
    last: boolean;
}
interface ConversationView {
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
            attachments?: Array<{
                filename: string;
                mediaType: string;
                available: boolean;
            }>;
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
        feedback?: {
            rating: FeedbackRating;
            reasonCodes?: string[];
            comment?: string;
        };
    }>;
}
interface WorkflowApprovalEvent {
    runId: string;
    stepId: string;
    policyId: string;
    reason?: string;
    approvers: string[];
    timeoutAt?: string;
    /** 그 워크플로우 진행 칸의 승인 대기 줄 바로 아래에 끼운다 */
    mount: (el: HTMLElement) => boolean;
}
interface WorkflowDoneEvent {
    runId: string;
    status: "completed" | "failed" | "cancelled";
    /** 실패나 거절 이유. 서버가 준 글 그대로이고 없으면 비운다 */
    reason?: string;
    /** 서버 error.reason 원문(approval_timeout, Human approval rejected, step_budget_exceeded 등). 기능이 이것으로 문구를 고른다. 없으면 비운다 */
    code?: string;
}
interface WidgetEvents {
    /** 위젯 창을 열거나 닫았을 때. 늘 열려 있는 inline 은 오지 않는다 */
    panelToggle: {
        open: boolean;
    };
    localeChange: {
        locale: Locale;
    };
    newConversation: {
        previousSessionId: string;
        sessionId: string;
    };
    answerStart: AnswerView;
    answerDelta: {
        answer: AnswerView;
        text: string;
    };
    answerDone: AnswerView;
    streamEvent: {
        name: string;
        data: unknown;
        answer: AnswerView;
        /** 도는 중인 응답의 지금 위치에 끼운다. 응답이 끝났으면 거짓 */
        mount: (el: HTMLElement) => boolean;
    };
    modelChange: {
        model: string | undefined;
        thinking: boolean;
    };
    titleChange: {
        sessionId: string;
        title: string;
    };
    settingsLoaded: WidgetSettings;
    /** CR-194: 붙이는 앱이 위젯 요소를 다시 만들지 않고 속성(history-list 등)을 바꿨을 때 */
    optionsChange: void;
    workflowApproval: WorkflowApprovalEvent;
    /** 워크플로우 진행 칸의 런이 끝났을 때 */
    workflowDone: WorkflowDoneEvent;
    destroy: void;
}
interface WidgetContext {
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
        leftPane: {
            mount(spec: LeftPaneSpec): LeftPaneHandle;
        };
        sidePane: {
            open(spec: SidePaneSpec): void;
            close(): void;
            currentId(): string | null;
        };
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
        question: {
            addDecorator(render: (q: QuestionView) => HTMLElement | null): void;
        };
        addErrorTexts(map: Record<string, () => string>): void;
        /** 응답 본문과 같은 모양(표 단추, 코드 강조, 등록된 마크다운 확장, 지금 언어 문구)으로 마크다운을 그린다 */
        renderMarkdown(target: HTMLElement, text: string): void;
        fontSize(): FontSize;
        /** 글자 크기를 바꾸고 그 브라우저에 기억한다 */
        setFontSize(size: FontSize): void;
        layer: HTMLElement;
        toast(text: string): void;
        /** 대화 칸 회색 안내 줄. action 을 주면 줄 끝에 단추를 단다(CR-194) */
        notice(text: string, action?: {
            label: string;
            run: () => void;
        }): void;
        onEscape(fn: () => boolean): () => void;
    };
    chat: {
        send(text: string, opts?: {
            body?: Record<string, unknown>;
        }): Promise<void>;
        abort(): Promise<void>;
        open(view: ConversationView): Promise<void>;
        selectModel(id: string): boolean;
        setThinking(on: boolean): boolean;
        setTitle(text: string): void;
        newConversation(): Promise<void>;
        attach(file: File): Promise<void>;
        attachUploaded(meta: Attachment): void;
        /** + 메뉴 「파일 올리기」와 같은 기준으로 본다. 받으면 null, 아니면 지금 언어 거절 문구 */
        checkAttachment(file: {
            name: string;
            type: string;
            size: number;
        }): string | null;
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
        requestBlob(method: string, path: string, body?: unknown, opts?: {
            signal?: AbortSignal;
        }): Promise<Blob>;
        /** CR-259: 본문을 오는 대로 받는다. 나머지는 requestBlob 과 같다 */
        requestStream(method: string, path: string, body?: unknown, opts?: {
            signal?: AbortSignal;
        }): Promise<ReadableStream<Uint8Array>>;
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

/**
 * 토큰 수명주기 관리 — 만료 5분 전 자동 재호출.
 * 메모리 내 클로저 보관 (localStorage 사용 금지 — XSS 노출).
 */
declare class TokenStore {
    private readonly resolver;
    private token;
    private expiresAtMs;
    private refreshTimer;
    private onExpiring?;
    constructor(resolver: AuthResolver, onExpiring?: () => void);
    getToken(): Promise<string>;
    /** 현재 토큰이 특정 scope 를 포함하는지 (지연 초기화됨 — 미초기화면 false) */
    hasScope(scope: string): boolean;
    /**
     * 토큰을 받을 때 붙이는 앱이 사용자 식별값(user_ref)을 줬는지. 토큰을 받기 전에는 거짓.
     * 서명은 서버가 검사하므로 여기서는 화면을 정하는 데만 쓴다.
     */
    hasUserRef(): boolean;
    /** CR-194: 토큰의 user_ref. 없거나 토큰을 받기 전이면 null */
    userRef(): string | null;
    private claimsOf;
    private claims;
    /** 토큰 메타 미리 로드 (getToken 호출로 초기화만 수행) */
    ensureLoaded(): Promise<void>;
    private refresh;
    private scheduleRefresh;
    /** 받아 둔 토큰을 버린다. 다음 getToken() 이 새로 받는다(CR-230 BIZ-336: 화면이 바뀐 뒤 그 화면의 토큰) */
    reset(): void;
    destroy(): void;
}

interface SttArgs {
    baseUrl: string;
    sessionId: string;
    /** 녹음된 오디오 Blob (MediaRecorder 결과) */
    blob: Blob;
    /** "auto" 또는 ISO-639-1 코드. 미지정 시 서버 기본값 사용 */
    language?: string;
    /** MIME 에 맞는 확장자로 붙이는 파일명 (디폴트: rec.<ext>) */
    filename?: string;
}
/**
 * CR-060: 위젯 STT (Whisper) 클라이언트.
 * 엔드포인트: POST /api/v1/chat/stt (multipart/form-data, scope=chat:stt)
 *
 * 녹음 완료 후 1회 일괄 전송 방식 — 스트리밍 미지원(Whisper 한계).
 * XHR 로 구현해 업로드 진행률(onProgress) 을 얻는다.
 */
declare class SttClient {
    private readonly tokens;
    constructor(tokens: TokenStore);
    transcribe(args: SttArgs, onProgress?: (pct: number) => void): Promise<SttResult>;
}
declare class SttError extends Error {
    readonly code: string;
    readonly status: number;
    constructor(code: string, message: string, status: number);
}

/** 전역 네임스페이스 편의 API — <script> 로드 시 `window.AimbaseChat.init(...)` 로 호출 가능. */
declare function init(options: WidgetOptions): WidgetHandle;

export { AimbaseChatElement, type AnswerActionSpec, type AnswerDecoratorSpec, type AnswerView, type ApprovalEvent, type ArtifactActionSpec, type ArtifactOpenerSpec, type AuthResolver, type ChatArtifact, type ChatDelta, type Citation, type ComposerModeSpec, type ComposerToolSpec, type ConversationView, type DisplayMode, type FeedbackRating, type FontSize, type LeftPaneHandle, type LeftPaneSpec, type Locale, type LocalizedList, type LocalizedText, type MarkdownExtensionSpec, type MenuItemSpec, type MenuRowSpec, type MenuSlot, type SidePaneSpec, type StringPack, SttClient, SttError, type SttRecordingState, type SttResult, type TitleTagSpec, type TokenResponse, type WidgetContext, type WidgetEvents, type WidgetFeature, type WidgetHandle, type WidgetOptions, type WidgetSettings, type WorkflowApprovalEvent, type WorkflowDoneEvent, type WorkflowStepEvent, createWidget, defineAimbaseChat, init };
