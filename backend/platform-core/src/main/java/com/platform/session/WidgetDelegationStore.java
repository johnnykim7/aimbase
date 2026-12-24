package com.platform.session;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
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
    /** CR-258 전에 저장된 원소 하나짜리 객체도 목록 하나로 읽는다. 반영 순간 열려 있던 대화가 끊기지 않게 한다 */
    private final ObjectReader delegationsReader;
    private final SecureRandom random = new SecureRandom();

    public WidgetDelegationStore(RedisTemplate<String, String> redisTemplate, ObjectMapper objectMapper) {
        this.redis = redisTemplate;
        this.objectMapper = objectMapper;
        this.delegationsReader = objectMapper.readerFor(new TypeReference<List<Delegation>>() {})
                .with(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY);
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

    /** 대화 세션의 위임 묶음. 위임 번호와 그 대화가 쓸 수 있는 도구(연결 상한)다(BIZ-350). */
    record SessionBinding(@JsonProperty("dlg") String delegationId, @JsonProperty("tools") List<String> tools) {}

    /**
     * 토큰 하나의 위임 목록을 한 키에 두고 위임 번호를 돌려준다. 한 키라 함께 저장되고 함께 끝난다(BIZ-378).
     *
     * @throws IllegalStateException Redis 에 두지 못했을 때. 위임 없이 토큰을 발급하지 않게 부르는 쪽이 실패로 돌린다
     */
    public String save(List<Delegation> delegations, long ttlSeconds) {
        byte[] raw = new byte[ID_BYTES];
        random.nextBytes(raw);
        String id = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        try {
            redis.opsForValue().set(DELEGATION_PREFIX + id, objectMapper.writeValueAsString(delegations),
                    Duration.ofSeconds(ttlSeconds));
        } catch (Exception e) {
            throw new IllegalStateException("delegation store unavailable: " + e.getClass().getSimpleName(), e);
        }
        log.info("[CR-233] 조회 위임 저장 id={}.. {} ttl={}s", shortId(id), delegations, ttlSeconds);
        return id;
    }

    public List<Delegation> find(String delegationId) {
        if (delegationId == null || delegationId.isBlank()) return List.of();
        String json = redis.opsForValue().get(DELEGATION_PREFIX + delegationId);
        if (json == null) return List.of();
        try {
            List<Delegation> found = delegationsReader.readValue(json);
            return found == null ? List.of() : found;
        } catch (Exception e) {
            log.warn("[CR-233] 조회 위임을 읽지 못했다 id={}..: {}", shortId(delegationId), e.getClass().getSimpleName());
            return List.of();
        }
    }

    /**
     * 대화 세션에 위임 번호와 그 대화가 쓸 도구를 묶는다. 수명은 위임의 남은 수명이라 위임이 끝나면 묶음도 같이 사라진다.
     *
     * @return 위임이 없어(기한이 지났거나 Redis 가 비워졌거나) 묶지 못했으면 false
     */
    public boolean bindSession(String tenantId, String sessionId, String delegationId, List<String> tools) {
        if (tenantId == null || sessionId == null || delegationId == null) return false;
        Long remainingMs = redis.getExpire(DELEGATION_PREFIX + delegationId, TimeUnit.MILLISECONDS);
        // -2 는 키 없음, -1 은 수명 없음. 수명 없는 위임은 만들지 않으므로 둘 다 없는 것으로 본다
        if (remainingMs == null || remainingMs <= 0) return false;
        String json;
        try {
            json = objectMapper.writeValueAsString(new SessionBinding(delegationId, tools == null ? List.of() : tools));
        } catch (Exception e) {
            throw new IllegalStateException("delegation binding not serializable", e);
        }
        redis.opsForValue().set(sessionKey(tenantId, sessionId), json, Duration.ofMillis(remainingMs));
        return true;
    }

    public void unbindSession(String tenantId, String sessionId) {
        if (tenantId == null || sessionId == null) return;
        redis.delete(sessionKey(tenantId, sessionId));
    }

    /** 대화 세션에 묶인 위임 목록. 다른 테넌트의 위임은 없는 것으로 본다(BIZ-348). */
    public List<Delegation> forSession(String tenantId, String sessionId) {
        return binding(tenantId, sessionId)
                .map(b -> find(b.delegationId()))
                .orElse(List.of()).stream()
                .filter(d -> tenantId.equals(d.tenantId()))
                .toList();
    }

    /**
     * 이 대화 세션에서 도구를 실행해도 되는지(BIZ-350). 위임이 묶인 세션은 묶을 때 정한 도구만 된다.
     * CLI 실행기는 서버 도구 목록을 통째로 받으므로 도구 실행 관문에서 이것으로 막는다.
     * 묶음이 없는 세션과 세션 밖 호출은 지금처럼 된다. Redis 를 읽지 못하면 위임 대화인지 알 수 없어 막지 않는다.
     * 그때는 위임 값도 실을 수 없어(http_request 가 위임 대상 연결을 부르지 않는다) 새 자료가 들어오지 않는다.
     */
    public boolean toolAllowed(String tenantId, String sessionId, String toolName) {
        if (tenantId == null || sessionId == null || sessionId.isBlank()) return true;
        try {
            return binding(tenantId, sessionId).map(b -> b.tools() != null && b.tools().contains(toolName))
                    .orElse(true);
        } catch (RuntimeException e) {
            log.warn("[CR-233] 위임 묶음을 읽지 못해 도구를 막지 않았다 session={} tool={}: {}",
                    sessionId, toolName, e.getClass().getSimpleName());
            return true;
        }
    }

    private Optional<SessionBinding> binding(String tenantId, String sessionId) {
        if (tenantId == null || sessionId == null || sessionId.isBlank()) return Optional.empty();
        String json = redis.opsForValue().get(sessionKey(tenantId, sessionId));
        if (json == null) return Optional.empty();
        try {
            return Optional.of(objectMapper.readValue(json, SessionBinding.class));
        } catch (Exception e) {
            // 읽지 못하는 묶음은 위임 대화로 보고 도구를 하나도 열지 않는다
            log.warn("[CR-233] 위임 묶음을 읽지 못했다 session={}: {}", sessionId, e.getClass().getSimpleName());
            return Optional.of(new SessionBinding(null, List.of()));
        }
    }

    public static String shortId(String delegationId) {
        if (delegationId == null) return "null";
        return delegationId.length() <= LOG_ID_CHARS ? delegationId : delegationId.substring(0, LOG_ID_CHARS);
    }

    private static String sessionKey(String tenantId, String sessionId) {
        return SESSION_PREFIX + tenantId + ":" + sessionId;
    }
}
