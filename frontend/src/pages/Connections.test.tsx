import { describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import Connections from "./Connections";

const create = vi.hoisted(() => vi.fn());

vi.mock("../hooks/useConnections", () => {
  const idle = () => ({ isPending: false, mutate: vi.fn(), mutateAsync: vi.fn() });
  return {
    useConnections: () => ({ data: [], isLoading: false }),
    useCreateConnection: () => ({ isPending: false, mutate: create, mutateAsync: create }),
    useUpdateConnection: idle,
    useDeleteConnection: idle,
    useTestConnection: idle,
  };
});

// TC-CHT-186 (CR-213, BIZ-312)
describe("모델을 꼭 적어야 하는 연결", () => {
  it("AWS Bedrock 연결은 모델이 비면 저장하지 않고 안내한다", () => {
    render(
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false, enabled: false } } })}>
        <MemoryRouter>
          <Connections />
        </MemoryRouter>
      </QueryClientProvider>,
    );
    fireEvent.click(screen.getByText("새 연결 추가"));
    fireEvent.click(screen.getByText("LLM"));
    fireEvent.click(screen.getByText("AWS Bedrock"));
    expect(screen.queryByText("모델 (선택사항)")).toBeNull();
    fireEvent.click(screen.getByText("저장"));

    expect(screen.getByText("AWS Bedrock 연결은 모델을 입력해야 합니다.")).toBeTruthy();
    expect(create).not.toHaveBeenCalled();
  });
});
