package com.platform.auth;

import com.platform.domain.master.TenantAdminEntity;
import com.platform.repository.RoleRepository;
import com.platform.repository.UserRepository;
import com.platform.repository.master.TenantAdminRepository;
import com.platform.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * CR-220 BIZ-327: 플랫폼, 소비앱 관리 창구의 역할은 플랫폼 관리자 표에서 읽는다.
 */
class JwtAuthenticationFilterPlatformAdminTest {

    private final TenantAdminRepository admins = mock(TenantAdminRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private JwtProvider jwt;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        jwt = new JwtProvider("cr220-platform-admin-test-secret-which-is-long-enough-1234",
                1800_000L, 604800_000L);
        filter = new JwtAuthenticationFilter(jwt, users, mock(RoleRepository.class), null, admins);
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private TenantAdminEntity admin(String role, boolean active) {
        TenantAdminEntity a = new TenantAdminEntity();
        a.setId(UUID.randomUUID());
        a.setEmail("admin@aimbase.local");
        a.setRole(role);
        a.setIsActive(active);
        when(admins.findById(a.getId())).thenReturn(Optional.of(a));
        return a;
    }

    private Authentication run(String path, String token) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setRequestURI(path);
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        filter.doFilterInternal(request, response, chain);
        verify(chain).doFilter(request, response);
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private static String authority(Authentication auth) {
        return auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).findFirst().orElse(null);
    }

    @Test
    void tenantUserWithSuperAdminRoleId_isNotAuthenticatedOnPlatformPath() throws Exception {
        String userId = UUID.randomUUID().toString();
        String token = jwt.generateAccessToken(userId, "u@companyA.com", "axopm_companyA", "super_admin");

        assertThat(run("/api/v1/platform/tenants", token)).isNull();
        verify(users, never()).findById(any());
    }

    @Test
    void tenantUserWithSuperAdminRoleId_isNotAuthenticatedOnAppPath() throws Exception {
        String token = jwt.generateAccessToken(UUID.randomUUID().toString(), "u@companyA.com",
                "axopm_companyA", "super_admin");

        assertThat(run("/api/v1/apps/shopai/tenants", token)).isNull();
    }

    @Test
    void platformAdmin_roleComesFromAdminRowNotClaim() throws Exception {
        TenantAdminEntity a = admin("super_admin", true);
        String token = jwt.generateAccessToken(a.getId().toString(), a.getEmail(), null, "viewer");

        Authentication auth = run("/api/v1/apps/shopai/tenants", token);

        assertThat(auth).isNotNull();
        assertThat(authority(auth)).isEqualTo("ROLE_SUPER_ADMIN");
    }

    @Test
    void platformAdminWithOtherRole_doesNotGainSuperAdminFromClaim() throws Exception {
        TenantAdminEntity a = admin("platform_admin", true);
        String token = jwt.generateAccessToken(a.getId().toString(), a.getEmail(), null, "super_admin");

        assertThat(authority(run("/api/v1/platform/tenants", token))).isEqualTo("ROLE_PLATFORM_ADMIN");
    }

    @Test
    void inactivePlatformAdmin_isNotAuthenticated() throws Exception {
        TenantAdminEntity a = admin("super_admin", false);
        String token = jwt.generateAccessToken(a.getId().toString(), a.getEmail(), null, "super_admin");

        assertThat(run("/api/v1/platform/tenants", token)).isNull();
    }

    @Test
    void impersonationToken_isAuthenticatedOnPlatformPath() throws Exception {
        TenantAdminEntity a = admin("super_admin", true);
        String token = jwt.generateImpersonationToken(a.getId().toString(), a.getEmail(), "bp_office", 600);

        assertThat(authority(run("/api/v1/platform/tenants", token))).isEqualTo("ROLE_SUPER_ADMIN");
    }

    @Test
    void nonUuidSubject_isNotAuthenticatedWithoutLookup() throws Exception {
        String token = jwt.generateAccessToken("user-1", "u@example.com", "tenant-1", "super_admin");

        assertThat(run("/api/v1/platform/tenants", token)).isNull();
        verify(admins, never()).findById(any());
    }

    @Test
    void withoutAdminRepository_platformPathRejectsAccessTokens() throws Exception {
        filter = new JwtAuthenticationFilter(jwt, users, mock(RoleRepository.class));
        TenantAdminEntity a = admin("super_admin", true);
        String token = jwt.generateAccessToken(a.getId().toString(), a.getEmail(), null, "super_admin");

        assertThat(run("/api/v1/platform/tenants", token)).isNull();
    }
}
