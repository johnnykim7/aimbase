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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * CR-255 BIZ-375: /actuator 아래는 상태 확인과 지표만 로그인 없이 열고, 앱이 만든 주소는 로그인해도 막는다.
 * 거절 코드는 로그인이 없을 때 401 과 403 중 무엇을 주는지(CR-229)에 따라 달라 4xx 와 도구가 돌지 않은 것만 본다.
 */
@SpringJUnitWebConfig(classes = {SecurityConfig.class, SecurityConfigActuatorTest.Beans.class})
class SecurityConfigActuatorTest {

    private static final String LIVE_TOKEN = "live-token";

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
    }

    @Test
    void appPathUnderActuator_isClosed() throws Exception {
        mvc.perform(post("/actuator/tool-test/bash").contentType("application/json").content("{}"))
                .andExpect(status().is4xxClientError())
                .andExpect(content().string(org.hamcrest.Matchers.not("ran")));
        mvc.perform(get("/actuator/tool-test/list")).andExpect(status().is4xxClientError());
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
        @GetMapping({"/actuator/health", "/actuator/health/liveness", "/actuator/info", "/actuator/metrics",
                "/actuator/prometheus", "/actuator/tool-test/list"})
        String actuator() { return "ok"; }

        @PostMapping("/actuator/tool-test/{toolName}")
        String toolTest() { return "ran"; }
    }
}
