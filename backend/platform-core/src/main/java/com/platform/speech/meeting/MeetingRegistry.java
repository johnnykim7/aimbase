package com.platform.speech.meeting;

import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CR-247: 지금 열려 있는 회의 연결(BIZ-362). 키는 회사와 회의 번호라서 다른 회사의 같은 회의 번호는 따로 연다.
 * 위젯 음성 중계({@link com.platform.speech.voice.VoiceRelayRegistry})와 상한을 따로 둔다.
 *
 * <p>api 는 한 대로 돈다. 여러 대가 되면 이 표를 Redis 로 옮긴다.
 */
@Component
public class MeetingRegistry {

    public enum Open { OK, BUSY, FULL }

    private final Set<String> open = ConcurrentHashMap.newKeySet();

    public synchronized Open tryOpen(String key, int max) {
        if (open.contains(key)) return Open.BUSY;
        if (open.size() >= max) return Open.FULL;
        open.add(key);
        return Open.OK;
    }

    public void close(String key) {
        open.remove(key);
    }

    public boolean isOpen(String key) {
        return open.contains(key);
    }

    public int openCount() {
        return open.size();
    }

    public static String key(String tenantId, String meetingId) {
        return tenantId + ":" + meetingId;
    }
}
