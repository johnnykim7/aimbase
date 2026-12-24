/** 읽을 조각 하나의 소리(CR-186, CR-259). 다 받은 뒤 재생하는 것과 받는 대로 재생하는 것 두 가지다. */
export interface Clip {
  /** 이 조각을 서버에서 다 받으면 끝난다. */
  readonly loaded: Promise<void>;
  /** 끝까지 재생하면 끝난다. 소리가 나기 시작하면 onStart 를 한 번 부른다. */
  play(onStart: () => void): Promise<void>;
  dispose(): void;
}

/** 한 조각을 MP3 로 다 받은 뒤 재생한다. */
export class BlobClip implements Clip {
  readonly loaded: Promise<void>;
  private url: string | null = null;

  constructor(
    private readonly audio: HTMLAudioElement,
    private readonly blob: Promise<Blob>,
  ) {
    this.loaded = blob.then(() => undefined);
    this.loaded.catch(() => undefined);
  }

  async play(onStart: () => void): Promise<void> {
    const blob = await this.blob;
    this.dispose();
    this.url = URL.createObjectURL(blob);
    const url = this.url;
    return new Promise((resolve, reject) => {
      this.audio.onended = () => resolve();
      this.audio.onerror = () => reject(new Error("audio"));
      this.audio.src = url;
      this.audio.play().then(onStart, reject);
    });
  }

  dispose(): void {
    if (this.url) URL.revokeObjectURL(this.url);
    this.url = null;
  }
}

/** 서버가 보내는 PCM 형식(BIZ-385): 16비트 little endian, 모노. */
export const PCM_SAMPLE_RATE = 24000;
/** 이만큼 모이면 재생을 시작한다. 짧으면 받는 간격이 흔들릴 때 끊기고, 길면 첫 소리가 늦다. */
const LEAD_SECONDS = 0.2;
/** 예약한 시각이 이미 지나 앞부분이 잘리지 않게 두는 여유. */
const START_MARGIN_SECONDS = 0.02;
/** 브라우저가 재생을 막으면 resume 이 끝나지 않으므로 이 시간까지만 기다린다. */
const RESUME_TIMEOUT_MS = 1000;

/** 받는 대로 이어 붙여 재생한다(CR-259, PRD-713). 도중에 끊기면 받은 데까지 재생한 뒤 실패로 끝난다. */
export class PcmClip implements Clip {
  readonly loaded: Promise<void>;
  private readonly waiting: Float32Array<ArrayBuffer>[] = [];
  private readonly sources = new Set<AudioBufferSourceNode>();
  private waitingSamples = 0;
  private startAt = 0;
  private scheduledSamples = 0;
  private started = false;
  private complete = false;
  private failure: unknown = null;
  private player: { onStart: () => void; resolve: () => void; reject: (e: unknown) => void } | null = null;

  constructor(
    private readonly audio: AudioContext,
    body: Promise<ReadableStream<Uint8Array>>,
  ) {
    this.loaded = this.receive(body);
    this.loaded
      .catch((e: unknown) => {
        this.failure = e ?? new Error("stream");
      })
      .then(() => {
        this.complete = true;
        this.advance();
      });
  }

  async play(onStart: () => void): Promise<void> {
    await resume(this.audio);
    return new Promise((resolve, reject) => {
      this.player = { onStart, resolve, reject };
      this.advance();
    });
  }

  dispose(): void {
    this.player = null;
    this.waiting.length = 0;
    this.waitingSamples = 0;
    for (const s of this.sources) {
      s.onended = null;
      s.stop();
      s.disconnect();
    }
    this.sources.clear();
  }

  private async receive(body: Promise<ReadableStream<Uint8Array>>): Promise<void> {
    const reader = (await body).getReader();
    // 표본 하나가 두 조각에 나뉘어 올 수 있다.
    let carry: number | null = null;
    for (;;) {
      const { done, value } = await reader.read();
      if (done) return;
      const bytes: Uint8Array = carry === null ? value : new Uint8Array([carry, ...value]);
      carry = bytes.length % 2 ? bytes[bytes.length - 1] : null;
      const samples = toSamples(bytes);
      if (!samples.length) continue;
      this.waiting.push(samples);
      this.waitingSamples += samples.length;
      this.advance();
    }
  }

  /** 받은 것을 재생 시각에 이어 예약한다. 받은 것이 모자라 소리가 끊겼으면 다시 모아서 시작한다. */
  private advance(): void {
    const player = this.player;
    if (!player) return;
    const now = this.audio.currentTime;
    const ranOut = !this.started || this.startAt + this.scheduledSamples / PCM_SAMPLE_RATE < now;
    if (ranOut && this.waitingSamples) {
      if (!this.complete && this.waitingSamples < LEAD_SECONDS * PCM_SAMPLE_RATE) return;
      this.startAt = now + START_MARGIN_SECONDS;
      this.scheduledSamples = 0;
      if (!this.started) {
        this.started = true;
        player.onStart();
      }
    }
    for (const samples of this.waiting.splice(0)) this.schedule(samples);
    this.waitingSamples = 0;
    if (this.complete && !this.sources.size) this.finish(player);
  }

  private schedule(samples: Float32Array<ArrayBuffer>): void {
    const buffer = this.audio.createBuffer(1, samples.length, PCM_SAMPLE_RATE);
    buffer.copyToChannel(samples, 0);
    const source = this.audio.createBufferSource();
    source.buffer = buffer;
    source.connect(this.audio.destination);
    source.onended = () => {
      this.sources.delete(source);
      this.advance();
    };
    source.start(this.startAt + this.scheduledSamples / PCM_SAMPLE_RATE);
    this.scheduledSamples += samples.length;
    this.sources.add(source);
  }

  private finish(player: { resolve: () => void; reject: (e: unknown) => void }): void {
    this.player = null;
    if (this.failure !== null) player.reject(this.failure);
    else if (!this.started) player.reject(new Error("empty"));
    else player.resolve();
  }
}

function toSamples(bytes: Uint8Array): Float32Array<ArrayBuffer> {
  const out = new Float32Array(bytes.length >> 1);
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  for (let i = 0; i < out.length; i++) out[i] = view.getInt16(i * 2, true) / 32768;
  return out;
}

async function resume(audio: AudioContext): Promise<void> {
  const running = () => audio.state === "running";
  if (running()) return;
  let timer: ReturnType<typeof setTimeout> | undefined;
  await Promise.race([
    audio.resume(),
    new Promise<void>((r) => {
      timer = setTimeout(r, RESUME_TIMEOUT_MS);
    }),
  ]).finally(() => clearTimeout(timer));
  if (!running()) throw new Error("blocked");
}
