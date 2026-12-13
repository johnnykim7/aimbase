import type { DisplayMode, TokenResponse } from "../types";
import type { ScreenActionName, ScreenOutcome } from "./screen-agent";

/**
 * CR-203: 전용 페이지(frame.html)와 연결 스크립트(<aimbase-chat-frame>)가 postMessage 로 주고받는 규약.
 * 양쪽 번들이 함께 쓰므로 위젯 본체를 끌어오지 않는다.
 */

export const FRAME_MARK = "aimbase-chat-frame" as const;
export const FRAME_PROTOCOL_VERSION = 1 as const;
export const FRAME_SRC_ATTRIBUTE = "frame-src";
/** <aimbase-chat> 과 같다. 연결 요소도 display 가 없으면 칸 안에 뜬다. */
export const DEFAULT_FRAME_DISPLAY: DisplayMode = "inline";
/** frame-src 가 없으면 base-url 아래 이 경로를 끼운다. */
export const FRAME_PAGE_PATH = "/widget/v1/frame.html";
/** 연결 스크립트와 같은 폴더의 전용 페이지 이름 */
export const FRAME_PAGE_FILE = "frame.html";
/** 전용 페이지가 뜬 뒤 이 안에 init 이 오지 않으면 부모 화면이 없는 것으로 보고 안내를 보인다 */
export const INIT_TIMEOUT_MS = 3_000;
export const TOKEN_REPLY_TIMEOUT_MS = 10_000;
export const CONTEXT_REPLY_TIMEOUT_MS = 2_000;
/**
 * CR-230: 부모 화면이 화면 조작 결과를 이 안에 주지 않으면 실패로 본다. 서버 기다림(chat.screen-action-timeout-seconds,
 * 최대 25초)보다 길게 두어 서버가 먼저 마감한다
 */
export const SCREEN_REPLY_TIMEOUT_MS = 30_000;
/** CR-230: 화면 조작을 켜는 속성 값. screen-actions="on" */
export const SCREEN_ACTIONS_ON = "on";
/** CR-246: 창을 처음 열 때까지 토큰을 받지 않게 하는 속성 값. token-on-open="on" */
export const TOKEN_ON_OPEN_ON = "on";

/** <aimbase-chat> 이 받는 속성. 연결 스크립트는 이 이름들만 전용 페이지에 넘긴다. */
export const CHAT_ATTRIBUTE_NAMES = [
  "base-url",
  "token-endpoint",
  "display",
  "theme-mode",
  "rag-source-id",
  "session-id",
  "connection-id",
  "connection-group-id",
  "actions-enabled",
  "model",
  "suggestions",
  "empty-title",
  "empty-subtitle",
  "font-size",
  "locale",
  "allow-approval",
  "screen-key",
  "history-list",
  "bubble-offset-right",
  "bubble-offset-bottom",
  "primary-color",
  "header-notice",
  "bubble-button",
  "screen-actions",
  "token-on-open",
] as const;

export type ChatAttributeName = (typeof CHAT_ATTRIBUTE_NAMES)[number];

export function isChatAttribute(name: string): name is ChatAttributeName {
  return (CHAT_ATTRIBUTE_NAMES as readonly string[]).includes(name);
}

export interface FrameState {
  open: boolean;
  expanded: boolean;
  docked: boolean;
}

/** 머리줄 끌기. 전용 페이지가 포인터를 붙잡고 화면 좌표를 보내면 부모가 상자를 옮긴다. */
export type DragPhase = "start" | "move" | "end";

/** 부모 화면으로 다시 내보내는 요소 이벤트. 이 밖의 이름은 무시한다. */
export const RELAYED_EVENTS = ["new-conversation"] as const;

export type FrameMessage =
  | { type: "ready" }
  /** screen: 붙이는 쪽 스크립트가 화면 조작을 받을 수 있음(CR-230). 옛 스크립트는 싣지 않는다 */
  | { type: "init"; attrs: Record<string, string>; display: DisplayMode; screen?: boolean }
  | { type: "token:request"; id: string }
  | { type: "token:reply"; id: string; token?: TokenResponse; error?: string }
  | { type: "context:request"; id: string }
  | { type: "context:reply"; id: string; context?: Record<string, unknown> }
  | { type: "attr"; name: string; value: string | null }
  | { type: "open" }
  | { type: "close" }
  | ({ type: "state" } & FrameState)
  | { type: "expand"; expanded: boolean }
  | { type: "viewport"; width: number; height: number }
  | { type: "drag"; phase: DragPhase; screenX: number; screenY: number }
  | { type: "event"; name: string; detail?: unknown }
  | {
      type: "screen:request";
      id: string;
      action: ScreenActionName;
      args: Record<string, unknown>;
      approved: boolean;
      maxItems: number;
    }
  | { type: "screen:reply"; id: string; result: ScreenOutcome }
  | { type: "screen:clear" };

export type FrameMessageType = FrameMessage["type"];
export type InitMessage = Extract<FrameMessage, { type: "init" }>;

const MESSAGE_TYPES: ReadonlySet<string> = new Set<FrameMessageType>([
  "ready",
  "init",
  "token:request",
  "token:reply",
  "context:request",
  "context:reply",
  "attr",
  "open",
  "close",
  "state",
  "expand",
  "viewport",
  "drag",
  "event",
  "screen:request",
  "screen:reply",
  "screen:clear",
]);

export type FrameEnvelope = FrameMessage & { [FRAME_MARK]: typeof FRAME_PROTOCOL_VERSION };

export function seal(message: FrameMessage): FrameEnvelope {
  return { [FRAME_MARK]: FRAME_PROTOCOL_VERSION, ...message } as FrameEnvelope;
}

/** 표식과 아는 type 이 있는 봉투만 메시지로 돌려준다. 나머지는 null. */
export function unseal(data: unknown): FrameMessage | null {
  if (data === null || typeof data !== "object") return null;
  const record = data as Record<string, unknown>;
  if (record[FRAME_MARK] !== FRAME_PROTOCOL_VERSION) return null;
  if (typeof record.type !== "string" || !MESSAGE_TYPES.has(record.type)) return null;
  const { [FRAME_MARK]: _mark, ...message } = record;
  return message as FrameMessage;
}

export interface IncomingMessage {
  data: unknown;
  origin: string;
  source: unknown;
}

/** 받을 상대. origin 을 비우면 어느 출처든 받는다(전용 페이지가 init 을 기다릴 때만). */
export interface Peer {
  origin?: string;
  source: unknown;
}

/** 기대한 출처와 창에서 온 봉투만 메시지로 돌려준다 (BIZ-301). */
export function receive(event: IncomingMessage, peer: Peer): FrameMessage | null {
  if (peer.origin !== undefined && event.origin !== peer.origin) return null;
  if (event.source !== peer.source) return null;
  return unseal(event.data);
}

export interface NamedValue {
  name: string;
  value: string;
}

/**
 * 연결 요소의 속성에서 init 메시지를 만든다. 채팅창 속성만 넘기고 display 가 없으면 칸 안(inline).
 * screen 은 이 연결 요소가 화면 조작을 실행할 수 있는지다(CR-230)
 */
export function initMessage(attributes: Iterable<NamedValue>, screen = false): InitMessage {
  const attrs: Record<string, string> = {};
  for (const { name, value } of attributes) {
    if (isChatAttribute(name)) attrs[name] = value;
  }
  if (!attrs.display) attrs.display = DEFAULT_FRAME_DISPLAY;
  const init: InitMessage = { type: "init", attrs, display: attrs.display as DisplayMode };
  if (screen) init.screen = true;
  return init;
}

function base64UrlToBytes(text: string): Uint8Array {
  const base64 = text.replace(/-/g, "+").replace(/_/g, "/");
  const padded = base64.padEnd(Math.ceil(base64.length / 4) * 4, "=");
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

/** JWT 의 내용(payload)만 읽는다. 서명은 서버가 검사하므로 여기서는 보지 않는다. */
export function decodeTokenClaims(token: string): Record<string, unknown> | null {
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  try {
    const parsed: unknown = JSON.parse(new TextDecoder().decode(base64UrlToBytes(parts[1])));
    return parsed !== null && typeof parsed === "object" ? (parsed as Record<string, unknown>) : null;
  } catch {
    return null;
  }
}

export function tokenOrigin(token: string): string | null {
  const origin = decodeTokenClaims(token)?.origin;
  return typeof origin === "string" ? origin : null;
}

/** 토큰의 origin claim 이 부모 출처와 같은가 (BIZ-301). claim 이 없거나 토큰이 깨지면 거절. */
export function tokenMatchesOrigin(token: string, parentOrigin: string): boolean {
  const origin = tokenOrigin(token);
  return origin !== null && origin === parentOrigin;
}

/**
 * 끼울 전용 페이지 주소. frame-src 가 있으면 그것이다. 없으면 연결 스크립트와 같은 폴더의 frame.html 이고,
 * 스크립트를 붙이는 앱 서버에 복사해 두어 base-url 과 출처가 다르면 base-url 아래 전용 페이지다.
 * 스크립트 폴더를 따르는 것은 버전 폴더(CR-202)에서 받은 스크립트가 같은 버전의 전용 페이지를 끼우게 하려는 것이다.
 */
export function frameSrcOf(
  frameSrc: string | null,
  baseUrl: string | null,
  pageUrl: string,
  scriptUrl: string | null = null,
): URL | null {
  try {
    if (frameSrc) return new URL(frameSrc, pageUrl);
    const base = baseUrl ? new URL(baseUrl, pageUrl) : null;
    const script = scriptUrl ? new URL(scriptUrl, pageUrl) : null;
    if (script && (!base || base.origin === script.origin)) return new URL(FRAME_PAGE_FILE, script);
    if (base) return new URL(FRAME_PAGE_PATH, base);
  } catch {
    return null;
  }
  return null;
}

/** postMessage 로 보낼 수 있게 화면 자료를 JSON 값으로만 남긴다. 함수, DOM 같은 값은 빠진다. */
export function plainContext(value: unknown): Record<string, unknown> | undefined {
  if (value === null || value === undefined || typeof value !== "object") return undefined;
  try {
    const plain: unknown = JSON.parse(JSON.stringify(value));
    return plain !== null && typeof plain === "object" && !Array.isArray(plain)
      ? (plain as Record<string, unknown>)
      : undefined;
  } catch {
    return undefined;
  }
}
