package com.platform.runner.claudecli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * CR-237 BIZ-352: 실행기가 CLI 에 넘길 계정 인증 하나. 계정 폴더의 1년 토큰({@value ClaudeAccountToken#FILE_NAME})
 * 또는 Claude API 키({@value #API_KEY_FILE_NAME}) 가운데 하나만 있어야 한다.
 *
 * <p>구독 계정 로그인 없이 API 키만 있는 설치도 1년 토큰 계정과 같은 실행기 길(도구 방식, 서버 도구 통로)로 돌게 하려고
 * 둔다. 두 파일이 함께 있으면 어느 쪽으로 과금되는지 정할 수 없으므로 고르지 않고 거절한다.
 */
public record ClaudeAccountAuth(String envName, String value) {

    public static final String API_KEY_FILE_NAME = "api-key.json";
    public static final String API_KEY_PREFIX = "sk-ant-api";
    public static final String API_KEY_ENV_NAME = "ANTHROPIC_API_KEY";
    public static final String CONFLICT_PREFIX = "cli_account_auth_conflict:";

    /** CLI 공식 인증 값 전부. 고른 하나만 넣고 나머지는 빼야 그 값이 실제로 쓰인다. */
    private static final List<String> AUTH_ENV;

    static {
        List<String> all = new ArrayList<>(ClaudeAccountToken.OVERRIDING_ENV);
        all.add(ClaudeAccountToken.ENV_NAME);
        AUTH_ENV = List.copyOf(all);
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static ClaudeAccountAuth oauth(String token) {
        return new ClaudeAccountAuth(ClaudeAccountToken.ENV_NAME, token);
    }

    public static ClaudeAccountAuth load(String configDir, Clock clock) {
        return load(ClaudeAccountToken.accountDir(configDir), clock);
    }

    /**
     * 두 파일 다 없으면 지금처럼 missing, 1년 토큰만 있으면 그 기한을 본다. 기한이 지난 토큰도 API 키와 함께 있으면 충돌이다.
     * 오류 메시지에 값을 싣지 않는다.
     */
    public static ClaudeAccountAuth load(Path accountDir, Clock clock) {
        String apiKey = readApiKey(accountDir);
        if (apiKey == null) {
            return oauth(ClaudeAccountToken.load(accountDir, clock).token());
        }
        if (ClaudeAccountToken.read(accountDir) != null) {
            throw new ClaudeCliException(CONFLICT_PREFIX + accountDir);
        }
        return new ClaudeAccountAuth(API_KEY_ENV_NAME, apiKey);
    }

    /** 파일이 없거나 모양이 틀리면 null. */
    static String readApiKey(Path accountDir) {
        JsonNode node;
        try {
            node = MAPPER.readTree(Files.readString(accountDir.resolve(API_KEY_FILE_NAME)));
        } catch (IOException e) {
            return null;
        }
        JsonNode v = node == null ? null : node.get("api_key");
        String key = v != null && v.isTextual() ? v.asText() : null;
        return looksLikeApiKey(key) ? key : null;
    }

    public static boolean looksLikeApiKey(String key) {
        return key != null && key.startsWith(API_KEY_PREFIX) && key.length() > API_KEY_PREFIX.length()
                && key.chars().noneMatch(Character::isWhitespace);
    }

    /** CLI 환경에서 인증 값을 모두 빼고 고른 하나만 넣는다. */
    public void applyTo(Map<String, String> env) {
        AUTH_ENV.forEach(env::remove);
        env.put(envName, value);
    }

    @Override
    public String toString() {
        return "ClaudeAccountAuth[" + envName + "]";
    }
}
