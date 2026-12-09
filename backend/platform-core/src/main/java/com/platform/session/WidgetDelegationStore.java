package com.platform.session;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * CR-233: 위젯 토큰에 딸린 조회 위임을 서버에만 둔다(BIZ-345, BIZ-347, BIZ-351).
 *
 * <p>위임 값은 토큰에 싣지 않고 Redis 에 토큰 기한만큼 둔다. 토큰에는 위임 번호만 실린다.
 * 도구는 대화 세션으로 위임을 찾으므로, 질문마다 그 질문의 토큰이 가진 위임 번호를 세션에 다시 묶는다.
 * 값이 디스크 테이블, 로그, 실행기로 가지 않게 하는 것이 이 클래스를 따로 둔 까닭이다.
 */
@Component
public class WidgetDelegationStore {

    private static final Logger log = LoggerFactory.getLogger(WidgetDelegationStore.class);

    static final String DELEGATION_PREFIX = "widget:dlg:";
    static final String SESSION_PREFIX = "widget:dlg-session:";
    private static final int ID_BYTES = 32;
    /** 로그에 위임 번호를 쓸 때 남기는 앞자리 수(BIZ-351) */
    private static final int LOG_ID_CHARS = 8;

    private final RedisTemplate<String, String> redis;
    private final ObjectMapper objectMapper;
    private final SecureRandom random = new SecureRandom();

    public WidgetDelegationStore(RedisTemplate<String, String> redisTemplate, ObjectMapper objectMapper) {
        this.redis = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /** 서버에 둔 위임 하나. value 는 이 클래스와 http_request 밖으로 내보내지 않는다. */
    public record Delegation(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_ref") String userRef,
            @JsonProperty("connection_id") String connectionId,
            @JsonProperty("value") String value) {

        @Override
        public String toString() {
            return "Delegation[tenant=" + tenantId + ", connection=" + connectionId + "]";
        }
    }

    /**
     * 위임을 두고 위임 번호를 돌려준다.
     *
     * @throws IllegalStateException Redis 에 두지 못했을 때. 위임 없이 토큰을 발급하지 않게 부르는 쪽이 실패로 돌린다
     */
    public String save(Delegation delegation, long ttlSeconds) {
        byte[] raw = new byte[ID_BYTES];
        random.nextBytes(raw);
        String id = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        try {
            redis.opsForValue().set(DELEGATION_PREFIX + id, objectMapper.writeValueAsString(delegation),
                    Duration.ofSeconds(ttlSeconds));
        } catch (Exception e) {
            throw new IllegalStateException("delegation store unavailable: " + e.getClass().getSimpleName(), e);
        }
        log.info("[CR-233] 조회 위임 저장 id={}.. tenant={} connection={} ttl={}s",
                shortId(id), delegation.tenantId(), delegation.connectionId(), ttlSeconds);
        return id;
    }

    public Optional<Delegation> find(String delegationId) {
        if (delegationId == null || delegationId.isBlank()) return Optional.empty();
        String json = redis.opsForValue().get(DELEGATION_PREFIX + delegationId);
        if (json == null) return Optional.empty();
        try {
            return Optional.of(objectMapper.readValue(json, Delegation.class));
        } catch (Exception e) {
            log.warn("[CR-233] 조회 위임을 읽지 못했다 id={}..: {}", shortId(delegationId), e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /**
     * 대화 세션에 위임 번호를 묶는다. 수명은 위임의 남은 수명이라 위임이 끝나면 묶음도 같이 사라진다.
     *
     * @return 위임이 없어(기한이 지났거나 Redis 가 비워졌거나) 묶지 못했으면 false
     */
    public boolean bindSession(String tenantId, String sessionId, String delegationId) {
        if (tenantId == null || sessionId == null || delegationId == null) return false;
        Long remainingMs = redis.getExpire(DELEGATION_PREFIX + delegationId, TimeUnit.MILLISECONDS);
        // -2 는 키 없음, -1 은 수명 없음. 수명 없는 위임은 만들지 않으므로 둘 다 없는 것으로 본다
        if (remainingMs == null || remainingMs <= 0) return false;
        redis.opsForValue().set(sessionKey(tenantId, sessionId), delegationId, Duration.ofMillis(remainingMs));
        return true;
    }

    public void unbindSession(String tenantId, String sessionId) {
        if (tenantId == null || sessionId == null) return;
        redis.delete(sessionKey(tenantId, sessionId));
    }

    /** 대화 세션에 묶인 위임. 다른 테넌트의 위임은 없는 것으로 본다(BIZ-348). */
    public Optional<Delegation> forSession(String tenantId, String sessionId) {
        if (tenantId == null || sessionId == null || sessionId.isBlank()) return Optional.empty();
        String delegationId = redis.opsForValue().get(sessionKey(tenantId, sessionId));
        if (delegationId == null) return Optional.empty();
        return find(delegationId).filter(d -> tenantId.equals(d.tenantId()));
    }

    public static String shortId(String delegationId) {
        if (delegationId == null) return "null";
        return delegationId.length() <= LOG_ID_CHARS ? delegationId : delegationId.substring(0, LOG_ID_CHARS);
    }

    private static String sessionKey(String tenantId, String sessionId) {
        return SESSION_PREFIX + tenantId + ":" + sessionId;
    }
}
