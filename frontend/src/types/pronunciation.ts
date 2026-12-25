export interface Pronunciation {
  id: string;
  term: string;
  spoken: string;
  created_at: string;
  updated_at: string;
}

export type PronunciationInput = Pick<Pronunciation, "term" | "spoken">;
