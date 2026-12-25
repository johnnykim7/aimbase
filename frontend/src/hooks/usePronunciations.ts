import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { pronunciationsApi } from "../api/pronunciations";
import type { PronunciationInput } from "../types/pronunciation";

const KEY = ["pronunciations"];

export const usePronunciations = () =>
  useQuery({
    queryKey: KEY,
    queryFn: () => pronunciationsApi.list().then((r) => r.data.data ?? []),
    retry: false,
  });

/** 실패해도 목록을 다시 읽는다. 다른 사람이 먼저 등록했거나 삭제한 것이 실패의 원인일 수 있다. */
function useListMutation<T>(mutationFn: (input: T) => Promise<unknown>) {
  const qc = useQueryClient();
  return useMutation<unknown, Error, T>({
    mutationFn,
    onSettled: () => qc.invalidateQueries({ queryKey: KEY }),
  });
}

export const useCreatePronunciation = () =>
  useListMutation((data: PronunciationInput) => pronunciationsApi.create(data));

export const useUpdatePronunciation = () =>
  useListMutation(({ id, data }: { id: string; data: PronunciationInput }) => pronunciationsApi.update(id, data));

export const useDeletePronunciation = () => useListMutation((id: string) => pronunciationsApi.remove(id));
