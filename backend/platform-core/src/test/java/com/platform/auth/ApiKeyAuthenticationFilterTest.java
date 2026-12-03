package com.platform.auth;

import com.platform.domain.master.ApiKeyEntity;
import com.platform.repository.RoleRepository;
import com.platform.repository.UserRepository;
import com.platform.repository.master.ApiKeyRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.domain.master.TenantEntity;
import com.platform.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * CR-154: API 키를 X-API-Key 와 Authorization: ApiKey 두 머리글로 받는다.
 */
class ApiKeyAuthenticationFilterTest {

    private static final String RAW_KEY = "plat-cr154-test-key";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final ApiKeyRepository apiKeyRepository = mock(ApiKeyRepository.class);
    private final TenantRepository tenantRepository = mock(TenantRepository.class);
    private final FilterChain chain = mock(FilterChain.class);

    private ApiKeyAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new ApiKeyAuthenticationFilter(userRepository, roleRepository, apiKeyRepository, tenantRepository);
        TenantEntity active = new TenantEntity();
        active.setId("tenant-a");
        active.setStatus("active");
        when(tenantRepository.findById("tenant-a")).thenReturn(Optional.of(active));
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private void stubTenantKey() throws Exception {
        ApiKeyEntity key = new ApiKeyEntity();
        key.setId("key-1");
        key.setTenantId("tenant-a");
        key.setActive(true);
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(RAW_KEY.getBytes(StandardCharsets.UTF_8));
        when(apiKeyRepository.findByKeyHashAndIsActiveTrue(HexFormat.of().formatHex(hash)))
                .thenReturn(Optional.of(key));
    }

    private void runWith(String header, String value) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp");
        request.addHeader(header, value);
        filter.doFilterInternal(request, new MockHttpServletResponse(), chain);
        verify(chain).doFilter(any(), any());
    }

    @Test
    @DisplayName("IT-01-010 1 Authorization_ApiKey_머리글의_키로_그_테넌트로_인증한다")
    void authenticates_withAuthorizationApiKey() throws Exception {
        stubTenantKey();

        runWith("Authorization", "ApiKey " + RAW_KEY);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(TenantContext.getTenantId()).isEqualTo("tenant-a");
    }

    @Test
    @DisplayName("IT-01-010 2 스킴_이름은_대소문자를_가리지_않는다")
    void authenticates_withLowercaseScheme() throws Exception {
        stubTenantKey();

        runWith("Authorization", "apikey " + RAW_KEY);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(TenantContext.getTenantId()).isEqualTo("tenant-a");
    }

    @Test
    @DisplayName("IT-01-010 3 Bearer_값은_API_키로_보지_않는다")
    void ignores_bearerAuthorization() throws Exception {
        runWith("Authorization", "Bearer " + RAW_KEY);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(apiKeyRepository, userRepository);
    }

    @Test
    @DisplayName("IT-01-010 4 X_API_Key_머리글도_그대로_인증한다")
    void authenticates_withXApiKey() throws Exception {
        stubTenantKey();

        runWith("X-API-Key", RAW_KEY);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(TenantContext.getTenantId()).isEqualTo("tenant-a");
    }

    @Test
    @DisplayName("TC-AK-017 다음_단계에서_난_예외는_그대로_올라가고_요청은_한_번만_흐른다")
    void downstreamException_propagatesOnce() throws Exception {
        stubTenantKey();
        doThrow(new IllegalStateException("controller failed")).when(chain).doFilter(any(), any());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/agents/register");
        request.addHeader("X-API-Key", RAW_KEY);

        assertThatThrownBy(() -> filter.doFilterInternal(request, new MockHttpServletResponse(), chain))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("controller failed");
        verify(chain, times(1)).doFilter(any(), any());
    }

    @Test
    @DisplayName("TC-AK-018 테넌트가_없는_요청에서_모르는_키는_users_를_찾지_않는다")
    void unknownKey_withoutTenant_skipsUserLookup() throws Exception {
        runWith("X-API-Key", "plat-unknown");

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("TC-AK-019 테넌트가_정해진_요청에서_모르는_키는_users_키로_찾는다")
    void unknownKey_withTenant_looksUpUsers() throws Exception {
        TenantContext.setTenantId("tenant-a");

        runWith("X-API-Key", "plat-unknown");

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(userRepository).findByApiKeyHash(anyString());
    }
}
