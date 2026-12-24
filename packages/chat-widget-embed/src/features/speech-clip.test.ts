import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { BlobClip, PcmClip, type Clip } from "./speech-clip";
import type { WidgetContext } from "../frame/context";
import { SpeechOutput, SpeechQueue, ttsClips, TTS_PATH, TTS_STREAM_PATH, type SpeechEnd } from "./speech-player";

class FakeSource {
  buffer: { length: number; data: Float32Array } | null = null;
  onended: (() => void) | null = null;
  at = -1;
  stopped = false;
  connect() {}
  disconnect() {}
  start(at: number) {
    this.at = at;
  }
  stop() {
    this.stopped = true;
  }
}

class FakeContext {
  currentTime = 1;
  state = "running";
  destination = {};
  sources: FakeSource[] = [];
  resume = vi.fn(async () => undefined);
  createBuffer(_c: number, length: number) {
    const b = { length, data: new Float32Array(length), copyToChannel: (s: Float32Array) => b.data.set(s) };
    return b;
  }
  createBufferSource() {
    const s = new FakeSource();
    this.sources.push(s);
    return s;
  }
}

function pcmStream() {
  let ctrl!: ReadableStreamDefaultController<Uint8Array>;
  const stream = new ReadableStream<Uint8Array>({ start: (c) => void (ctrl = c) });
  return { stream, send: (b: Uint8Array) => ctrl.enqueue(b), close: () => ctrl.close(), fail: () => ctrl.error(new Error("cut")) };
}

const settle = () => new Promise((r) => setTimeout(r, 0));
const seconds = (s: number) => new Uint8Array(Math.round(s * 24000) * 2);

describe("PcmClip", () => {
  let audio: FakeContext;
  let src: ReturnType<typeof pcmStream>;
  let clip: PcmClip;
  const onStart = vi.fn();

  beforeEach(() => {
    onStart.mockReset();
    audio = new FakeContext();
    src = pcmStream();
    clip = new PcmClip(audio as unknown as AudioContext, Promise.resolve(src.stream));
  });
  afterEach(() => vi.useRealTimers());

  it("다 받기 전에 시작하고 조각을 빈틈없이 잇는다", async () => {
    const done = clip.play(onStart);
    src.send(seconds(0.1));
    await settle();
    expect(onStart).not.toHaveBeenCalled();
    src.send(seconds(0.15));
    await settle();
    expect(onStart).toHaveBeenCalledTimes(1);
    src.send(seconds(0.4));
    await settle();
    const [a, b, c] = audio.sources;
    expect(b.at).toBeCloseTo(a.at + 0.1, 9);
    expect(c.at).toBeCloseTo(b.at + 0.15, 9);
    src.close();
    await settle();
    audio.sources.forEach((s) => s.onended?.());
    await expect(done).resolves.toBeUndefined();
    expect(onStart).toHaveBeenCalledTimes(1);
  });

  it("표본이 두 조각에 나뉘어 와도 값이 맞다", async () => {
    void clip.play(onStart);
    // 16384(0x4000), -32768(0x8000)
    src.send(new Uint8Array([0x00]));
    src.send(new Uint8Array([0x40, 0x00]));
    src.send(new Uint8Array([0x80]));
    src.close();
    await settle();
    expect(audio.sources.flatMap((s) => [...s.buffer!.data])).toEqual([0.5, -1]);
  });

  it("도중에 끊기면 받은 데까지 재생한 뒤 실패한다", async () => {
    let result = "";
    clip.play(onStart).then(() => (result = "done"), () => (result = "failed"));
    src.send(seconds(0.5));
    await settle();
    src.fail();
    await settle();
    expect(result).toBe("");
    audio.sources[0].onended?.();
    await settle();
    expect(result).toBe("failed");
  });

  it("소리가 없거나 요청이 거절되면 실패한다", async () => {
    src.close();
    await expect(clip.play(onStart)).rejects.toThrow("empty");
    const refused = new PcmClip(audio as unknown as AudioContext, Promise.reject(new Error("tts_disabled")));
    await expect(refused.play(onStart)).rejects.toThrow("tts_disabled");
    expect(onStart).not.toHaveBeenCalled();
  });

  it("받는 것이 늦어 소리가 끊기면 다시 모아서 지금 시각부터 잇는다", async () => {
    void clip.play(onStart);
    src.send(seconds(0.3));
    await settle();
    audio.sources[0].onended?.();
    audio.currentTime = 5;
    src.send(seconds(0.1));
    await settle();
    expect(audio.sources).toHaveLength(1);
    src.send(seconds(0.1));
    await settle();
    expect(audio.sources[1].at).toBeGreaterThan(5);
    expect(onStart).toHaveBeenCalledTimes(1);
  });

  it("모을 분량보다 짧은 답도 전송이 끝나면 재생한다", async () => {
    const done = clip.play(onStart);
    src.send(seconds(0.05));
    await settle();
    expect(audio.sources).toHaveLength(0);
    src.close();
    await settle();
    expect(onStart).toHaveBeenCalledTimes(1);
    audio.sources[0].onended?.();
    await expect(done).resolves.toBeUndefined();
  });

  it("브라우저가 재생을 막으면 기다리지 않고 실패한다", async () => {
    vi.useFakeTimers();
    audio.state = "suspended";
    audio.resume.mockReturnValue(new Promise(() => undefined) as never);
    const check = expect(clip.play(onStart)).rejects.toThrow("blocked");
    await vi.advanceTimersByTimeAsync(1000);
    await check;
  });

  it("멈추면 예약한 소리를 모두 끈다", async () => {
    void clip.play(onStart);
    src.send(seconds(0.5));
    await settle();
    clip.dispose();
    expect(audio.sources.every((s) => s.stopped)).toBe(true);
  });
});

describe("SpeechQueue", () => {
  function fakeClip() {
    let load!: () => void;
    let end!: () => void;
    let cut!: () => void;
    let begin!: () => void;
    const clip: Clip = {
      loaded: new Promise<void>((r) => (load = r)),
      play: (onStart) => {
        begin = onStart;
        return new Promise<void>((res, rej) => {
          end = res;
          cut = () => rej(new Error("cut"));
        });
      },
      dispose: vi.fn(),
    };
    return { clip, load: () => load(), begin: () => begin(), end: () => end(), cut: () => cut() };
  }

  function setup() {
    const opened: string[] = [];
    const clips: ReturnType<typeof fakeClip>[] = [];
    const ends: SpeechEnd[] = [];
    let signal!: AbortSignal;
    const onPlay = vi.fn();
    const out = { claim: vi.fn(), release: vi.fn() } as unknown as SpeechOutput;
    const queue = new SpeechQueue(
      out,
      (text, s) => {
        signal = s;
        opened.push(text);
        const c = fakeClip();
        clips.push(c);
        return c.clip;
      },
      { onPlay, onEnd: (how) => ends.push(how) },
    );
    return { queue, opened, clips, ends, onPlay, aborted: () => signal.aborted };
  }

  it("지금 조각을 다 받은 뒤에만 다음 하나를 미리 받는다", async () => {
    const t = setup();
    for (const c of ["가", "나", "다"]) t.queue.push(c);
    t.queue.close();
    t.clips[0].begin();
    await settle();
    expect(t.opened).toEqual(["가"]);
    t.clips[0].load();
    await settle();
    expect(t.opened).toEqual(["가", "나"]);
    t.clips[0].end();
    await settle();
    t.clips[1].begin();
    t.clips[1].load();
    await settle();
    expect(t.opened).toEqual(["가", "나", "다"]);
    t.clips[1].end();
    await settle();
    t.clips[2].end();
    await settle();
    expect(t.ends).toEqual(["done"]);
    expect(t.onPlay).toHaveBeenCalledTimes(1);
  });

  it("멈추면 받던 요청을 끊고 한 번만 끝난다", async () => {
    const t = setup();
    t.queue.push("가");
    t.queue.push("나");
    t.clips[0].begin();
    t.queue.stop();
    await settle();
    expect(t.aborted()).toBe(true);
    expect(t.clips[0].clip.dispose).toHaveBeenCalled();
    expect(t.opened).toEqual(["가"]);
    expect(t.ends).toEqual(["stopped"]);
  });

  it("도중에 끊기면 다음 조각으로 가지 않고 실패로 끝난다", async () => {
    const t = setup();
    t.queue.push("가");
    t.queue.push("나");
    t.clips[0].begin();
    t.clips[0].cut();
    await settle();
    expect(t.ends).toEqual(["failed"]);
    expect(t.opened).toEqual(["가"]);
  });
});

describe("ttsClips", () => {
  const requestStream = vi.fn((..._: unknown[]) => new Promise<never>(() => undefined));
  const requestBlob = vi.fn((..._: unknown[]) => new Promise<never>(() => undefined));
  const ctx = { api: { requestStream, requestBlob } } as unknown as WidgetContext;
  const open = (wantsStream: boolean) =>
    ttsClips(ctx, new SpeechOutput(() => wantsStream), "s1")("안녕하세요", new AbortController().signal);

  beforeEach(() => {
    requestStream.mockClear();
    requestBlob.mockClear();
    vi.stubGlobal("Audio", class {});
    vi.stubGlobal("AudioContext", FakeContext);
  });
  afterEach(() => vi.unstubAllGlobals());

  it("서버가 켰으면 만드는 대로 받는다", () => {
    expect(open(true)).toBeInstanceOf(PcmClip);
    expect(requestStream.mock.calls[0].slice(0, 3)).toEqual(["POST", TTS_STREAM_PATH, { session_id: "s1", text: "안녕하세요" }]);
    expect(requestBlob).not.toHaveBeenCalled();
  });

  it("서버가 켜지 않았거나 브라우저가 지원하지 않으면 MP3 로 받는다", () => {
    expect(open(false)).toBeInstanceOf(BlobClip);
    vi.stubGlobal("AudioContext", undefined);
    expect(open(true)).toBeInstanceOf(BlobClip);
    expect(requestBlob.mock.calls.map((c) => c[1])).toEqual([TTS_PATH, TTS_PATH]);
    expect(requestStream).not.toHaveBeenCalled();
  });
});
