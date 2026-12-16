package com.platform.speech.meeting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.api.ApiResponse;
import com.platform.auth.UserPrincipal;
import com.platform.domain.ConnectionEntity;
import com.platform.speech.MacServerTls;
import com.platform.speech.SttLocalConnections;
import com.platform.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * CR-247: 회의 듣기 웹소켓 핸드셰이크 검사(BIZ-361). 핸드셰이크도 보통 요청처럼 API 키 인증을 거친 뒤에 여기 온다.
 * 웹소켓 콜백은 다른 스레드에서 돌아 테넌트 문맥이 없으므로, 여기서 테넌트와 받아쓰기 연결을 정해 세션 속성에 담는다.
 */
@Component
public class MeetingHandshakeInterceptor implements HandshakeInterceptor {

    private static final Logger log = LoggerFactory.getLogger(MeetingHandshakeInterceptor.class);

    public static final String PATH = "/api/v1/speech/meetings/*/stream";
    static final String ATTR_TARGET = "meeting.target";

    private static final String PATH_HEAD = "/meetings/";
    private static final String PATH_TAIL = "/stream";
    private static final Pattern MEETING_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private final MeetingSettings settings;
    private final SttLocalConnections sttConnections;
    private final ObjectMapper objectMapper;

    public MeetingHandshakeInterceptor(MeetingSettings settings, SttLocalConnections sttConnections,
                                       ObjectMapper objectMapper) {
        this.settings = settings;
        this.sttConnections = sttConnections;
        this.objectMapper = objectMapper;
    }

    /** 한 회의 연결이 붙을 곳. 키는 메모리에만 두고 기록에 남기지 않는다. */
    public record Target(String tenantId, String meetingId, String userId,
                         String baseUrl, String apiKey, String certSha256) {
        @Override
        public String toString() {
            return "Target[" + tenantId + ":" + meetingId + "]";
        }
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        String tenantId = TenantContext.getTenantId();
        if (tenantId == null || tenantId.isBlank()) {
            return reject(response, HttpStatus.UNAUTHORIZED, "unauthorized");
        }
        String meetingId = meetingId(request.getURI().getRawPath());
        if (meetingId == null) {
            return reject(response, HttpStatus.BAD_REQUEST, "meeting_invalid:meeting_id");
        }
        if (!settings.enabled()) {
            return reject(response, HttpStatus.CONFLICT, "meeting_disabled");
        }
        Optional<ConnectionEntity> conn = sttConnections.findActive();
        Map<String, Object> cfg = conn.map(ConnectionEntity::getConfig).orElse(null);
        Object baseUrl = cfg == null ? null : cfg.get("base_url");
        if (baseUrl == null || String.valueOf(baseUrl).isBlank()) {
            return reject(response, HttpStatus.SERVICE_UNAVAILABLE, "meeting_stt_unavailable");
        }
        String certSha256;
        try {
            certSha256 = MacServerTls.fingerprint(cfg, String.valueOf(baseUrl));
        } catch (MacServerTls.ConfigException e) {
            log.warn("[CR-247] 받아쓰기 연결의 인증서 지문 설정이 맞지 않습니다: {}, {}", conn.get().getId(), e.getMessage());
            return reject(response, HttpStatus.SERVICE_UNAVAILABLE, "meeting_stt_unavailable");
        }
        attributes.put(ATTR_TARGET, new Target(tenantId, meetingId, userId(), String.valueOf(baseUrl),
                SttLocalConnections.apiKey(cfg), certSha256));
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
    }

    /** {@code .../meetings/{meeting_id}/stream} 의 회의 번호. 모양이 틀리면 null. 인코딩된 글자는 풀지 않고 틀린 것으로 본다. */
    static String meetingId(String rawPath) {
        if (rawPath == null || !rawPath.endsWith(PATH_TAIL)) return null;
        int head = rawPath.lastIndexOf(PATH_HEAD);
        if (head < 0) return null;
        int start = head + PATH_HEAD.length();
        int end = rawPath.length() - PATH_TAIL.length();
        if (end < start) return null;
        String id = rawPath.substring(start, end);
        return MEETING_ID.matcher(id).matches() ? id : null;
    }

    private static String userId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return null;
        if (auth.getPrincipal() instanceof UserPrincipal p) return p.getId();
        return auth.getName();
    }

    private boolean reject(ServerHttpResponse response, HttpStatus status, String code) {
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        try {
            response.getBody().write(objectMapper.writeValueAsBytes(ApiResponse.error(code)));
        } catch (Exception e) {
            log.debug("[CR-247] 핸드셰이크 거절 본문을 쓰지 못했습니다: {}", e.getMessage());
        }
        return false;
    }
}
