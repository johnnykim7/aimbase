package com.platform.speech.meeting;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.domain.ConnectionEntity;
import com.platform.policy.AuditLogger;
import com.platform.speech.MacServerTls;
import com.platform.speech.SttLocalConnections;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * CR-247: 목소리 특징값 만들기(PRD-703, BIZ-366). 녹음을 맥 받아쓰기 서버 {@code /speaker-embedding} 에 그대로 넘기고
 * 특징값을 돌려준다. 녹음과 특징값은 저장하거나 기록에 남기지 않는다(BIZ-364).
 */
@Service
public class SpeakerEmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(SpeakerEmbeddingService.class);

    static final String AUDIT_ACTION = "SPEAKER_EMBEDDING";
    static final String ENGINE_UNAVAILABLE = "voice_engine_unavailable";
    static final String INVALID_AUDIO = "voice_invalid_audio";
    private static final long MB = 1024L * 1024L;
    /** 받아쓰기 서버가 돌려주는 거절 코드 모양. 이 모양만 소비앱에 그대로 넘긴다. */
    private static final Pattern VOICE_CODE = Pattern.compile("voice_[a-z_]+(:[a-z_]+=[0-9.]+)?");

    private final SttLocalConnections sttConnections;
    private final MacServerTls tls;
    private final MeetingSettings settings;
    private final AuditLogger auditLogger;
    private final ObjectMapper objectMapper;

    public SpeakerEmbeddingService(SttLocalConnections sttConnections, MacServerTls tls, MeetingSettings settings,
                                   AuditLogger auditLogger, ObjectMapper objectMapper) {
        this.sttConnections = sttConnections;
        this.tls = tls;
        this.settings = settings;
        this.auditLogger = auditLogger;
        this.objectMapper = objectMapper;
    }

    /** 소비앱에 돌려줄 상태와 오류 코드. */
    public static final class EmbeddingException extends RuntimeException {
        private final int status;
        private final String code;

        EmbeddingException(int status, String code) {
            super(code);
            this.status = status;
            this.code = code;
        }

        public int status() {
            return status;
        }

        public String code() {
            return code;
        }
    }

    /**
     * @return {@code method, dimensions, embedding, speech_seconds}
     * @throws EmbeddingException 400 거절 코드, 413 파일 상한, 503 받아쓰기 서버를 쓸 수 없음
     */
    public Map<String, Object> create(byte[] audio, String filename, String mimeType, String userId) {
        long size = audio == null ? 0 : audio.length;
        String result = "ok";
        try {
            int maxMb = settings.enrollMaxFileMb();
            if (size > maxMb * MB) throw new EmbeddingException(413, "voice_file_too_large:max_mb=" + maxMb);
            if (size == 0) throw new EmbeddingException(400, INVALID_AUDIO);
            return call(audio, filename, mimeType);
        } catch (EmbeddingException e) {
            result = e.code();
            throw e;
        } finally {
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("file_bytes", size);
            detail.put("result", result);
            auditLogger.log(AUDIT_ACTION, "speaker_embedding", userId, null, detail, null);
        }
    }

    private Map<String, Object> call(byte[] audio, String filename, String mimeType) {
        ConnectionEntity conn = sttConnections.findActive()
                .orElseThrow(() -> unavailable("사용 중인 stt_local 연결이 없습니다", null));
        Map<String, Object> cfg = conn.getConfig() != null ? conn.getConfig() : Map.of();
        Object baseUrl = cfg.get("base_url");
        if (baseUrl == null || String.valueOf(baseUrl).isBlank()) {
            throw unavailable("받아쓰기 연결에 base_url 이 없습니다: " + conn.getId(), null);
        }
        HttpClient client;
        try {
            client = tls.client(cfg, String.valueOf(baseUrl));
        } catch (MacServerTls.ConfigException e) {
            throw unavailable("받아쓰기 연결의 인증서 지문 설정이 맞지 않습니다: " + conn.getId() + ", " + e.getMessage(), null);
        }
        String apiKey = SttLocalConnections.apiKey(cfg);
        if (apiKey == null) throw unavailable("받아쓰기 연결에서 키를 찾지 못했습니다: " + conn.getId(), null);

        String boundary = "----AimbaseSpeaker" + System.nanoTime();
        byte[] body = multipart(boundary, audio, filename, mimeType);
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(String.valueOf(baseUrl).trim().replaceAll("/+$", "") + "/speaker-embedding"))
                .timeout(settings.enrollTimeout())
                .header("X-Api-Key", apiKey)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();

        HttpResponse<String> resp;
        try {
            resp = client.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable("받아쓰기 서버 호출이 중단됐습니다", e);
        } catch (Exception e) {
            // 지문이 다른 인증서도 여기로 온다(BIZ-368).
            throw unavailable("받아쓰기 서버에 닿지 못했습니다: " + e.getClass().getSimpleName(), e);
        }

        int status = resp.statusCode();
        if (status == 200) return parseResult(resp.body());
        if (status == 400) {
            String code = errorCode(resp.body());
            throw new EmbeddingException(400, code != null ? code : INVALID_AUDIO);
        }
        if (status == 413) {
            throw new EmbeddingException(413, "voice_file_too_large:max_mb=" + settings.enrollMaxFileMb());
        }
        throw unavailable("받아쓰기 서버가 " + status + " 를 돌려줬습니다", null);
    }

    private Map<String, Object> parseResult(String body) {
        Map<String, Object> raw;
        try {
            raw = objectMapper.readValue(body, new TypeReference<>() {});
        } catch (Exception e) {
            throw unavailable("받아쓰기 서버 답을 읽지 못했습니다", e);
        }
        if (!(raw.get("embedding") instanceof String) || raw.get("method") == null) {
            throw unavailable("받아쓰기 서버 답에 특징값이 없습니다", null);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("method", raw.get("method"));
        out.put("dimensions", raw.get("dimensions"));
        out.put("embedding", raw.get("embedding"));
        out.put("speech_seconds", raw.get("speech_seconds"));
        return out;
    }

    private String errorCode(String body) {
        try {
            Object code = objectMapper.readValue(body, new TypeReference<Map<String, Object>>() {}).get("error");
            if (code instanceof String s && VOICE_CODE.matcher(s).matches()) return s;
        } catch (Exception e) {
            log.debug("[CR-247] 받아쓰기 서버 오류 본문을 읽지 못했습니다: {}", e.getMessage());
        }
        return null;
    }

    private static EmbeddingException unavailable(String why, Exception cause) {
        log.warn("[CR-247] 목소리 특징값을 만들 수 없습니다: {}", why, cause);
        return new EmbeddingException(503, ENGINE_UNAVAILABLE);
    }

    private byte[] multipart(String boundary, byte[] audio, String filename, String mimeType) {
        String name = filename != null && !filename.isBlank() ? filename.replaceAll("[\"\\r\\n]", "_") : "voice.webm";
        String type = mimeType != null && !mimeType.isBlank() ? mimeType : "application/octet-stream";
        ByteArrayOutputStream out = new ByteArrayOutputStream(audio.length + 1024);
        field(out, boundary, "min_speech_seconds", String.valueOf(settings.enrollMinSpeechSeconds()));
        field(out, boundary, "same_threshold", String.valueOf(settings.sameThreshold()));
        write(out, "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"" + name + "\"\r\n"
                + "Content-Type: " + type + "\r\n\r\n");
        out.writeBytes(audio);
        write(out, "\r\n--" + boundary + "--\r\n");
        return out.toByteArray();
    }

    private static void field(ByteArrayOutputStream out, String boundary, String name, String value) {
        write(out, "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n");
    }

    private static void write(ByteArrayOutputStream out, String s) {
        out.writeBytes(s.getBytes(StandardCharsets.UTF_8));
    }
}
