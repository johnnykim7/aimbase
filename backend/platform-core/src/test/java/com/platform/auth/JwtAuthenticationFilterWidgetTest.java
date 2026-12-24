package com.platform.auth;

import com.platform.repository.RoleRepository;
import com.platform.repository.UserRepository;
import com.platform.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CR-058: JwtAuthenticationFilter 의 widget 토큰 분기 검증.
 */
@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterWidgetTest {

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private HttpServletRequest request;
    @Mock private HttpServletResponse response;
    @Mock private FilterChain chain;

    private JwtProvider jwtProvider;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        jwtProvider = new JwtProvider(
                "cr058-filter-widget-test-secret-which-is-long-enough-1234",
                1800_000L, 604800_000L);
        filter = new JwtAuthenticationFilter(jwtProvider, userRepository, roleRepository);
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    void downstreamFailure_propagatesAndRunsOnce() throws Exception {
        String widget = jwtProvider.generateWidgetToken(
                "tenant-abc", "rescue", "user-1", List.of("chat:tts"), "https://oms.com", 60L);
        String access = jwtProvider.generateImpersonationToken("admin-1", "a@local", "tenant-abc", 60_000L);
        for (String token : List.of(widget, access)) {
            FilterChain failing = org.mockito.Mockito.mock(FilterChain.class);
            org.mockito.Mockito.doThrow(new IllegalStateException("controller")).when(failing).doFilter(request, response);
            when(request.getHeader("Authorization")).thenReturn("Bearer " + token);

            org.assertj.core.api.Assertions.assertThatThrownBy(() -> filter.doFilter(request, response, failing))
                    .hasMessage("controller");

            verify(failing).doFilter(request, response);
        }
    }

    @Test
    void widgetToken_authenticatesWithScopeAuthorities() throws Exception {
        String token = jwtProvider.generateWidgetToken(
                "tenant-abc", "rescue", "user-1",
                List.of("chat:stream", "rag:read"),
                "https://oms.com", 60L);
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(request.getHeader("Origin")).thenReturn("https://oms.com");

        filter.doFilter(request, response, chain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("SCOPE_chat:stream", "SCOPE_rag:read");
        assertThat(TenantContext.getTenantId()).isEqualTo("tenant-abc");
        verify(chain).doFilter(request, response);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("TC-CHT-145 4 토큰의 묻는 사람 이름과 함께 보기 키가 사용자 정보에 실린다")
    void widgetToken_carriesUserNameAndShareKey() throws Exception {
        String token = jwtProvider.generateWidgetToken(
                "tenant-abc", null, "123", "cs_kim", "bo2:cs-inquiry:12345",
                List.of("chat:stream"), "https://oms.com", 60L);
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(request.getHeader("Origin")).thenReturn("https://oms.com");

        filter.doFilter(request, response, chain);

        com.platform.auth.UserPrincipal principal =
                (com.platform.auth.UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertThat(com.platform.session.ChatOwner.of(principal)).isEqualTo("123");
        assertThat(com.platform.session.ChatOwner.userNameOf(principal)).isEqualTo("cs_kim");
        assertThat(com.platform.session.ChatOwner.shareKeyOf(principal)).isEqualTo("bo2:cs-inquiry:12345");
    }

    @Test
    void widgetToken_rejectsWhenOriginMismatch() throws Exception {
        String token = jwtProvider.generateWidgetToken(
                "tenant-abc", null, null,
                List.of("chat:stream"),
                "https://oms.com", 60L);
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(request.getHeader("Origin")).thenReturn("https://evil.com");

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(chain).doFilter(request, response); // 필터는 체인 전파하되 인증 미설정
    }

    @Test
    @org.junit.jupiter.api.DisplayName("TC-FRM-003 Origin 이 없으면 지금처럼 인증된다")
    void widgetToken_skipsOriginCheckWhenHeaderAbsent() throws Exception {
        // 서버간 헬스체크/테스트용 호출은 Origin 헤더 없이 올 수 있다.
        String token = jwtProvider.generateWidgetToken(
                "tenant-abc", null, null,
                List.of("chat:stream"),
                "https://oms.com", 60L);
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(request.getHeader("Origin")).thenReturn(null);

        filter.doFilter(request, response, chain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("SCOPE_chat:stream");
    }

    @Test
    void widgetToken_acceptedViaQueryParamForSse() throws Exception {
        String token = jwtProvider.generateWidgetToken(
                "tenant-abc", null, null,
                List.of("workflow:subscribe"),
                null, 60L);
        when(request.getHeader("Authorization")).thenReturn(null);
        when(request.getParameter("access_token")).thenReturn(token);

        filter.doFilter(request, response, chain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("SCOPE_workflow:subscribe");
    }

    @Test
    void accessToken_notAcceptedViaQueryParam() throws Exception {
        // access 토큰은 로그 유출 리스크로 쿼리 전달 금지 — 인증 미설정 채 통과
        String access = jwtProvider.generateAccessToken("u1", "a@b.com", "t1", "USER");
        when(request.getHeader("Authorization")).thenReturn(null);
        when(request.getParameter("access_token")).thenReturn(access);

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(chain).doFilter(request, response);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("TC-CHT-159 user_ref 없는 토큰이라도 허용 자료 목록은 사용자 정보에 실린다")
    void widgetToken_carriesRagSourceIdsWithoutUserRef() throws Exception {
        String token = jwtProvider.generateWidgetToken(
                "tenant-abc", null, null, null, null,
                List.of("chat:stream", "rag:read"), "https://oms.com", 60L, List.of("kb_a", "kb_b"));
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(request.getHeader("Origin")).thenReturn("https://oms.com");

        filter.doFilter(request, response, chain);

        com.platform.auth.UserPrincipal principal =
                (com.platform.auth.UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertThat(com.platform.session.ChatOwner.of(principal)).isNull();
        assertThat(com.platform.session.ChatOwner.ragSourceIdsOf(principal)).containsExactly("kb_a", "kb_b");
    }

    @Test
    @org.junit.jupiter.api.DisplayName("TC-FRM-001 claim 과 Origin 이 달라도 Sec-Fetch-Site 가 same-origin 이면 인증된다")
    void widgetToken_sameOriginRequest_skipsOriginCheck() throws Exception {
        // CR-203 (BIZ-302): 전용 페이지 안의 요청은 Aimbase 출처라 Origin 이 소비앱(claim)과 다르다.
        String token = jwtProvider.generateWidgetToken(
                "tenant-abc", null, null,
                List.of("chat:stream"),
                "https://lexflow.site", 60L);
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(request.getHeader("Origin")).thenReturn("https://aimbase.example");
        when(request.getHeader("Sec-Fetch-Site")).thenReturn("same-origin");

        filter.doFilter(request, response, chain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("SCOPE_chat:stream");
        assertThat(TenantContext.getTenantId()).isEqualTo("tenant-abc");
    }

    @Test
    @org.junit.jupiter.api.DisplayName("TC-FRM-002 claim 과 Origin 이 다르고 Sec-Fetch-Site 가 cross-site 면 거절된다")
    void widgetToken_crossSiteRequest_rejected() throws Exception {
        String token = jwtProvider.generateWidgetToken(
                "tenant-abc", null, null,
                List.of("chat:stream"),
                "https://lexflow.site", 60L);
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(request.getHeader("Origin")).thenReturn("https://other.site");
        when(request.getHeader("Sec-Fetch-Site")).thenReturn("cross-site");

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(chain).doFilter(request, response);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("TC-FRM-002 claim 과 Origin 이 다르고 Sec-Fetch-Site 가 없으면 거절된다")
    void widgetToken_noFetchSite_rejected() throws Exception {
        String token = jwtProvider.generateWidgetToken(
                "tenant-abc", null, null,
                List.of("chat:stream"),
                "https://lexflow.site", 60L);
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(request.getHeader("Origin")).thenReturn("https://other.site");
        when(request.getHeader("Sec-Fetch-Site")).thenReturn(null);

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(chain).doFilter(request, response);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("TC-FRM-007 Sec-Fetch-Site 가 없어도 Origin 이 이 서버 주소와 같으면 인증된다")
    void widgetToken_originEqualsServer_withoutFetchSite_authenticates() throws Exception {
        String token = jwtProvider.generateWidgetToken(
                "tenant-abc", null, null,
                List.of("chat:stream"),
                "http://59.8.160.12:3224", 60L);
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(request.getHeader("Origin")).thenReturn("http://59.8.160.12:8280");
        when(request.getHeader("Sec-Fetch-Site")).thenReturn(null);
        when(request.getScheme()).thenReturn("http");
        when(request.getServerName()).thenReturn("59.8.160.12");
        when(request.getServerPort()).thenReturn(8280);

        filter.doFilter(request, response, chain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(TenantContext.getTenantId()).isEqualTo("tenant-abc");
    }

    @Test
    @org.junit.jupiter.api.DisplayName("TC-FRM-008 Sec-Fetch-Site 가 없고 Origin 이 이 서버와 포트만 다르면 거절된다")
    void widgetToken_originDiffersFromServerPort_withoutFetchSite_rejected() throws Exception {
        String token = jwtProvider.generateWidgetToken(
                "tenant-abc", null, null,
                List.of("chat:stream"),
                "http://59.8.160.12:3224", 60L);
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(request.getHeader("Origin")).thenReturn("http://59.8.160.12:3225");
        when(request.getHeader("Sec-Fetch-Site")).thenReturn(null);
        when(request.getScheme()).thenReturn("http");
        when(request.getServerName()).thenReturn("59.8.160.12");
        when(request.getServerPort()).thenReturn(8280);

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(chain).doFilter(request, response);
    }
}
