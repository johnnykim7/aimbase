package com.platform.session;

import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.UnifiedMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 응답 캐시 열쇠는 모델에 가는 입력 전부로 만든다(CR-208, BIZ-307).
 */
class ResponseCacheKeyTest {

    private static final String QUESTION = "임대차 계약 해지 사유를 알려 주세요";

    @Test
    void 입력이_같으면_열쇠가_같다() {
        ResponseCacheKey a = ResponseCacheKey.of(scope("src-a", null), question(QUESTION));
        ResponseCacheKey b = ResponseCacheKey.of(scope("src-a", null), question(QUESTION));

        assertThat(a).isEqualTo(b);
    }

    @Test
    void 자료가_다르면_열쇠와_범위_열쇠가_다르다() {
        ResponseCacheKey a = ResponseCacheKey.of(scope("src-a", null), question(QUESTION));
        ResponseCacheKey b = ResponseCacheKey.of(scope("src-b", null), question(QUESTION));

        assertThat(b.cacheKey()).isNotEqualTo(a.cacheKey());
        assertThat(b.scopeKey()).isNotEqualTo(a.scopeKey());
    }

    @Test
    void 자료_검색_결과가_붙은_메시지가_다르면_열쇠가_다르다() {
        List<UnifiedMessage> withA = List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM, "참고 자료: 사무소 A 의 판례"),
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, QUESTION));
        List<UnifiedMessage> withB = List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM, "참고 자료: 사무소 B 의 판례"),
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, QUESTION));

        assertThat(ResponseCacheKey.of(scope(null, null), withB).cacheKey())
                .isNotEqualTo(ResponseCacheKey.of(scope(null, null), withA).cacheKey());
    }

    @Test
    void 앞선_대화가_다르면_열쇠가_다르다() {
        List<UnifiedMessage> first = List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "갑 사건입니다"),
                UnifiedMessage.ofText(UnifiedMessage.Role.ASSISTANT, "네"),
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, QUESTION));
        List<UnifiedMessage> second = List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "을 사건입니다"),
                UnifiedMessage.ofText(UnifiedMessage.Role.ASSISTANT, "네"),
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, QUESTION));

        assertThat(ResponseCacheKey.of(scope("src-a", null), second).cacheKey())
                .isNotEqualTo(ResponseCacheKey.of(scope("src-a", null), first).cacheKey());
    }

    @Test
    void 붙인_그림이_다르면_열쇠가_다르고_비슷한_질문_찾기를_하지_않는다() {
        ResponseCacheKey a = ResponseCacheKey.of(scope("src-a", null), withImage("AAAA"));
        ResponseCacheKey b = ResponseCacheKey.of(scope("src-a", null), withImage("BBBB"));

        assertThat(b.cacheKey()).isNotEqualTo(a.cacheKey());
        assertThat(a.semanticAllowed()).isFalse();
    }

    @Test
    void 모델_설정이나_연결이_다르면_열쇠가_다르다() {
        ResponseCacheKey base = ResponseCacheKey.of(scope("src-a", null), question(QUESTION));
        ResponseCacheKey otherConfig = ResponseCacheKey.of(new ResponseCacheKey.Scope("tenant", "conn", "model", "src-a",
                ModelConfig.defaults().withThinkingOverride(true), false, null, null, null, null, false, false, null, null),
                question(QUESTION));
        ResponseCacheKey otherConnection = ResponseCacheKey.of(new ResponseCacheKey.Scope("tenant", "conn-2", "model", "src-a",
                ModelConfig.defaults(), false, null, null, null, null, false, false, null, null), question(QUESTION));

        assertThat(otherConfig.cacheKey()).isNotEqualTo(base.cacheKey());
        assertThat(otherConnection.cacheKey()).isNotEqualTo(base.cacheKey());
    }

    @Test
    void 작업_폴더가_다르면_열쇠가_다르다() {
        ResponseCacheKey a = ResponseCacheKey.of(scope("src-a", "/work/a"), question(QUESTION));
        ResponseCacheKey b = ResponseCacheKey.of(scope("src-a", "/work/b"), question(QUESTION));

        assertThat(b.cacheKey()).isNotEqualTo(a.cacheKey());
    }

    @Test
    void 질문만_다르면_범위_열쇠는_같고_열쇠는_다르다() {
        ResponseCacheKey a = ResponseCacheKey.of(scope("src-a", null), question(QUESTION));
        ResponseCacheKey b = ResponseCacheKey.of(scope("src-a", null), question("보증금 반환 시기를 알려 주세요"));

        assertThat(b.scopeKey()).isEqualTo(a.scopeKey());
        assertThat(b.cacheKey()).isNotEqualTo(a.cacheKey());
        assertThat(a.semanticAllowed()).isTrue();
    }

    private static ResponseCacheKey.Scope scope(String ragSourceId, String workingDirectory) {
        return new ResponseCacheKey.Scope("tenant", "conn", "model", ragSourceId, ModelConfig.defaults(),
                false, null, null, null, null, false, false, workingDirectory, null);
    }

    private static List<UnifiedMessage> question(String text) {
        return List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, text));
    }

    private static List<UnifiedMessage> withImage(String data) {
        return List.of(UnifiedMessage.ofUserContent(List.of(
                new ContentBlock.Image("image/png", data, null), new ContentBlock.Text(QUESTION))));
    }
}
