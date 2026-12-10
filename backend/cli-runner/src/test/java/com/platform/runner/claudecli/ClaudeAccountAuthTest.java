package com.platform.runner.claudecli;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CR-237 BIZ-352: 계정 폴더의 1년 토큰과 API 키 가운데 하나를 고른다. */
class ClaudeAccountAuthTest {

    static final String API_KEY = "sk-ant-api03-unit-test-value";
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-11-16T00:00:00Z"), ZoneId.of("Asia/Seoul"));

    @TempDir Path dir;

    static void writeApiKey(Path dir, String key) throws IOException {
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ClaudeAccountAuth.API_KEY_FILE_NAME), """
                {"api_key": "%s", "issued_at": "2026-12-10T19:40:00+09:00"}
                """.formatted(key));
    }

    @Test
    @DisplayName("TC-TOK-028 토큰만 있으면 CLAUDE_CODE_OAUTH_TOKEN, API 키만 있으면 ANTHROPIC_API_KEY")
    void picks_token_or_api_key() throws IOException {
        Path tokenDir = dir.resolve("work01");
        ClaudeAccountTokenTest.writeToken(tokenDir, ClaudeAccountTokenTest.TOKEN, "2027-11-16T06:30:00+09:00");
        assertThat(ClaudeAccountAuth.load(tokenDir, NOW))
                .isEqualTo(new ClaudeAccountAuth("CLAUDE_CODE_OAUTH_TOKEN", ClaudeAccountTokenTest.TOKEN));

        Path keyDir = dir.resolve("api");
        writeApiKey(keyDir, API_KEY);
        assertThat(ClaudeAccountAuth.load(keyDir, NOW))
                .isEqualTo(new ClaudeAccountAuth("ANTHROPIC_API_KEY", API_KEY));
    }

    @Test
    @DisplayName("TC-TOK-028 둘 다 있으면 conflict, 기한 지난 토큰과 API 키도 conflict")
    void both_files_conflict() throws IOException {
        writeApiKey(dir, API_KEY);
        ClaudeAccountTokenTest.writeToken(dir, ClaudeAccountTokenTest.TOKEN, "2027-11-16T06:30:00+09:00");
        assertThatThrownBy(() -> ClaudeAccountAuth.load(dir, NOW))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessage(ClaudeAccountAuth.CONFLICT_PREFIX + dir);

        ClaudeAccountTokenTest.writeToken(dir, ClaudeAccountTokenTest.TOKEN, "2026-11-16T08:00:00+09:00");
        assertThatThrownBy(() -> ClaudeAccountAuth.load(dir, NOW))
                .hasMessage(ClaudeAccountAuth.CONFLICT_PREFIX + dir);
    }

    @Test
    @DisplayName("TC-TOK-028 둘 다 없거나 API 키 모양이 틀리면 missing")
    void none_or_malformed_api_key_is_missing() throws IOException {
        String missing = ClaudeAccountToken.MISSING_PREFIX + dir;
        assertThatThrownBy(() -> ClaudeAccountAuth.load(dir, NOW)).hasMessage(missing);

        writeApiKey(dir, ClaudeAccountTokenTest.TOKEN);
        assertThatThrownBy(() -> ClaudeAccountAuth.load(dir, NOW)).hasMessage(missing);

        writeApiKey(dir, "sk-ant-api03 with space");
        assertThatThrownBy(() -> ClaudeAccountAuth.load(dir, NOW)).hasMessage(missing);

        Files.writeString(dir.resolve(ClaudeAccountAuth.API_KEY_FILE_NAME), "{not json");
        assertThatThrownBy(() -> ClaudeAccountAuth.load(dir, NOW)).hasMessage(missing);

        Files.writeString(dir.resolve(ClaudeAccountAuth.API_KEY_FILE_NAME), "{\"api_key\": 7}");
        assertThatThrownBy(() -> ClaudeAccountAuth.load(dir, NOW)).hasMessage(missing);
    }

    @Test
    @DisplayName("TC-TOK-028 API 키 모양이 틀리면 1년 토큰으로 간다")
    void malformed_api_key_falls_back_to_token() throws IOException {
        writeApiKey(dir, "not-a-key");
        ClaudeAccountTokenTest.writeToken(dir, ClaudeAccountTokenTest.TOKEN, "2027-11-16T06:30:00+09:00");
        assertThat(ClaudeAccountAuth.load(dir, NOW).envName()).isEqualTo("CLAUDE_CODE_OAUTH_TOKEN");
    }

    @Test
    @DisplayName("TC-TOK-029 고른 하나만 넣고 다른 인증 값 다섯은 뺀다. 문자열 표현에 값이 없다")
    void apply_keeps_only_chosen_auth() {
        Map<String, String> env = new HashMap<>(Map.of(
                "CLAUDE_CODE_OAUTH_TOKEN", "t", "ANTHROPIC_AUTH_TOKEN", "a", "ANTHROPIC_API_KEY", "old",
                "CLAUDE_CODE_USE_BEDROCK", "1", "CLAUDE_CODE_USE_VERTEX", "1", "CLAUDE_CODE_USE_FOUNDRY", "1",
                "PATH", "/bin"));

        ClaudeAccountAuth auth = new ClaudeAccountAuth("ANTHROPIC_API_KEY", API_KEY);
        auth.applyTo(env);

        assertThat(env).containsOnly(Map.entry("PATH", "/bin"), Map.entry("ANTHROPIC_API_KEY", API_KEY));
        assertThat(auth.toString()).doesNotContain(API_KEY);
    }
}
