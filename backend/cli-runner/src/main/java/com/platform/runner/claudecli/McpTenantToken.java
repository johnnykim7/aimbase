package com.platform.runner.claudecli;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * CR-217 BIZ-322: 소비앱 공용 실행기로 온 회사 요청의 도구 토큰.
 *
 * <p>api 가 회사 테넌트에 묶어 서명한 토큰이다. CLI 에 넣는 MCP 설정에서 Aimbase 서버 항목의 인증을 이 토큰으로 바꿔
 * CLI 의 서버 도구가 host 테넌트가 아니라 회사 테넌트를 보게 한다. 실행기는 서명을 확인하지 않는다(서버가 한다).
 * 기한만 읽어 오래 쓴 일꾼을 갈지 정한다.</p>
 */
public final class McpTenantToken {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    static final String AGENT_ID_HEADER = "X-Aimbase-Agent-Id";

    /** 지금 일꾼의 토큰 기한이 이 안으로 남았으면 새 토큰으로 일꾼을 다시 띄운다. */
    public static final Duration RENEW_BEFORE = Duration.ofHours(1);

    private McpTenantToken() {}

    /** 토큰의 기한. 읽을 수 없으면 null. */
    public static Instant expiresAt(String token) {
        if (token == null) return null;
        String[] parts = token.split("\\.");
        if (parts.length < 2) return null;
        try {
            byte[] json = Base64.getUrlDecoder().decode(parts[1]);
            Object exp = MAPPER.readValue(new String(json, StandardCharsets.UTF_8), MAP_TYPE).get("exp");
            return exp instanceof Number n ? Instant.ofEpochSecond(n.longValue()) : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 같은 run 의 살아 있는 일꾼을 새 요청에 그대로 써도 되나. 토큰을 싣는지 여부가 같아야 하고,
     * 싣는다면 지금 일꾼 토큰의 기한이 {@link #RENEW_BEFORE} 보다 많이 남아야 한다. api 는 부를 때마다 토큰을 새로 만들어
     * 값이 다르다고 갈면 턴마다 일꾼을 다시 띄우게 된다.
     */
    public static boolean reusable(String current, String requested, Instant now) {
        if ((current == null) != (requested == null)) return false;
        if (current == null || current.equals(requested)) return true;
        Instant exp = expiresAt(current);
        return exp != null && exp.isAfter(now.plus(RENEW_BEFORE));
    }

    /**
     * MCP 설정에서 Aimbase 서버 항목(aimbase-server 와 주소의 앞부분이 같은 항목)의 인증을 이 토큰으로 바꾸고
     * 실행기 자기 등록 번호 머리글을 뺀다. 토큰이 없거나 aimbase-server 항목이 없으면 그대로 돌려준다.
     *
     * @throws IllegalStateException 설정을 읽지 못했을 때. 실행기 키가 실린 채로 CLI 를 띄우면 회사 요청이 host 자료를 보게 된다
     */
    @SuppressWarnings("unchecked")
    public static String apply(String mcpConfig, String token) {
        if (token == null || token.isBlank() || mcpConfig == null || mcpConfig.isBlank()) return mcpConfig;
        Map<String, Object> root;
        try {
            root = MAPPER.readValue(mcpConfig, MAP_TYPE);
        } catch (Exception e) {
            throw new IllegalStateException("BIZ-322: MCP 설정을 읽지 못해 회사 도구 토큰을 넣지 못했습니다", e);
        }
        if (!(root.get("mcpServers") instanceof Map<?, ?> rawServers)) return mcpConfig;
        Map<String, Object> servers = (Map<String, Object>) rawServers;
        if (!(servers.get("aimbase-server") instanceof Map<?, ?> server) || !(server.get("url") instanceof String url)) {
            return mcpConfig;
        }
        String origin = origin(url);
        for (Object value : servers.values()) {
            if (!(value instanceof Map<?, ?> entry) || !(entry.get("url") instanceof String u)) continue;
            if (origin == null || !origin.equals(origin(u))) continue;
            Map<String, Object> headers = new LinkedHashMap<>();
            if (entry.get("headers") instanceof Map<?, ?> h) h.forEach((k, v) -> headers.put(String.valueOf(k), v));
            headers.keySet().removeIf(k -> k.equalsIgnoreCase("Authorization") || k.equalsIgnoreCase("X-API-Key")
                    || k.equalsIgnoreCase(AGENT_ID_HEADER));
            headers.put("Authorization", "Bearer " + token);
            ((Map<String, Object>) entry).put("headers", headers);
        }
        try {
            return MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            throw new IllegalStateException("BIZ-322: 회사 도구 토큰을 넣은 MCP 설정을 만들지 못했습니다", e);
        }
    }

    private static String origin(String url) {
        try {
            URI u = URI.create(url);
            if (u.getScheme() == null || u.getHost() == null) return null;
            return u.getScheme().toLowerCase() + "://" + u.getHost().toLowerCase() + ":" + u.getPort();
        } catch (Exception e) {
            return null;
        }
    }
}
