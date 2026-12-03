package com.platform.agent.runner;

import com.platform.agent.runner.dto.RunnerChatRequest;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.LLMResponse;
import com.platform.runner.claudecli.ClaudeAccountToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** CR-217 TC-RUN-217-001: 소비앱 공용 실행기의 회사 계정 폴더. */
@DisplayName("실행기 회사 계정 폴더 (CR-217, BIZ-322)")
class RunnerCompanyAccountTest {

    private static final String KEY = "secret-test-key";
    private static final String TOKEN = "sk-ant-oat01-" + "b".repeat(40);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-04T00:00:00Z"), ZoneOffset.UTC);

    @TempDir Path tmp;

    private RunnerProperties props;
    private RunnerService service;
    private CompanyAccounts companies;
    private RunnerController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        props = new RunnerProperties();
        props.setApiKey(KEY);
        props.setCompanyClaudeBase(tmp.resolve("company/claude").toString());
        props.setCompanyCodexBase(tmp.resolve("company/codex").toString());
        service = mock(RunnerService.class);
        companies = new CompanyAccounts(props);
        RunnerAccountTokenService tokens = new RunnerAccountTokenService(props, (dir, token) -> true, CLOCK);
        controller = new RunnerController(service, props, tokens, companies,
                new RunnerCodexLoginService(props, companies, CLOCK));
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private static RunnerChatRequest companyRequest(String account, String configDir, String token) {
        RunnerChatRequest req = new RunnerChatRequest();
        req.setRunId(account + ":s1");
        req.setMessages(List.of(Map.of("role", "user", "content", "hi")));
        req.setCompanyAccount(account);
        req.setConfigDir(configDir);
        req.setMcpTenantToken(token);
        return req;
    }

    @Test
    @DisplayName("회사 폴더는 기준 아래 회사 ID 이름이고 700 으로 만든다")
    void creates_folder_700() throws Exception {
        Path dir = companies.claudeDir("acme_co");

        assertThat(dir).isEqualTo(tmp.resolve("company/claude/acme_co").toAbsolutePath().normalize());
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(dir))).isEqualTo("rwx------");
        assertThat(companies.codexDir("acme_co")).isEqualTo(tmp.resolve("company/codex/acme_co").toAbsolutePath().normalize());
    }

    @Test
    @DisplayName("형식 밖 이름은 400 company_account_invalid 이고 폴더를 만들지 않는다")
    void rejects_bad_names() {
        for (String bad : List.of("../x", "Acme", "ab", "a-b-c", "acme/../../etc", "")) {
            assertThatThrownBy(() -> companies.claudeDir(bad))
                    .isInstanceOf(RunnerAccountTokenService.TokenRejected.class)
                    .hasMessage(CompanyAccounts.ERR_INVALID);
        }
        assertThat(Files.exists(tmp.resolve("company/claude"))).isFalse();
    }

    @Test
    @DisplayName("대화 요청: 회사 폴더와 도구 토큰이 일꾼에 간다. config_dir 와 함께 오거나 토큰이 없으면 400")
    void chat_uses_company_folder_and_token() {
        LLMResponse resp = new LLMResponse("acme_co:s1", "m", List.of(new ContentBlock.Text("ok")), List.of(),
                null, null, 0L, 0.0);
        when(service.chat(any(LLMRequest.class), any(), any(), any(), any(), anyBoolean(), any(), any(), any()))
                .thenReturn(resp);

        controller.chat(KEY, companyRequest("acme_co", null, "tok"));

        verify(service).chat(any(LLMRequest.class), any(), eq(tmp.resolve("company/claude/acme_co").toAbsolutePath()
                .normalize().toString()), any(), any(), anyBoolean(), any(), any(), eq("tok"));
        assertThatThrownBy(() -> controller.chat(KEY, companyRequest("acme_co", "/home/appuser/.claude-accounts/x", "tok")))
                .hasMessage(CompanyAccounts.ERR_WITH_CONFIG_DIR);
        assertThatThrownBy(() -> controller.chat(KEY, companyRequest("acme_co", null, null)))
                .hasMessage(CompanyAccounts.ERR_TOKEN_REQUIRED);
    }

    @Test
    @DisplayName("회사 요청이 아니면 연결 폴더 그대로이고 도구 토큰을 싣지 않는다")
    void own_route_unchanged() {
        LLMResponse resp = new LLMResponse("r", "m", List.of(new ContentBlock.Text("ok")), List.of(),
                null, null, 0L, 0.0);
        when(service.chat(any(LLMRequest.class), any(), any(), any(), any(), anyBoolean(), any(), any(), any()))
                .thenReturn(resp);
        RunnerChatRequest req = companyRequest("acme_co", "/home/appuser/.claude-accounts/bp", "tok");
        req.setCompanyAccount(null);

        controller.chat(KEY, req);

        verify(service).chat(any(LLMRequest.class), any(), eq("/home/appuser/.claude-accounts/bp"), any(), any(),
                anyBoolean(), any(), any(), isNull());
    }

    @Test
    @DisplayName("platform 관리 실행기에서도 회사 폴더 토큰 넣기는 받는다")
    void company_token_ignores_platform_management() throws Exception {
        props.setTokenManagedBy("platform");
        String body = "{\"company_account\":\"acme_co\",\"token\":\"" + TOKEN + "\",\"by\":\"tenant\"}";

        mvc.perform(put("/v1/account-token").header(RunnerController.RUNNER_API_KEY_HEADER, KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.present").value(true))
                .andExpect(jsonPath("$.managed_by").value("tenant"));
        assertThat(ClaudeAccountToken.load(tmp.resolve("company/claude/acme_co"), CLOCK).token()).isEqualTo(TOKEN);
        mvc.perform(get("/v1/account-token").param("company_account", "acme_co")
                        .header(RunnerController.RUNNER_API_KEY_HEADER, KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.present").value(true));

        String other = "{\"config_dir\":\"" + tmp.resolve("own") + "\",\"token\":\"" + TOKEN + "\",\"by\":\"tenant\"}";
        mvc.perform(put("/v1/account-token").header(RunnerController.RUNNER_API_KEY_HEADER, KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(other))
                .andExpect(status().isConflict());
        String both = "{\"company_account\":\"acme_co\",\"config_dir\":\"/x\",\"token\":\"" + TOKEN + "\"}";
        mvc.perform(put("/v1/account-token").header(RunnerController.RUNNER_API_KEY_HEADER, KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(both))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(CompanyAccounts.ERR_WITH_CONFIG_DIR));
    }

    @Test
    @DisplayName("회사 폴더 지우기: 일꾼을 닫고 Claude, Codex 폴더를 지운다. 없으면 그대로 204")
    void delete_company_folders() throws Exception {
        Path claude = companies.claudeDir("acme_co");
        Files.writeString(claude.resolve("x.json"), "{}");
        companies.codexDir("acme_co");
        Path other = companies.claudeDir("beta_co");

        mvc.perform(delete("/v1/company-accounts/acme_co").header(RunnerController.RUNNER_API_KEY_HEADER, KEY))
                .andExpect(status().isNoContent());

        verify(service).cancelByPrefix("acme_co:");
        assertThat(Files.exists(claude)).isFalse();
        assertThat(Files.exists(tmp.resolve("company/codex/acme_co"))).isFalse();
        assertThat(Files.exists(other)).isTrue();
        mvc.perform(delete("/v1/company-accounts/acme_co").header(RunnerController.RUNNER_API_KEY_HEADER, KEY))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/v1/company-accounts/Bad-Name").header(RunnerController.RUNNER_API_KEY_HEADER, KEY))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/v1/company-accounts/acme_co"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Codex 로그인 창구는 실행기 키가 있어야 한다")
    void codex_login_requires_key() throws Exception {
        mvc.perform(post("/v1/codex-login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/v1/codex-login/none").header(RunnerController.RUNNER_API_KEY_HEADER, KEY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value(RunnerCodexLoginService.ERR_NOT_FOUND));
    }
}
