package com.platform.service;

import com.platform.domain.PromptTemplateEntity;
import com.platform.domain.PromptTemplateEntityId;
import com.platform.repository.PromptTemplateRepository;
import com.platform.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * CR-036: PromptTemplateService 단위 테스트.
 */
class PromptTemplateServiceTest {

    private PromptTemplateRepository repository;
    private PromptTemplateService service;

    @BeforeEach
    void setUp() {
        repository = mock(PromptTemplateRepository.class);
        service = new PromptTemplateService(repository);
        TenantContext.setTenantId("t1");
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    // ─── getTemplate ───────────────────────────────────────────

    @Nested
    @DisplayName("getTemplate()")
    class GetTemplate {

        @Test
        @DisplayName("DB 조회 성공 → 캐시 저장 → 두 번째 호출 시 캐시 히트")
        void dbHit_thenCacheHit() {
            PromptTemplateEntity entity = createEntity("system.greeting", 1,
                    "orchestration", "Hello {{user}}!");

            when(repository.findActiveByKey("system.greeting"))
                    .thenReturn(Optional.of(entity));

            // 첫 호출 — DB 조회
            String first = service.getTemplate("system.greeting");
            assertThat(first).isEqualTo("Hello {{user}}!");

            // 두 번째 호출 — 캐시 히트, DB 재호출 없어야 함
            String second = service.getTemplate("system.greeting");
            assertThat(second).isEqualTo("Hello {{user}}!");

            verify(repository, times(1)).findActiveByKey("system.greeting");
        }

        @Test
        @DisplayName("DB에 없을 때 resources/prompts/*.txt 파일 폴백")
        void dbMiss_fileFallback() {
            when(repository.findActiveByKey("test.fallback"))
                    .thenReturn(Optional.empty());

            String result = service.getTemplate("test.fallback");
            assertThat(result).isNotNull();
            assertThat(result).contains("file fallback template");
        }

        @Test
        @DisplayName("DB와 파일 모두 없을 때 null 반환")
        void dbMiss_fileMiss_returnsNull() {
            when(repository.findActiveByKey("nonexistent.key.xyz"))
                    .thenReturn(Optional.empty());

            String result = service.getTemplate("nonexistent.key.xyz");
            assertThat(result).isNull();
        }

        @Test
        @DisplayName("CR-182 테넌트 없이 부르면 마스터 DB 에 없는 표를 조회하지 않고 파일을 쓴다")
        void noTenant_skipsDb_usesFile() {
            TenantContext.clear();

            assertThat(service.getTemplate("test.fallback")).contains("file fallback template");
            assertThat(service.getMergedTemplateText("test.fallback", "p1")).isNull();
            verifyNoInteractions(repository);
        }
    }

    // ─── render ────────────────────────────────────────────────

    @Nested
    @DisplayName("render()")
    class Render {

        @Test
        @DisplayName("변수 치환 정상 동작")
        void variableSubstitution() {
            PromptTemplateEntity entity = createEntity("greet", 1,
                    "test", "Hello {{name}}, welcome to {{place}}!");
            when(repository.findActiveByKey("greet"))
                    .thenReturn(Optional.of(entity));

            String result = service.render("greet",
                    Map.of("name", "Alice", "place", "Aimbase"));

            assertThat(result).isEqualTo("Hello Alice, welcome to Aimbase!");
        }

        @Test
        @DisplayName("존재하지 않는 변수는 {{variable}} 그대로 유지")
        void missingVariable_keptAsIs() {
            PromptTemplateEntity entity = createEntity("partial", 1,
                    "test", "Hi {{name}}, your id is {{id}}.");
            when(repository.findActiveByKey("partial"))
                    .thenReturn(Optional.of(entity));

            String result = service.render("partial",
                    Map.of("name", "Bob"));

            assertThat(result).isEqualTo("Hi Bob, your id is {{id}}.");
        }
    }

    // ─── getTemplateOrFallback ─────────────────────────────────

    @Test
    @DisplayName("getTemplateOrFallback: DB 없으면 fallback 반환")
    void getTemplateOrFallback_returnsFallback() {
        when(repository.findActiveByKey("missing.key.abc"))
                .thenReturn(Optional.empty());

        String result = service.getTemplateOrFallback("missing.key.abc",
                "default fallback text");
        assertThat(result).isEqualTo("default fallback text");
    }

    @Test
    @DisplayName("getTemplateOrFallback: DB 있으면 DB 값 반환")
    void getTemplateOrFallback_returnsDbValue() {
        PromptTemplateEntity entity = createEntity("exists", 1,
                "test", "DB template");
        when(repository.findActiveByKey("exists"))
                .thenReturn(Optional.of(entity));

        String result = service.getTemplateOrFallback("exists",
                "should not use this");
        assertThat(result).isEqualTo("DB template");
    }

    // ─── bulkLoad ──────────────────────────────────────────────

    @Test
    @DisplayName("bulkLoad: 카테고리별 필터링 동작")
    void bulkLoad_byCategory() {
        PromptTemplateEntity e1 = createEntity("orch.sys", 1, "orchestration", "sys prompt");
        PromptTemplateEntity e2 = createEntity("orch.user", 1, "orchestration", "user prompt");

        when(repository.findByCategoryAndIsActiveTrue("orchestration"))
                .thenReturn(List.of(e1, e2));

        Map<String, String> result = service.bulkLoad("orchestration");
        assertThat(result).hasSize(2);
        assertThat(result).containsEntry("orch.sys", "sys prompt");
        assertThat(result).containsEntry("orch.user", "user prompt");
    }

    @Test
    @DisplayName("bulkLoad: null 카테고리 시 전체 조회")
    void bulkLoad_allWhenNull() {
        PromptTemplateEntity e1 = createEntity("a.key", 1, "cat1", "t1");
        when(repository.findByIsActiveTrue()).thenReturn(List.of(e1));

        Map<String, String> result = service.bulkLoad(null);
        assertThat(result).hasSize(1);
        verify(repository).findByIsActiveTrue();
        verify(repository, never()).findByCategoryAndIsActiveTrue(any());
    }

    // ─── invalidateCache ───────────────────────────────────────

    @Test
    @DisplayName("invalidateCache: 캐시 무효화 후 DB 재조회")
    void invalidateCache_forcesDbReload() {
        PromptTemplateEntity entity = createEntity("cached.key", 1,
                "test", "original");
        when(repository.findActiveByKey("cached.key"))
                .thenReturn(Optional.of(entity));

        // 첫 호출 → 캐시 저장
        service.getTemplate("cached.key");

        // 캐시 무효화
        service.invalidateCache("cached.key");

        // DB 값 변경 시뮬레이션
        PromptTemplateEntity updated = createEntity("cached.key", 2,
                "test", "updated");
        when(repository.findActiveByKey("cached.key"))
                .thenReturn(Optional.of(updated));

        // 재호출 → DB 재조회
        String result = service.getTemplate("cached.key");
        assertThat(result).isEqualTo("updated");
        verify(repository, times(2)).findActiveByKey("cached.key");
    }

    // ─── renderTemplate (public method) ────────────────────────

    @Nested
    @DisplayName("renderTemplate()")
    class RenderTemplate {

        @Test
        @DisplayName("다중 변수 치환")
        void multipleVariables() {
            String result = service.renderTemplate(
                    "{{a}} + {{b}} = {{c}}",
                    Map.of("a", "1", "b", "2", "c", "3"));
            assertThat(result).isEqualTo("1 + 2 = 3");
        }

        @Test
        @DisplayName("null 템플릿 → null 반환")
        void nullTemplate_returnsNull() {
            String result = service.renderTemplate(null, Map.of("x", "y"));
            assertThat(result).isNull();
        }

        @Test
        @DisplayName("null 변수 맵 → 템플릿 그대로 반환")
        void nullVariables_returnsTemplate() {
            String result = service.renderTemplate("Hello {{name}}", null);
            assertThat(result).isEqualTo("Hello {{name}}");
        }

        @Test
        @DisplayName("빈 변수 맵 → 템플릿 그대로 반환")
        void emptyVariables_returnsTemplate() {
            String result = service.renderTemplate("Hello {{name}}", Map.of());
            assertThat(result).isEqualTo("Hello {{name}}");
        }

        @Test
        @DisplayName("변수 값이 숫자/객체일 때 toString 변환")
        void objectValues_toString() {
            String result = service.renderTemplate(
                    "count: {{n}}, flag: {{f}}",
                    Map.of("n", 42, "f", true));
            assertThat(result).isEqualTo("count: 42, flag: true");
        }

        @Test
        @DisplayName("같은 변수 여러 번 등장")
        void repeatedVariable() {
            String result = service.renderTemplate(
                    "{{x}} and {{x}} again",
                    Map.of("x", "val"));
            assertThat(result).isEqualTo("val and val again");
        }
    }

    @Nested
    @DisplayName("renderTemplate() 조건 구간 (CR-244)")
    class ConditionalSection {

        private static final String HEAD = "이 사진은 창고 재고 이동 지시서 한 장이다. 사람이 펜으로 손으로 쓴 도착 로케이션 글자만 읽어라. "
                + "「도착 로케이션」 손글씨 칸이 있으면 그 칸을 읽는다. 인쇄된 글자(출발 로케이션, 상품, 표의 인쇄된 도착 로케이션)는 읽지 않는다. "
                + "사진이 돌아가 있어도 글자 방향에 맞춰 읽는다. ";
        private static final String TAIL = "JSON 만 출력한다. 설명 · 마크다운 금지. 형식: {\"toLocation\": \"읽은 글자\"}. "
                + "손글씨가 없거나 읽을 수 없으면 {\"toLocation\": null}.";
        private static final String RELOCATION_SHEET = HEAD
                + "{{#pattern}}도착 로케이션 번호는 보통 {{pattern}} 모양이다(A 는 영문자나 숫자 한 글자, 예: {{example}}). "
                + "줄여 쓰기도 하므로 모양에 맞추려고 글자를 고치거나 더하지 말고 쓰인 그대로 옮긴다. "
                + "한 글자만 쓴 칸 앞에 0 을 붙이지 않고, 쓰지 않은 칸은 적지 않는다. {{/pattern}}"
                + "{{#separator}}칸과 칸 사이는 {{separator}} 로 잇는다. {{/separator}}"
                + TAIL;

        private String patternSentence(String pattern, String example) {
            return "도착 로케이션 번호는 보통 " + pattern + " 모양이다(A 는 영문자나 숫자 한 글자, 예: " + example + "). "
                    + "줄여 쓰기도 하므로 모양에 맞추려고 글자를 고치거나 더하지 말고 쓰인 그대로 옮긴다. "
                    + "한 글자만 쓴 칸 앞에 0 을 붙이지 않고, 쓰지 않은 칸은 적지 않는다. ";
        }

        @Test
        @DisplayName("요청서 표 1번: 세 값이 모두 있으면 두 구간 글이 실리고 표시는 남지 않음")
        void allValues_keepsBothSections() {
            String result = service.renderTemplate(RELOCATION_SHEET,
                    Map.of("pattern", "A0-00-00", "example", "A1-01-02", "separator", "-"));
            assertThat(result).isEqualTo(HEAD + patternSentence("A0-00-00", "A1-01-02")
                    + "칸과 칸 사이는 - 로 잇는다. " + TAIL);
        }

        @Test
        @DisplayName("요청서 표 2번: 구분 기호가 없으면 그 구간만 통째로 빠짐")
        void noSeparator_dropsSeparatorSection() {
            String result = service.renderTemplate(RELOCATION_SHEET,
                    Map.of("pattern", "A0000", "example", "A1012"));
            assertThat(result).isEqualTo(HEAD + patternSentence("A0000", "A1012") + TAIL);
        }

        @Test
        @DisplayName("요청서 표 3번: 빈 변수 맵이면 두 구간이 모두 빠짐")
        void emptyVariables_dropsAllSections() {
            assertThat(service.renderTemplate(RELOCATION_SHEET, Map.of())).isEqualTo(HEAD + TAIL);
        }

        @Test
        @DisplayName("변수 맵이 null 이어도 구간은 빠짐")
        void nullVariables_dropsAllSections() {
            assertThat(service.renderTemplate(RELOCATION_SHEET, null)).isEqualTo(HEAD + TAIL);
        }

        @Test
        @DisplayName("요청서 표 4번: 구간이 없는 템플릿은 값 없는 변수까지 지금과 같음")
        void noSection_unchanged() {
            String template = "{{a}} 와 {{missing}} 그리고 {x} {{ b }} {{#}} {{/}}";
            assertThat(service.renderTemplate(template, Map.of("a", "1"))).isEqualTo("1 와 {{missing}} 그리고 {x} {{ b }} {{#}} {{/}}");
            assertThat(service.renderTemplate(template, Map.of())).isEqualTo(template);
        }

        @Test
        @DisplayName("null, 빈 글자, 거짓 값은 없는 값으로 보고 구간을 지움")
        void falsyValues_dropSection() {
            Map<String, Object> vars = new HashMap<>();
            vars.put("n", null);
            vars.put("e", "");
            vars.put("f", false);
            vars.put("t", true);
            vars.put("z", 0);
            String result = service.renderTemplate("[{{#n}}N{{/n}}][{{#e}}E{{/e}}][{{#f}}F{{/f}}][{{#t}}T{{/t}}][{{#z}}Z{{z}}{{/z}}]", vars);
            assertThat(result).isEqualTo("[][][][T][Z0]");
        }

        @Test
        @DisplayName("짝이 맞지 않는 표시는 글자 그대로 둠")
        void unpairedMarkers_keptLiterally() {
            Map<String, Object> vars = Map.of("a", "1", "b", "2");
            assertThat(service.renderTemplate("앞 {{#a}} 뒤 {{a}}", vars)).isEqualTo("앞 {{#a}} 뒤 1");
            assertThat(service.renderTemplate("앞 {{/a}} 뒤", vars)).isEqualTo("앞 {{/a}} 뒤");
            assertThat(service.renderTemplate("{{#a}}가{{/b}}", vars)).isEqualTo("{{#a}}가{{/b}}");
            assertThat(service.renderTemplate("{{#c}} 홀로", Map.of())).isEqualTo("{{#c}} 홀로");
        }

        @Test
        @DisplayName("같은 이름 구간이 여러 번 나오면 각각 처리")
        void repeatedSections_eachHandled() {
            String template = "{{#a}}1:{{a}} {{/a}}{{#b}}B {{/b}}{{#a}}2:{{a}}{{/a}}";
            assertThat(service.renderTemplate(template, Map.of("a", "x"))).isEqualTo("1:x 2:x");
            assertThat(service.renderTemplate(template, Map.of("b", "y"))).isEqualTo("B ");
        }

        @Test
        @DisplayName("줄이 바뀌는 구간도 처리")
        void multilineSection() {
            assertThat(service.renderTemplate("가\n{{#a}}나\n다\n{{/a}}라", Map.of())).isEqualTo("가\n라");
        }

        @Test
        @DisplayName("변수 값에 든 구간 표시 글자는 구간으로 읽지 않음")
        void sectionMarkersInValue_notInterpreted() {
            String result = service.renderTemplate("값: {{v}}", Map.of("v", "{{#x}}숨김{{/x}}"));
            assertThat(result).isEqualTo("값: {{#x}}숨김{{/x}}");
        }
    }

    // ─── PromptTemplateEntity.toMap() ──────────────────────────

    @Nested
    @DisplayName("PromptTemplateEntity")
    class EntityTest {

        @Test
        @DisplayName("toMap() 정상 동작")
        void toMap_containsAllFields() {
            PromptTemplateEntity entity = createEntity("my.key", 3,
                    "orchestration", "template text");
            entity.setName("My Prompt");
            entity.setDescription("A description");
            entity.setLanguage("ko");
            entity.setActive(true);
            entity.setSystem(true);
            entity.setCreatedBy("admin");

            Map<String, Object> map = entity.toMap();

            assertThat(map).containsEntry("key", "my.key");
            assertThat(map).containsEntry("version", 3);
            assertThat(map).containsEntry("category", "orchestration");
            assertThat(map).containsEntry("name", "My Prompt");
            assertThat(map).containsEntry("description", "A description");
            assertThat(map).containsEntry("template", "template text");
            assertThat(map).containsEntry("language", "ko");
            assertThat(map).containsEntry("is_active", true);
            assertThat(map).containsEntry("is_system", true);
            assertThat(map).containsEntry("created_by", "admin");
            assertThat(map).containsKey("created_at");
            assertThat(map).containsKey("updated_at");
        }

        @Test
        @DisplayName("toMap() pk가 null이면 key/version null")
        void toMap_nullPk() {
            PromptTemplateEntity entity = new PromptTemplateEntity();
            entity.setCategory("test");
            entity.setName("test");
            entity.setTemplate("t");

            Map<String, Object> map = entity.toMap();
            assertThat(map.get("key")).isNull();
            assertThat(map.get("version")).isNull();
        }
    }

    // ─── PromptTemplateEntityId equals/hashCode ────────────────

    @Nested
    @DisplayName("PromptTemplateEntityId")
    class EntityIdTest {

        @Test
        @DisplayName("동일 key/version → equals true")
        void sameKeyVersion_equal() {
            PromptTemplateEntityId id1 = new PromptTemplateEntityId("k1", 1);
            PromptTemplateEntityId id2 = new PromptTemplateEntityId("k1", 1);
            assertThat(id1).isEqualTo(id2);
            assertThat(id1.hashCode()).isEqualTo(id2.hashCode());
        }

        @Test
        @DisplayName("다른 key → equals false")
        void differentKey_notEqual() {
            PromptTemplateEntityId id1 = new PromptTemplateEntityId("k1", 1);
            PromptTemplateEntityId id2 = new PromptTemplateEntityId("k2", 1);
            assertThat(id1).isNotEqualTo(id2);
        }

        @Test
        @DisplayName("다른 version → equals false")
        void differentVersion_notEqual() {
            PromptTemplateEntityId id1 = new PromptTemplateEntityId("k1", 1);
            PromptTemplateEntityId id2 = new PromptTemplateEntityId("k1", 2);
            assertThat(id1).isNotEqualTo(id2);
        }

        @Test
        @DisplayName("자기 자신과 equals → true")
        void sameInstance_equal() {
            PromptTemplateEntityId id = new PromptTemplateEntityId("k", 1);
            assertThat(id).isEqualTo(id);
        }

        @Test
        @DisplayName("null과 비교 → false")
        void nullComparison_notEqual() {
            PromptTemplateEntityId id = new PromptTemplateEntityId("k", 1);
            assertThat(id).isNotEqualTo(null);
        }
    }

    // ─── Helper ────────────────────────────────────────────────

    private PromptTemplateEntity createEntity(String key, int version,
                                               String category, String template) {
        PromptTemplateEntity entity = new PromptTemplateEntity();
        entity.setPk(new PromptTemplateEntityId(key, version));
        entity.setCategory(category);
        entity.setName(key);
        entity.setTemplate(template);
        entity.setActive(true);
        return entity;
    }
}
