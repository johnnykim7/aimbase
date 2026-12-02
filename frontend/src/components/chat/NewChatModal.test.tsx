import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import { ChatHeader } from "./ChatHeader";
import { NewChatModal } from "./NewChatModal";
import { sessionsApi } from "../../api/sessions";

vi.mock("../../hooks/useWorkspaces", () => ({
  useWorkspaces: () => ({ data: [{ name: "w1", path: "/data/w1" }], isLoading: false }),
}));
vi.mock("../../hooks/useConnections", () => ({
  useConnections: () => ({ data: [{ id: "c1", name: "연결 1", adapter: "anthropic-cli" }] }),
}));
vi.mock("../../api/sessions", () => ({ sessionsApi: { create: vi.fn().mockResolvedValue({}) } }));

const startWith = async (model: string) => {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter>
        <NewChatModal open onClose={() => {}} />
      </MemoryRouter>
    </QueryClientProvider>,
  );
  const input = screen.getByPlaceholderText("비우면 연결 기본 모델") as HTMLInputElement;
  expect(input.value).toBe("");
  if (model) fireEvent.change(input, { target: { value: model } });
  fireEvent.click(screen.getByText("시작"));
  await waitFor(() => expect(sessionStorage.length).toBe(1));
  return JSON.parse(sessionStorage.getItem(sessionStorage.key(0)!)!);
};

// TC-CHT-185 (CR-213, BIZ-150, BIZ-312)
describe("새 대화의 모델", () => {
  beforeEach(() => sessionStorage.clear());
  afterEach(cleanup);

  it("모델을 비우면 연결 기본 모델로 보낸다", async () => {
    expect(await startWith("")).toEqual({ workspace: "/data/w1", connectionId: "c1", model: "auto" });
    expect(sessionsApi.create).toHaveBeenCalled();
  });

  it("빈칸만 넣어도 연결 기본 모델이고, 적으면 그 모델이다", async () => {
    expect((await startWith("  ")).model).toBe("auto");
    cleanup();
    sessionStorage.clear();
    expect((await startWith("claude-opus-5-5")).model).toBe("claude-opus-5-5");
  });

  it("머리글은 연결 기본 모델 또는 고른 모델 이름을 보인다", () => {
    const { rerender } = render(<ChatHeader workspaceRef="/data/w1" model="auto" />);
    expect(screen.getByText("연결 기본 모델")).toBeTruthy();
    rerender(<ChatHeader workspaceRef="/data/w1" model="claude-opus-5-5" />);
    expect(screen.getByText("claude-opus-5-5")).toBeTruthy();
  });
});
