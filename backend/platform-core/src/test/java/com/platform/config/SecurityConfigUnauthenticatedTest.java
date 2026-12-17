package com.platform.config;

import com.platform.auth.JwtProvider;
import com.platform.repository.RoleRepository;
import com.platform.repository.UserRepository;
import com.platform.repository.master.ApiKeyRepository;
import com.platform.repository.master.TenantAdminRepository;
import com.platform.repository.master.TenantRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 관리 화면은 401 을 받아야 로그인 화면으로 보낸다. 로그인이 없거나 끝난 요청은 401,
 * 로그인은 됐지만 권한이 모자란 요청은 403 으로 갈라져야 한다.
 */
@SpringJUnitWebConfig(classes = {SecurityConfig.class, SecurityConfigUnauthenticatedTest.Beans.class})
class SecurityConfigUnauthenticatedTest {

    private static final String LIVE_TOKEN = "live-token";
    private static final String DEAD_TOKEN = "dead-token";

    @Autowired WebApplicationContext context;
    @Autowired JwtProvider jwtProvider;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class))
                .build();
        Claims userClaims = Jwts.claims().subject("u1").add("type", "access").add("role", "USER").build();
        when(jwtProvider.validateToken(LIVE_TOKEN)).thenReturn(true);
        when(jwtProvider.extractClaims(LIVE_TOKEN)).thenReturn(userClaims);
        when(jwtProvider.validateToken(DEAD_TOKEN)).thenReturn(false);
    }

    @Test
    void noToken_isUnauthorized() throws Exception {
        mvc.perform(get("/api/v1/connections")).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredToken_isUnauthorized() throws Exception {
        mvc.perform(get("/api/v1/connections").header("Authorization", "Bearer " + DEAD_TOKEN))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void garbageQueryToken_isUnauthorized() throws Exception {
        mvc.perform(get("/api/v1/connections").param("access_token", DEAD_TOKEN))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loggedInWithoutRole_isForbidden() throws Exception {
        mvc.perform(get("/api/v1/platform/tenants").header("Authorization", "Bearer " + LIVE_TOKEN))
                .andExpect(status().isForbidden());
    }

    /** CR-255 BIZ-375: 키 없이 도구를 실행하던 주소가 다시 열리지 않는다. */
    @Test
    void appPathUnderActuator_isClosed() throws Exception {
        mvc.perform(post("/actuator/tool-test/bash").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/tool-test/list")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/tool-test/list").header("Authorization", "Bearer " + LIVE_TOKEN))
                .andExpect(status().isForbidden());
    }

    @Test
    void healthAndMetrics_stayOpen() throws Exception {
        for (String path : new String[]{"/actuator/health", "/actuator/health/liveness", "/actuator/info",
                "/actuator/metrics", "/actuator/prometheus"}) {
            mvc.perform(get(path)).andExpect(status().isOk());
        }
    }

    @Configuration
    @EnableWebMvc
    static class Beans {
        @Bean JwtProvider jwtProvider() { return mock(JwtProvider.class); }
        @Bean UserRepository userRepository() { return mock(UserRepository.class); }
        @Bean RoleRepository roleRepository() { return mock(RoleRepository.class); }
        @Bean ApiKeyRepository apiKeyRepository() { return mock(ApiKeyRepository.class); }
        @Bean PlatformSettingsService platformSettingsService() { return mock(PlatformSettingsService.class); }
        @Bean TenantRepository tenantRepository() { return mock(TenantRepository.class); }
        @Bean TenantAdminRepository tenantAdminRepository() { return mock(TenantAdminRepository.class); }
        @Bean CorsConfigurationSource corsConfigurationSource() { return new UrlBasedCorsConfigurationSource(); }
        @Bean Probe probe() { return new Probe(); }
    }

    @RestController
    static class Probe {
        @GetMapping({"/api/v1/connections", "/api/v1/platform/tenants"})
        String ok() { return "ok"; }

        @GetMapping({"/actuator/health", "/actuator/health/liveness", "/actuator/info", "/actuator/metrics",
                "/actuator/prometheus", "/actuator/tool-test/list"})
        String actuator() { return "ok"; }

        @PostMapping("/actuator/tool-test/{toolName}")
        String toolTest() { return "ran"; }
    }
}
