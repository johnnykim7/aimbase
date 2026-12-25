package com.platform.config;

import com.platform.auth.ApiKeyAuthenticationFilter;
import com.platform.auth.JwtAuthenticationFilter;
import com.platform.auth.JwtProvider;
import com.platform.auth.TokenAwareAuthenticationEntryPoint;
import com.platform.mcp.admin.AdminMcpTenantGuard;
import com.platform.repository.master.ApiKeyRepository;
import com.platform.repository.master.TenantAdminRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.repository.RoleRepository;
import com.platform.repository.UserRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import jakarta.servlet.DispatcherType;

/**
 * Sprint 22: JWT + API Key 인증, RBAC 적용.
 *
 * Multi-Tenancy v4:
 * - /api/v1/platform/** → ROLE_SUPER_ADMIN 전용
 * - /api/v1/admin/** → ROLE_ADMIN 이상
 * - TenantResolver Filter는 @Order(1)로 SecurityFilterChain 전에 실행됨
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

    private final JwtProvider jwtProvider;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final PlatformSettingsService settings;
    private final TenantRepository tenantRepository;
    private final TenantAdminRepository tenantAdminRepository;

    public SecurityConfig(JwtProvider jwtProvider,
                          UserRepository userRepository,
                          RoleRepository roleRepository,
                          ApiKeyRepository apiKeyRepository,
                          PlatformSettingsService settings,
                          TenantRepository tenantRepository,
                          TenantAdminRepository tenantAdminRepository) {
        this.tenantRepository = tenantRepository;
        this.tenantAdminRepository = tenantAdminRepository;
        this.jwtProvider = jwtProvider;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.settings = settings;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @ConditionalOnProperty(name = "security.enabled", havingValue = "true", matchIfMissing = true)
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        var jwtFilter = new JwtAuthenticationFilter(jwtProvider, userRepository, roleRepository, tenantRepository,
                tenantAdminRepository);
        var apiKeyFilter = new ApiKeyAuthenticationFilter(userRepository, roleRepository, apiKeyRepository, tenantRepository);

        http
            .cors(Customizer.withDefaults())  // CR-058: CorsConfigurationSource bean 사용
            .csrf(csrf -> csrf.disable())
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // CR-203 (BIZ-300): 채팅창 전용 페이지만 허용 주소의 화면에 끼워지고, 나머지는 지금처럼 DENY
            .headers(headers -> headers
                .frameOptions(frame -> frame.disable())
                .addHeaderWriter(new WidgetFrameHeaderWriter(settings)))
            // 기본값은 로그인이 없거나 끝난 요청에도 403 을 돌려줘, 관리 화면이 로그인 화면으로 보내지 못했다.
            .exceptionHandling(eh -> eh.authenticationEntryPoint(new TokenAwareAuthenticationEntryPoint(jwtProvider)))
            .authorizeHttpRequests(auth -> auth
                // CR-082 root fix (2026-04-30): ASYNC dispatch (SseEmitter.complete/completeWithError 후의 재진입)
                // 는 권한 재검사를 건너뛴다. 이미 첫 진입 시 jwtFilter 가 인증 통과한 동일 요청이며,
                // VT 종료 시점의 SecurityContextHolder 가 비어 있어 AuthorizationFilter 가 거부 → 403 으로 응답하는
                // race 가 위젯에 "network error" 로 노출되는 문제를 차단한다.
                .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                // CR-255 (BIZ-375): 상태 확인과 지표만 로그인 없이 연다. /actuator 아래 나머지는 앱이 만든 주소까지 막는다.
                .requestMatchers("/actuator", "/actuator/health", "/actuator/health/**", "/actuator/info",
                        "/actuator/metrics", "/actuator/metrics/**", "/actuator/prometheus").permitAll()
                .requestMatchers("/actuator/**").denyAll()
                .requestMatchers("/swagger-ui/**", "/api-docs/**", "/ws/**").permitAll()
                // CR-058: 위젯 번들·가이드 정적 리소스 — 인증 없이 공개 (소비앱이 CDN 처럼 소비)
                .requestMatchers("/widget/**").permitAll()
                // CR-182: 공유 링크는 받는 사람이 로그인 없이 연다. 링크 비밀값과 기한으로 막는다.
                .requestMatchers("/share/**").permitAll()
                // 기타 SSE 는 인증 없음
                .requestMatchers("/sse/**").permitAll()
                // CR-150: 관리 도구 MCP 는 X-API-Key 또는 로그인 토큰으로 인증. 테넌트 대조는 AdminMcpTenantGuard
                .requestMatchers("/admin-mcp/**").authenticated()
                // CR-072: 서버 도구 MCP endpoint — X-API-Key 인증 (ApiKeyAuthenticationFilter 가 처리)
                // CR-147: 스킬 도구 전용 통로 /mcp-skills 도 같은 인증
                .requestMatchers("/mcp/**", "/mcp-skills/**", "/mcp-data/**").authenticated()
                // CR-186: 음성 대화 중계 웹소켓은 브라우저가 Authorization 머리글을 붙일 수 없어 입장권으로만 연다(BIZ-253)
                .requestMatchers(com.platform.speech.voice.VoiceTicketService.STREAM_PATH).permitAll()
                // 인증 엔드포인트
                .requestMatchers("/api/v1/auth/**").permitAll()
                // 사이드카 토큰 조회 (인증 없이 접근 가능 — 사이드카 기동 시 호출)
                .requestMatchers("/api/v1/platform/agent-accounts/*/token").permitAll()
                // CR-156: agent 등록, 하트비트, 해제는 열어 두지 않는다. 열어 두면 누구나 같은 이름으로 등록해
                // CLI 요청을 가로챈다. 아래 /api/v1/** 인증을 받고, 테넌트 키의 테넌트에 등록된다(BIZ-126).
                // RBAC
                .requestMatchers("/api/v1/platform/**").hasRole("SUPER_ADMIN")
                // CR-217 BIZ-321: 소비앱 회사 준비 창구는 회사 준비 키만
                .requestMatchers("/api/v1/app-tenants", "/api/v1/app-tenants/**").hasRole("APP_PREPARE")
                // CR-220 BIZ-326: 앱 관리자 로그인이 없어 App Admin 토큰이 만들어지지 않는다. 소비앱 관리 창구는 최고 관리자만
                .requestMatchers("/api/v1/apps/**").hasRole("SUPER_ADMIN")
                .requestMatchers("/api/v1/admin/**").hasAnyRole("ADMIN", "SUPER_ADMIN")
                // 그 외 API — 인증 필요
                // CR-196: 1년 토큰과 만료 알림 수신자는 테넌트 관리자만 (PRD-646)
                .requestMatchers("/api/v1/cli-account-tokens", "/api/v1/cli-token-recipients",
                        "/api/v1/connections/*/account-token",
                        "/api/v1/connections/*/codex-login", "/api/v1/connections/*/codex-login/*")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN")
                // CR-261: 발음 사전은 회사 전체의 음성에 적용되어 테넌트 관리자만 (PRD-718)
                .requestMatchers("/api/v1/pronunciations", "/api/v1/pronunciations/**").hasAnyRole("ADMIN", "SUPER_ADMIN")
                .requestMatchers("/api/v1/**").authenticated()
                .anyRequest().permitAll()
            )
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(apiKeyFilter, JwtAuthenticationFilter.class)
            .addFilterAfter(new AdminMcpTenantGuard(), ApiKeyAuthenticationFilter.class);

        return http.build();
    }
}
