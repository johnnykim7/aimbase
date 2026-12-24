package com.platform.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.session.WidgetDelegationStore.Delegation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CR-233: 조회 위임 저장과 대화 세션 묶기(TC-CHT-215, TC-CHT-217, TC-CHT-222).
 */
class WidgetDelegationStoreTest {

    private RedisTemplate<String, String> redis;
    private ValueOperations<String, String> values;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private WidgetDelegationStore store;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redis = mock(RedisTemplate.class);
        values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        store = new WidgetDelegationStore(redis, objectMapper);
    }

    @Test
    @DisplayName("TC-CHT-215 위임은 무작위 번호 키에 토큰 기한 수명으로 두고 번호에는 값이 없다")
    void saveUsesRandomIdAndTokenTtl() throws Exception {
        Delegation d = new Delegation("bp_office", "u-1", "office", "secret-value");

        String id1 = store.save(List.of(d), 1800);
        String id2 = store.save(List.of(d), 1800);

        assertThat(id1).isNotEqualTo(id2).hasSizeGreaterThanOrEqualTo(43).doesNotContain("secret-value");
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(values).set(eq(WidgetDelegationStore.DELEGATION_PREFIX + id1), json.capture(), eq(Duration.ofSeconds(1800)));
        assertThat(objectMapper.readValue(json.getValue(), Delegation[].class)).containsExactly(d);
    }

    @Test
    @DisplayName("TC-CHT-217 세션 묶음의 수명은 위임의 남은 수명이고, 위임이 없으면 묶지 않는다")
    void bindUsesRemainingLife() {
        when(redis.getExpire(WidgetDelegationStore.DELEGATION_PREFIX + "dlg-1", TimeUnit.MILLISECONDS)).thenReturn(90_000L);
        when(redis.getExpire(WidgetDelegationStore.DELEGATION_PREFIX + "gone", TimeUnit.MILLISECONDS)).thenReturn(-2L);

        assertThat(store.bindSession("bp_office", "s-1", "dlg-1", List.of("http_request"))).isTrue();
        verify(values).set(WidgetDelegationStore.SESSION_PREFIX + "bp_office:s-1",
                "{\"dlg\":\"dlg-1\",\"tools\":[\"http_request\"]}", Duration.ofMillis(90_000L));

        assertThat(store.bindSession("bp_office", "s-2", "gone", List.of("http_request"))).isFalse();
        verify(values, never()).set(eq(WidgetDelegationStore.SESSION_PREFIX + "bp_office:s-2"), anyString(), any(Duration.class));
    }

    @Test
    @DisplayName("TC-CHT-217 세션의 위임은 같은 테넌트 것만 돌려준다")
    void forSessionChecksTenant() throws Exception {
        when(values.get(WidgetDelegationStore.SESSION_PREFIX + "bp_office:s-1"))
                .thenReturn("{\"dlg\":\"dlg-1\",\"tools\":[\"http_request\"]}");
        when(values.get(WidgetDelegationStore.DELEGATION_PREFIX + "dlg-1"))
                .thenReturn(objectMapper.writeValueAsString(new Delegation("other_tenant", "u-1", "office", "v")));

        assertThat(store.forSession("bp_office", "s-1")).isEmpty();
        assertThat(store.forSession("bp_office", null)).isEmpty();
    }

    @Test
    @DisplayName("TC-CHT-236 위임 여럿은 한 키에 두고 세션으로 모두 읽으며, 다른 테넌트 원소는 뺀다")
    void severalDelegationsShareOneKey() {
        Delegation office = new Delegation("bp_office", "u-1", "office", "v1");
        Delegation mail = new Delegation("bp_office", "u-1", "mail", "v2");
        Delegation foreign = new Delegation("other_tenant", "u-1", "x", "v3");
        String id = store.save(List.of(office, mail, foreign), 600);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(values).set(eq(WidgetDelegationStore.DELEGATION_PREFIX + id), json.capture(), eq(Duration.ofSeconds(600)));
        when(values.get(WidgetDelegationStore.DELEGATION_PREFIX + id)).thenReturn(json.getValue());
        when(values.get(WidgetDelegationStore.SESSION_PREFIX + "bp_office:s-1"))
                .thenReturn("{\"dlg\":\"" + id + "\",\"tools\":[\"http_request\"]}");

        assertThat(store.forSession("bp_office", "s-1")).containsExactly(office, mail);
    }

    @Test
    @DisplayName("TC-CHT-236 CR-258 전에 저장된 객체 하나는 목록 하나로, 읽을 수 없는 값은 빈 목록으로 읽는다")
    void readsOldSingleShape() {
        when(values.get(WidgetDelegationStore.DELEGATION_PREFIX + "old")).thenReturn(
                "{\"tenant_id\":\"bp_office\",\"user_ref\":\"u-1\",\"connection_id\":\"office\",\"value\":\"v\"}");
        when(values.get(WidgetDelegationStore.DELEGATION_PREFIX + "bad")).thenReturn("not-json");

        assertThat(store.find("old")).containsExactly(new Delegation("bp_office", "u-1", "office", "v"));
        assertThat(store.find("bad")).isEmpty();
        assertThat(store.find("gone")).isEmpty();
    }

    @Test
    @DisplayName("TC-CHT-220 위임이 묶인 세션은 묶을 때 정한 도구만 실행하고, 묶음이 없거나 Redis 를 읽지 못하면 막지 않는다")
    void toolAllowedFollowsBinding() {
        when(values.get(WidgetDelegationStore.SESSION_PREFIX + "bp_office:s-1"))
                .thenReturn("{\"dlg\":\"dlg-1\",\"tools\":[\"http_request\"]}");
        when(values.get(WidgetDelegationStore.SESSION_PREFIX + "bp_office:s-bad")).thenReturn("not-json");
        when(values.get(WidgetDelegationStore.SESSION_PREFIX + "bp_office:s-down"))
                .thenThrow(new IllegalStateException("redis down"));

        assertThat(store.toolAllowed("bp_office", "s-1", "http_request")).isTrue();
        assertThat(store.toolAllowed("bp_office", "s-1", "bash")).isFalse();
        assertThat(store.toolAllowed("bp_office", "s-bad", "http_request")).isFalse();
        assertThat(store.toolAllowed("bp_office", "s-free", "bash")).isTrue();
        assertThat(store.toolAllowed("bp_office", null, "bash")).isTrue();
        assertThat(store.toolAllowed("bp_office", "s-down", "bash")).isTrue();
    }

    @Test
    @DisplayName("TC-CHT-222 위임의 문자열 표현과 로그용 번호에는 값이 없다")
    void toStringHidesValue() {
        assertThat(new Delegation("t", "u", "c", "secret-value").toString()).doesNotContain("secret-value");
        assertThat(WidgetDelegationStore.shortId("abcdefghijklmnop")).isEqualTo("abcdefgh");
    }
}
