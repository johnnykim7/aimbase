import { afterEach, describe, expect, it, vi } from "vitest";
import { ChatClient } from "./chat-client";
import type { TokenStore } from "./token-store";

const tokens = { getToken: async () => "t" } as unknown as TokenStore;

function stubFetch() {
  const fetchMock = vi.fn(async () => new Response("", { status: 200 }));
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

const bodyOf = (fetchMock: ReturnType<typeof stubFetch>, i = 0) => {
  const [, init] = fetchMock.mock.calls[i] as unknown as [string, RequestInit];
  return JSON.parse(init.body as string) as Record<string, unknown>;
};

afterEach(() => vi.unstubAllGlobals());

describe("TC-CHT-178 위젯 화면 자료 보내기", () => {
  it("화면 맥락을 screen_context 로 싣고 시스템 메시지를 만들지 않는다", async () => {
    const fetchMock = stubFetch();
    const context = { instructions: "사건 화면이다", screen: "case-detail", data: { summary: "원고 주장" } };

    await new ChatClient(tokens).sendMessage({ baseUrl: "http://a", sessionId: "s-1", text: "요지", context }, () => {});

    const body = bodyOf(fetchMock);
    expect(body.screen_context).toEqual(context);
    expect(body.messages).toEqual([{ role: "user", content: [{ type: "text", text: "요지" }] }]);
  });

  it("빈 객체나 없으면 screen_context 를 싣지 않는다", async () => {
    const fetchMock = stubFetch();
    const chat = new ChatClient(tokens);

    await chat.sendMessage({ baseUrl: "http://a", sessionId: "s-1", text: "q", context: {} }, () => {});
    await chat.sendMessage({ baseUrl: "http://a", sessionId: "s-1", text: "q" }, () => {});

    for (const i of [0, 1]) {
      const body = bodyOf(fetchMock, i);
      expect(body).not.toHaveProperty("screen_context");
      expect(body.messages).toHaveLength(1);
    }
  });

  it("기능이 extra 로 screen_context 를 덮지 못한다", async () => {
    const fetchMock = stubFetch();
    const chat = new ChatClient(tokens);

    await chat.sendMessage({
      baseUrl: "http://a", sessionId: "s-1", text: "q", context: { data: "화면 값" },
      extra: { screen_context: { data: "기능 값" } },
    }, () => {});
    await chat.sendMessage({
      baseUrl: "http://a", sessionId: "s-1", text: "q", extra: { screen_context: { data: "기능 값" } },
    }, () => {});

    expect(bodyOf(fetchMock, 0).screen_context).toEqual({ data: "화면 값" });
    expect(bodyOf(fetchMock, 1)).not.toHaveProperty("screen_context");
  });
});
