package com.platform.auth;

import com.platform.domain.master.ApiKeyEntity;
import com.platform.domain.master.TenantEntity;
import com.platform.repository.RoleRepository;
import com.platform.repository.UserRepository;
import com.platform.repository.master.ApiKeyRepository;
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

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CR-217 TC-AUTH-217-001: 회사 준비 키의 경로 제한과 정지, 삭제한 테넌트 키의 거절. */
@DisplayName("API 키 인증 (CR-217, BIZ-319, BIZ-321)")
class ApiKeyAuthenticationFilterCr217Test {

    private static final String PREPARE_KEY = "plat-prepare";
    private static final String TENANT_KEY = "plat-tenant";

    private final ApiKeyRepository keys = mock(ApiKeyRepository.class);
    private final TenantRepository tenants = mock(TenantRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final FilterChain chain = mock(FilterChain.class);
    private ApiKeyAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new ApiKeyAuthenticationFilter(users, mock(RoleRepository.class), keys, tenants);
        ApiKeyEntity prepare = new ApiKeyEntity();
        prepare.setId("k-prepare");
        prepare.setDomainApp("bp-office");
        prepare.setScope(Map.of(AppPrepareKeys.SCOPE_KEY, true));
        prepare.setActive(true);
        when(keys.findByKeyHashAndIsActiveTrue(ApiKeyIssuer.sha256(PREPARE_KEY))).thenReturn(Optional.of(prepare));
        ApiKeyEntity tenantKey = new ApiKeyEntity();
        tenantKey.setId("k-tenant");
        tenantKey.setTenantId("acme_co");
        tenantKey.setActive(true);
        when(keys.findByKeyHashAndIsActiveTrue(ApiKeyIssuer.sha256(TENANT_KEY))).thenReturn(Optional.of(tenantKey));
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private MockHttpServletResponse run(String key, String path) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", path);
        req.addHeader("X-API-Key", key);
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, chain);
        return res;
    }

    private void tenantStatus(String status) {
        TenantEntity t = new TenantEntity();
        t.setId("acme_co");
        t.setStatus(status);
        when(tenants.findById("acme_co")).thenReturn(Optional.of(t));
    }

    @Test
    @DisplayName("회사 준비 키는 창구에서 소비앱을 실은 주체가 되고 테넌트를 정하지 않는다")
    void prepare_key_on_prepare_path() throws Exception {
        run(PREPARE_KEY, "/api/v1/app-tenants/acme_co");

        UserPrincipal p = (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertThat(p.getRole()).isEqualTo(AppPrepareKeys.ROLE);
        assertThat(AppPrepareKeys.domainAppOf(p)).isEqualTo("bp-office");
        assertThat(TenantContext.getTenantId()).isNull();
        verify(chain).doFilter(any(), any());
    }

    @Test
    @DisplayName("회사 준비 키로 다른 경로를 부르면 403 이고 다음으로 넘기지 않는다")
    void prepare_key_elsewhere_403() throws Exception {
        MockHttpServletResponse res = run(PREPARE_KEY, "/api/v1/workflows");

        assertThat(res.getStatus()).isEqualTo(403);
        assertThat(res.getContentAsString()).contains("tenant_prepare_key_scope");
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    @DisplayName("정지한 테넌트 키는 403 tenant_suspended, 지운 테넌트 키는 401")
    void suspended_and_deleted_tenant_keys() throws Exception {
        tenantStatus("suspended");
        MockHttpServletResponse suspended = run(TENANT_KEY, "/api/v1/workflows");
        assertThat(suspended.getStatus()).isEqualTo(403);
        assertThat(suspended.getContentAsString()).contains("tenant_suspended");

        when(tenants.findById("acme_co")).thenReturn(Optional.empty());
        MockHttpServletResponse deleted = run(TENANT_KEY, "/api/v1/workflows");
        assertThat(deleted.getStatus()).isEqualTo(401);
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    @DisplayName("활성 테넌트 키는 그 테넌트로 정한다. 머리글이 다른 테넌트를 가리켜도 키의 테넌트다")
    void active_tenant_key() throws Exception {
        tenantStatus("active");
        TenantContext.setTenantId("beta_co");

        run(TENANT_KEY, "/api/v1/workflows");

        assertThat(TenantContext.getTenantId()).isEqualTo("acme_co");
        verify(chain).doFilter(any(), any());
    }
}
