import { apiClient } from "./client";
import type { ApiResponse } from "../types/api";
import type { Pronunciation, PronunciationInput } from "../types/pronunciation";

export const pronunciationsApi = {
  list: () => apiClient.get<ApiResponse<Pronunciation[]>>("/pronunciations"),
  create: (data: PronunciationInput) => apiClient.post<ApiResponse<Pronunciation>>("/pronunciations", data),
  update: (id: string, data: PronunciationInput) =>
    apiClient.put<ApiResponse<Pronunciation>>(`/pronunciations/${id}`, data),
  remove: (id: string) => apiClient.delete<void>(`/pronunciations/${id}`),
};
