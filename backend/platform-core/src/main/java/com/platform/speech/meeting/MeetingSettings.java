package com.platform.speech.meeting;

import com.platform.config.PlatformSettingsService;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * CR-247: 회의 듣기와 목소리 특징값 런타임 설정(global_config, 마이그레이션 master V102). 괄호 안 기본값은
 * 키가 없을 때만 쓰며 마이그레이션의 처음 값과 같다.
 */
@Component
public class MeetingSettings {

    static final String ENABLED = "meeting.stream.enabled";
    static final String MAX_CONCURRENT = "meeting.stream.max-concurrent";
    static final String MAX_SECONDS = "meeting.stream.max-seconds";
    static final String RESUME_SECONDS = "meeting.stream.resume-seconds";
    static final String CONNECT_TIMEOUT = "meeting.stream.connect-timeout-seconds";
    static final String FINAL_TIMEOUT = "meeting.stream.final-timeout-seconds";
    static final String PING_SECONDS = "meeting.stream.ping-seconds";
    static final String IDLE_TIMEOUT = "meeting.stream.idle-timeout-seconds";
    static final String SAME_THRESHOLD = "meeting.speaker.same-threshold";
    static final String PERSON_THRESHOLD = "meeting.speaker.person-threshold";
    static final String MIN_SEGMENT_MS = "meeting.speaker.min-segment-ms";
    static final String ENROLL_MIN_SPEECH = "speaker.enroll.min-speech-seconds";
    static final String ENROLL_MAX_FILE_MB = "speaker.enroll.max-file-mb";
    static final String ENROLL_TIMEOUT = "speaker.enroll.timeout-seconds";

    private final PlatformSettingsService settings;

    public MeetingSettings(PlatformSettingsService settings) {
        this.settings = settings;
    }

    public boolean enabled() {
        return !"false".equalsIgnoreCase(settings.getString(ENABLED, "true").trim());
    }

    public int maxConcurrent() {
        return Math.max(0, settings.getInt(MAX_CONCURRENT, 2));
    }

    public Duration maxLength() {
        return seconds(MAX_SECONDS, 10800L);
    }

    public int resumeSeconds() {
        return Math.max(0, settings.getInt(RESUME_SECONDS, 300));
    }

    public Duration connectTimeout() {
        return seconds(CONNECT_TIMEOUT, 30L);
    }

    public Duration finalTimeout() {
        return seconds(FINAL_TIMEOUT, 30L);
    }

    public Duration pingInterval() {
        return seconds(PING_SECONDS, 15L);
    }

    public Duration idleTimeout() {
        return seconds(IDLE_TIMEOUT, 30L);
    }

    public double sameThreshold() {
        return settings.getDouble(SAME_THRESHOLD, 0.60);
    }

    public double personThreshold() {
        return settings.getDouble(PERSON_THRESHOLD, 0.50);
    }

    public int minSegmentMs() {
        return Math.max(0, settings.getInt(MIN_SEGMENT_MS, 1000));
    }

    public double enrollMinSpeechSeconds() {
        return settings.getDouble(ENROLL_MIN_SPEECH, 8.0);
    }

    public int enrollMaxFileMb() {
        return Math.max(1, settings.getInt(ENROLL_MAX_FILE_MB, 25));
    }

    public Duration enrollTimeout() {
        return seconds(ENROLL_TIMEOUT, 120L);
    }

    private Duration seconds(String key, long fallback) {
        return Duration.ofSeconds(Math.max(1L, settings.getLong(key, fallback)));
    }
}
