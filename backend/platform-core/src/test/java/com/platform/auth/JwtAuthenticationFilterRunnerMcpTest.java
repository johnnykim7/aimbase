package com.platform.auth;

import com.platform.domain.master.TenantEntity;
import com.platform.repository.RoleRepository;
import com.platform.repository.UserRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CR-217 TC-AUTH-217-002: 공용 실행기 CLI 의 도구 토큰. */
@DisplayName("도구 토큰 인증 (CR-217, BIZ-322)")
class JwtAuthenticationFilterRunnerMcpTest {

    private final JwtProvider jwt = new JwtProvider("cr217-test-secret-cr217-test-secret-0123456789", 1_800_000, 604_800_000);
    private final TenantRepository tenants = mock(TenantRepository.class);
    private final FilterChain chain = mock(FilterChain.class);
    private JwtAuthenticationFilter filter;
    private final AtomicReference<String> tenantSeen = new AtomicReference<>();

    @BeforeEach
    void setUp() throws Exception {
        filter = new JwtAuthenticationFilter(jwt, mock(UserRepository.class), mock(RoleRepository.class), tenants);
        doAnswer(c -> {
            tenantSeen.set(TenantContext.getTenantId());
            return null;
        }).when(chain).doFilter(any(), any());
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private void tenant(String id, String status) {
        TenantEntity t = new TenantEntity();
        t.setId(id);
        t.setStatus(status);
        when(tenants.findById(id)).thenReturn(Optional.of(t));
    }

    private MockHttpServletResponse call(String path, String token) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", path);
        req.setRequestURI(path);
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, chain);
        return res;
    }

    @Test
    @DisplayName("/mcp 에서 테넌트가 토큰의 회사 테넌트로 정해진다")
    void mcp_sets_token_tenant() throws Exception {
        tenant("acme_co", "active");

        call("/mcp", jwt.generateRunnerMcpToken("acme_co", "cli-runner-bp-office", 3600));

        assertThat(tenantSeen.get()).isEqualTo("acme_co");
        UserPrincipal p = (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertThat(p.getTenantId()).isEqualTo("acme_co");
        for (String path : new String[]{"/mcp-data/x", "/mcp-skills"}) {
            TenantContext.clear();
            call(path, jwt.generateRunnerMcpToken("acme_co", "r", 3600));
            assertThat(tenantSeen.get()).isEqualTo("acme_co");
        }
    }

    @Test
    @DisplayName("/api/v1/** 에서는 401 이고 다음으로 넘기지 않는다")
    void api_path_401() throws Exception {
        tenant("acme_co", "active");

        MockHttpServletResponse res = call("/api/v1/workflows", jwt.generateRunnerMcpToken("acme_co", "r", 3600));

        assertThat(res.getStatus()).isEqualTo(401);
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    @DisplayName("정지한 회사는 403, 머리글 테넌트가 다르면 403")
    void suspended_or_mismatch_403() throws Exception {
        tenant("acme_co", "suspended");
        assertThat(call("/mcp", jwt.generateRunnerMcpToken("acme_co", "r", 3600)).getStatus()).isEqualTo(403);

        tenant("beta_co", "active");
        TenantContext.setTenantId("bp_office");
        MockHttpServletResponse res = call("/mcp", jwt.generateRunnerMcpToken("beta_co", "r", 3600));
        assertThat(res.getStatus()).isEqualTo(403);
        assertThat(res.getContentAsString()).contains("tenant_mismatch");
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    @DisplayName("테넌트 표를 모르는 필터(옛 생성자)는 도구 토큰을 받지 않는다")
    void legacy_filter_rejects() throws Exception {
        filter = new JwtAuthenticationFilter(jwt, mock(UserRepository.class), mock(RoleRepository.class));
        assertThat(call("/mcp", jwt.generateRunnerMcpToken("acme_co", "r", 3600)).getStatus()).isEqualTo(401);
    }
}
