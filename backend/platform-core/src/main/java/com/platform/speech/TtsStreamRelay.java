package com.platform.speech;

import com.platform.config.PlatformSettingsService;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * CR-259: 엔진이 만드는 대로 준 PCM 을 모으지 않고 응답으로 보낸다(PRD-711, PRD-712).
 * 일반 음성 API 와 위젯 읽기가 함께 쓴다.
 */
@Component
public class TtsStreamRelay {

    private static final Logger log = LoggerFactory.getLogger(TtsStreamRelay.class);

    /** BIZ-385. 맥 엔진과 OpenAI(response_format=pcm)가 같은 형식이다. */
    public static final String CONTENT_TYPE = "audio/pcm;rate=24000;channels=1";
    public static final String ENGINE_HEADER = "X-Aimbase-TTS-Engine";
    public static final String KEY_STALL_SECONDS = "tts.stream-stall-seconds";
    private static final int DEFAULT_STALL_SECONDS = 10;
    private static final int BUFFER_BYTES = 8192;

    private final PlatformSettingsService settings;
    private final ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "tts-stream-watchdog");
        t.setDaemon(true);
        return t;
    });

    public TtsStreamRelay(PlatformSettingsService settings) {
        this.settings = settings;
    }

    /** 보낸 결과. completed 가 거짓이면 받는 쪽이 먼저 끊었다. */
    public record Sent(boolean completed, long bytes, long firstAudioNanos) {}

    /**
     * 끝까지 보내고 audio 를 닫는다. 받는 쪽이 끊어도 닫으므로 엔진이 생성을 멈춘다(BIZ-387).
     *
     * @throws SpeechException          첫 소리 전에 실패했을 때. 응답은 아직 비어 있어 오류로 답할 수 있다
     * @throws TtsStreamBrokenException 보내는 도중 엔진 쪽이 끊기거나 멈췄을 때
     */
    public Sent send(TtsServiceRouter.Stream stream, HttpServletResponse response) {
        int stallSeconds = Math.max(1, settings.getInt(KEY_STALL_SECONDS, DEFAULT_STALL_SECONDS));
        long bytes = 0;
        long firstAt = 0;
        byte[] buffer = new byte[BUFFER_BYTES];
        try (InputStream audio = stream.audio()) {
            while (true) {
                int n;
                try {
                    n = read(audio, buffer, stallSeconds);
                } catch (IOException e) {
                    if (firstAt == 0) {
                        throw new SpeechException(SpeechException.ErrorCode.UPSTREAM_ERROR,
                                "첫 소리 전에 끊김: " + e.getMessage(), e);
                    }
                    log.warn("[CR-259] 소리를 보내는 도중 엔진이 끊김: engine={}, {}바이트", stream.engine(), bytes);
                    throw new TtsStreamBrokenException("소리를 보내는 도중 엔진이 끊김", e);
                }
                if (n < 0) break;
                if (n == 0) continue;
                try {
                    if (firstAt == 0) {
                        firstAt = System.nanoTime();
                        begin(stream, response);
                    }
                    OutputStream out = response.getOutputStream();
                    out.write(buffer, 0, n);
                    response.flushBuffer();
                } catch (IOException e) {
                    log.info("[CR-259] 받는 쪽이 읽기를 멈춤: engine={}, {}바이트", stream.engine(), bytes);
                    return new Sent(false, bytes, firstAt);
                }
                bytes += n;
            }
        } catch (IOException e) {
            // 닫다가 난 오류는 이미 보낸 소리와 상관없다.
            log.debug("[CR-259] 엔진 연결 닫기 실패: {}", e.getMessage());
        }
        if (firstAt == 0) {
            throw new SpeechException(SpeechException.ErrorCode.UPSTREAM_ERROR, "엔진이 소리를 보내지 않음");
        }
        return new Sent(true, bytes, firstAt);
    }

    private static void begin(TtsServiceRouter.Stream stream, HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(CONTENT_TYPE);
        response.setHeader(ENGINE_HEADER, stream.engine());
        response.setHeader("Cache-Control", "no-store");
        // 앞단 nginx 가 소리를 모았다가 보내지 않게 한다.
        response.setHeader("X-Accel-Buffering", "no");
    }

    /** 응답 본문 읽기에는 시간 제한이 없어, 정한 시간 안에 오지 않으면 닫아서 읽기를 깨운다. */
    private int read(InputStream audio, byte[] buffer, int stallSeconds) throws IOException {
        AtomicBoolean stalled = new AtomicBoolean();
        ScheduledFuture<?> alarm = watchdog.schedule(() -> {
            stalled.set(true);
            try {
                audio.close();
            } catch (IOException ignored) {
                // 읽는 쪽이 같은 오류를 받는다.
            }
        }, stallSeconds, TimeUnit.SECONDS);
        try {
            int n = audio.read(buffer);
            if (n < 0 && stalled.get()) {
                throw new IOException(stallSeconds + "초 동안 소리가 오지 않음");
            }
            return n;
        } finally {
            alarm.cancel(false);
        }
    }

    @PreDestroy
    void shutdown() {
        watchdog.shutdownNow();
    }
}
