package com.platform.auth;

import com.platform.domain.RoleEntity;
import com.platform.domain.UserEntity;
import com.platform.repository.RoleRepository;
import com.platform.repository.UserRepository;
import com.platform.domain.master.TenantAdminEntity;
import com.platform.repository.master.TenantAdminRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.tenant.TenantContext;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * JWT Bearer 토큰 인증 필터.
 * Authorization: Bearer {token} 헤더에서 토큰을 추출하여 검증한다.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtProvider jwtProvider;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    /** CR-217: 도구 토큰의 테넌트가 정지했거나 없는지 본다. null 이면 도구 토큰을 받지 않는다. */
    private final TenantRepository tenantRepository;

    /** CR-220: 플랫폼, 소비앱 관리 창구의 주체를 찾는다. null 이면 두 창구에서 access 토큰을 받지 않는다. */
    private final TenantAdminRepository tenantAdminRepository;

    public JwtAuthenticationFilter(JwtProvider jwtProvider,
                                   UserRepository userRepository,
                                   RoleRepository roleRepository) {
        this(jwtProvider, userRepository, roleRepository, null);
    }

    public JwtAuthenticationFilter(JwtProvider jwtProvider,
                                   UserRepository userRepository,
                                   RoleRepository roleRepository,
                                   TenantRepository tenantRepository) {
        this(jwtProvider, userRepository, roleRepository, tenantRepository, null);
    }

    public JwtAuthenticationFilter(JwtProvider jwtProvider,
                                   UserRepository userRepository,
                                   RoleRepository roleRepository,
                                   TenantRepository tenantRepository,
                                   TenantAdminRepository tenantAdminRepository) {
        this.jwtProvider = jwtProvider;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.tenantRepository = tenantRepository;
        this.tenantAdminRepository = tenantAdminRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String header = request.getHeader("Authorization");
        String token = null;
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            token = header.substring(BEARER_PREFIX.length());
        } else {
            // CR-058: EventSource 는 커스텀 헤더 불가 → ?access_token= 쿼리 폴백.
            // 단, access 토큰은 로그 유출 리스크로 헤더 전용 유지 — widget 토큰만 허용.
            String queryToken = request.getParameter("access_token");
            if (queryToken != null && jwtProvider.validateToken(queryToken)) {
                try {
                    Claims probe = jwtProvider.extractClaims(queryToken);
                    if ("widget".equals(probe.get("type", String.class))) {
                        token = queryToken;
                    }
                } catch (Exception ignored) {
                    // fall through
                }
            }
        }

        if (token == null) {
            filterChain.doFilter(request, response);
            return;
        }
        if (!jwtProvider.validateToken(token)) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            Claims claims = jwtProvider.extractClaims(token);
            String tokenType = claims.get("type", String.class);

            // CR-058: widget 토큰 분기
            if ("widget".equals(tokenType)) {
                authenticateWidget(claims, request, response);
                filterChain.doFilter(request, response);
                return;
            }

            // CR-217 BIZ-324: 공용 실행기 CLI 의 도구 토큰. 서버 도구 통로에서만 받는다.
            if (JwtProvider.TYPE_RUNNER_MCP.equals(tokenType)) {
                if (authenticateRunnerMcp(claims, request, response)) {
                    filterChain.doFilter(request, response);
                }
                return;
            }

            if (!"access".equals(tokenType)) {
                filterChain.doFilter(request, response);
                return;
            }

            String userId = claims.getSubject();
            String tenantId = claims.get("tenant_id", String.class);
            String role = claims.get("role", String.class);
            String email = claims.get("email", String.class);
            String path = request.getRequestURI();

            if (path.startsWith("/api/v1/platform") || path.startsWith("/api/v1/apps/")) {
                // CR-220 BIZ-327: 두 창구의 역할은 토큰 글이 아니라 플랫폼 관리자 표에서 읽는다.
                // 회사 사용자 토큰의 역할은 회사가 정한 역할 번호라 플랫폼 역할 이름을 흉내 낼 수 있다.
                TenantAdminEntity admin = activePlatformAdmin(userId);
                if (admin == null) {
                    log.warn("Access token subject is not an active platform admin, path={}", path);
                    filterChain.doFilter(request, response);
                    return;
                }
                String adminRole = admin.getRole() != null ? admin.getRole() : PlatformRoles.SUPER_ADMIN;
                UserPrincipal principal = new UserPrincipal(userId, admin.getEmail(), tenantId, adminRole, Map.of());
                var authentication = new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities());
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } else {
                // CR-086: cross-tenant 사칭 차단. TenantResolver(@Order(-200))가 X-Tenant-Id 헤더/
                // tenant_id 쿼리에서 먼저 채운 TenantContext 와 access 토큰 tenant_id claim 이 불일치하면 거부.
                // 헤더 미지정(context==null) 시에는 토큰 claim 을 신뢰(기존 동작 보존).
                String contextTenant = TenantContext.getTenantId();
                if (contextTenant != null && tenantId != null && !contextTenant.equals(tenantId)) {
                    log.warn("Tenant mismatch — token claim='{}', X-Tenant-Id/context='{}', path={}",
                            tenantId, contextTenant, path);
                    response.sendError(HttpServletResponse.SC_FORBIDDEN,
                            "Tenant mismatch between access token and X-Tenant-Id header");
                    return;
                }

                // CR-096: 임퍼소네이션 토큰은 super admin 이 발급받은 합법 토큰이다.
                // subject 가 super admin UUID 라 대상 테넌트 DB users 에 없으므로 user 조회를 건너뛰고
                // claim 만으로 인증한다(CR-086 헤더 일치 가드는 위에서 이미 통과).
                Boolean impersonating = claims.get("impersonating", Boolean.class);
                if (Boolean.TRUE.equals(impersonating)) {
                    UserPrincipal principal = new UserPrincipal(userId, email, tenantId, role, Map.of(), true);
                    var auth = new UsernamePasswordAuthenticationToken(
                            principal, null, principal.getAuthorities());
                    auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                    filterChain.doFilter(request, response);
                    return;
                }

                UserEntity user = userRepository.findById(userId).orElse(null);
                if (user == null || !user.isActive()) {
                    filterChain.doFilter(request, response);
                    return;
                }

                Map<String, Object> permissions = Map.of();
                if (user.getRoleId() != null) {
                    permissions = roleRepository.findById(user.getRoleId())
                            .map(RoleEntity::getPermissions)
                            .orElse(Map.of());
                }

                UserPrincipal principal = new UserPrincipal(userId, user.getEmail(), tenantId, role, permissions);
                var authentication = new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities());
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }

        } catch (Exception e) {
            log.error("JWT authentication failed: {}", e.getMessage(), e);
        }

        filterChain.doFilter(request, response);
    }

    /** 토큰 주체가 활성 플랫폼 관리자면 그 행, 아니면 null. 회사 사용자 번호는 플랫폼 관리자 번호와 겹치지 않는다. */
    private TenantAdminEntity activePlatformAdmin(String subject) {
        if (tenantAdminRepository == null || subject == null) {
            return null;
        }
        UUID id;
        try {
            id = UUID.fromString(subject);
        } catch (IllegalArgumentException e) {
            return null;
        }
        return tenantAdminRepository.findById(id)
                .filter(a -> Boolean.TRUE.equals(a.getIsActive()))
                .orElse(null);
    }

    /**
     * CR-058: 위젯 토큰 인증.
     * - origin claim 과 요청 Origin 헤더 대조 (헤더 없으면 통과 — 서버간 테스트 허용)
     * - scopes claim 을 GrantedAuthority("SCOPE_*") 로 매핑
     * - TenantContext 설정 (TenantResolver 가 설정 못 했을 경우 대비)
     */
    private void authenticateWidget(Claims claims,
                                    HttpServletRequest request,
                                    HttpServletResponse response) {
        String originClaim = claims.get("origin", String.class);
        String requestOrigin = request.getHeader("Origin");
        if (requestOrigin != null && originClaim != null && !requestOrigin.equals(originClaim)) {
            // CR-203 (BIZ-302): 채팅창 전용 페이지(frame.html) 안의 요청은 Aimbase 와 같은 출처라 Origin 이
            // 소비앱이 아니다. 브라우저만 붙이는 Sec-Fetch-Site 가 same-origin 일 때만 대조를 건너뛴다.
            if (isSameOriginRequest(request)) {
                log.debug("Widget token origin check skipped for same-origin request, claim='{}'", originClaim);
            } else {
                log.warn("Widget token origin mismatch, claim='{}', request='{}'", originClaim, requestOrigin);
                return;
            }
        }

        String tenantId = claims.get("tenant_id", String.class);
        if (tenantId != null && !TenantContext.hasTenant()) {
            TenantContext.setTenantId(tenantId);
        }

        @SuppressWarnings("unchecked")
        List<String> scopes = claims.get("scopes", List.class);
        List<GrantedAuthority> authorities = new ArrayList<>();
        if (scopes != null) {
            for (String s : scopes) {
                authorities.add(new SimpleGrantedAuthority("SCOPE_" + s));
            }
        }

        String userRef = claims.get("user_ref", String.class);
        String subject = claims.getSubject();
        String principalId = userRef != null ? userRef : (subject != null ? subject : "widget");

        // CR-075: ClaudeCliAdapter 자동 라우팅용 — 토큰의 user_ref 를 ThreadLocal 에 주입.
        // AgentIdRequestFilter 의 finally 가 요청 종료 시 clear 한다.
        if (userRef != null && !userRef.isBlank()) {
            com.platform.llm.adapter.RequestContext.setUserRef(userRef);
        }

        // CR-178: 대화 목록과 위젯 프로젝트의 주인은 user_ref 다. 없으면 주인이 없는 토큰으로 본다(BIZ-170).
        // CR-194: 묻는 사람 이름과 함께 보기 키도 같이 둔다. 함께 보기 키는 user_ref 가 있는 토큰에만 실린다(PRD-637).
        Map<String, Object> widgetInfo = new java.util.HashMap<>();
        if (userRef != null && !userRef.isBlank()) {
            widgetInfo.put(com.platform.session.ChatOwner.USER_REF_KEY, userRef);
            String userName = claims.get("user_name", String.class);
            if (userName != null) widgetInfo.put(com.platform.session.ChatOwner.USER_NAME_KEY, userName);
            String shareKey = claims.get("share_key", String.class);
            if (shareKey != null) widgetInfo.put(com.platform.session.ChatOwner.SHARE_KEY_KEY, shareKey);
            // CR-233: 조회 위임은 user_ref 가 있는 토큰에만 발급된다(BIZ-345)
            String delegationId = claims.get(com.platform.session.ChatOwner.DELEGATION_KEY, String.class);
            if (delegationId != null) widgetInfo.put(com.platform.session.ChatOwner.DELEGATION_KEY, delegationId);
        }
        // CR-233: 대화 연결 고정은 사람과 무관하게 둔다(BIZ-346)
        @SuppressWarnings("unchecked")
        List<String> connectionIds = claims.get(com.platform.session.ChatOwner.CONNECTION_IDS_KEY, List.class);
        if (connectionIds != null && !connectionIds.isEmpty()) {
            widgetInfo.put(com.platform.session.ChatOwner.CONNECTION_IDS_KEY, List.copyOf(connectionIds));
        }
        // CR-206: 허용 자료 목록은 사람이 아니라 사무소 단위라 user_ref 가 없어도 둔다(BIZ-290)
        @SuppressWarnings("unchecked")
        List<String> ragSourceIds = claims.get(com.platform.session.ChatOwner.RAG_SOURCE_IDS_KEY, List.class);
        if (ragSourceIds != null && !ragSourceIds.isEmpty()) {
            widgetInfo.put(com.platform.session.ChatOwner.RAG_SOURCE_IDS_KEY, List.copyOf(ragSourceIds));
        }
        UserPrincipal principal = new UserPrincipal(
                principalId, principalId, tenantId, com.platform.session.ChatOwner.WIDGET_ROLE, widgetInfo);

        var authentication = new UsernamePasswordAuthenticationToken(
                principal, null, authorities);
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    /** CR-217: 도구 토큰을 받는 경로. 실행기의 CLI 가 부르는 서버 도구 통로뿐이다. */
    static boolean isRunnerMcpPath(String path) {
        if (path == null) return false;
        return path.equals("/mcp") || path.startsWith("/mcp/")
                || path.equals("/mcp-skills") || path.startsWith("/mcp-skills/")
                || path.equals("/mcp-data") || path.startsWith("/mcp-data/");
    }

    /**
     * CR-217 BIZ-324: 도구 토큰 인증. 토큰의 테넌트로 요청을 정한다. 통로 밖이면 401, 머리글 테넌트가 토큰과 다르면 403,
     * 테넌트가 없거나 정지면 BIZ-323 과 같이 끊는다. 이어 가도 되면 true.
     */
    private boolean authenticateRunnerMcp(Claims claims, HttpServletRequest request,
                                          HttpServletResponse response) throws IOException {
        String path = request.getRequestURI();
        if (!isRunnerMcpPath(path) || tenantRepository == null) {
            TenantAccessGate.write(response, HttpServletResponse.SC_UNAUTHORIZED, "runner_mcp_token_path");
            return false;
        }
        String tenantId = claims.get("tenant_id", String.class);
        if (tenantId == null || tenantId.isBlank()) {
            TenantAccessGate.write(response, HttpServletResponse.SC_UNAUTHORIZED, "runner_mcp_token_invalid");
            return false;
        }
        String contextTenant = TenantContext.getTenantId();
        if (contextTenant != null && !contextTenant.equals(tenantId)) {
            log.warn("Runner MCP token tenant mismatch, token='{}', context='{}', path={}", tenantId, contextTenant, path);
            TenantAccessGate.write(response, HttpServletResponse.SC_FORBIDDEN, "tenant_mismatch");
            return false;
        }
        TenantAccessGate.Rejection rejection = TenantAccessGate.check(tenantRepository, tenantId);
        if (rejection != null) {
            TenantAccessGate.write(response, rejection.status(), rejection.message());
            return false;
        }
        TenantContext.setTenantId(tenantId);
        String agentName = claims.get("agent_name", String.class);
        UserPrincipal principal = new UserPrincipal("runner-mcp-" + (agentName != null ? agentName : "unknown"),
                "runner-mcp@system", tenantId, "admin", Map.of());
        var authentication = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        return true;
    }

    /**
     * 브라우저는 https 와 localhost 주소에만 Sec-Fetch-Site 를 붙인다. http 주소(개발기)의 채팅창 전용 페이지 요청도
     * 알아보도록 Origin 이 이 서버 주소와 같은지도 본다. Origin 은 페이지 스크립트가 바꿀 수 없어 같으면 이 서버가 내준 페이지의 요청이다.
     */
    private static boolean isSameOriginRequest(HttpServletRequest request) {
        if ("same-origin".equals(request.getHeader("Sec-Fetch-Site"))) {
            return true;
        }
        try {
            return request.getHeader("Origin") != null && !CorsUtils.isCorsRequest(request);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
