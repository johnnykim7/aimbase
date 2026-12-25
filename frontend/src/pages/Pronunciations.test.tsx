import { beforeEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { pronunciationsApi } from "../api/pronunciations";
import Pronunciations from "./Pronunciations";
import type { Pronunciation } from "../types/pronunciation";

vi.mock("../api/pronunciations", () => ({
  pronunciationsApi: { list: vi.fn(), create: vi.fn(), update: vi.fn(), remove: vi.fn() },
}));

const api = vi.mocked(pronunciationsApi);
const reply = <T,>(data: T) => ({ data: { success: true, data } }) as never;
const row: Pronunciation = {
  id: "p1",
  term: "3PL",
  spoken: "쓰리피엘",
  created_at: "2026-12-25T01:00:00Z",
  updated_at: "2026-12-25T01:00:00Z",
};

function open(items: Pronunciation[]) {
  api.list.mockResolvedValue(reply(items));
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <Pronunciations />
    </QueryClientProvider>,
  );
}

function fill(term: string, spoken: string) {
  fireEvent.change(screen.getByLabelText("표기"), { target: { value: term } });
  fireEvent.change(screen.getByLabelText("발음"), { target: { value: spoken } });
  fireEvent.click(screen.getByText("저장"));
}

// TC-TTS-273 ~ 275 (CR-261)
describe("발음 사전", () => {
  beforeEach(() => {
    cleanup();
    vi.resetAllMocks();
  });

  it("TC-TTS-273 빈 목록에서 등록하면 공백을 빼고 보내고 목록을 다시 읽는다", async () => {
    open([]);
    fireEvent.click(within((await screen.findByText("등록한 발음이 없습니다.")).parentElement!).getByText("발음 추가"));
    api.create.mockResolvedValue(reply(row));
    api.list.mockResolvedValue(reply([row]));
    fill(" 3PL ", " 쓰리피엘 ");

    await screen.findByText("쓰리피엘");
    expect(api.create).toHaveBeenCalledWith({ term: "3PL", spoken: "쓰리피엘" });
    expect(screen.queryByLabelText("표기")).toBeNull();
  });

  it("TC-TTS-274 빈 값과 이미 있는 표기는 보내지 않고, 서버가 거절한 중복도 같은 문구로 알린다", async () => {
    open([row, { ...row, id: "p2", term: "WMS", spoken: "더블유엠에스" }]);
    await screen.findByText("3PL");
    fireEvent.click(screen.getAllByText("편집")[1]);
    fill("", "");
    expect(screen.getByText("표기를 입력해 주세요.")).toBeTruthy();
    expect(screen.getByText("발음을 입력해 주세요.")).toBeTruthy();
    fill("3pl", "삼피엘");
    expect(screen.getByText("이미 등록한 표기입니다.")).toBeTruthy();
    expect(api.update).not.toHaveBeenCalled();

    api.update.mockRejectedValue(new Error("pronunciation_duplicate"));
    fill("OMS", "오엠에스");
    await waitFor(() => expect(api.update).toHaveBeenCalledWith("p2", { term: "OMS", spoken: "오엠에스" }));
    expect(await screen.findByText("이미 등록한 표기입니다.")).toBeTruthy();
  });

  it("TC-TTS-275 삭제는 확인한 뒤에만 한다", async () => {
    open([row]);
    fireEvent.click(await screen.findByText("삭제"));
    fireEvent.click(screen.getByText("취소"));
    expect(api.remove).not.toHaveBeenCalled();

    fireEvent.click(screen.getByText("삭제"));
    api.remove.mockResolvedValue(undefined as never);
    api.list.mockResolvedValue(reply([]));
    const dialog = screen.getByText("발음 삭제").parentElement!;
    fireEvent.click(within(dialog).getByText("삭제"));
    await screen.findByText("등록한 발음이 없습니다.");
    expect(api.remove).toHaveBeenCalledWith("p1");
  });
});
