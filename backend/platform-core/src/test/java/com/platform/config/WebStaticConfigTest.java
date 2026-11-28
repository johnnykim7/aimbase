package com.platform.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

class WebStaticConfigTest {

    private AnnotationConfigWebApplicationContext ctx;
    private MockMvc mvc;

    @Configuration
    @EnableWebMvc
    static class Mvc {
    }

    @BeforeEach
    void setUp() {
        ctx = new AnnotationConfigWebApplicationContext();
        ctx.setServletContext(new MockServletContext());
        ctx.register(Mvc.class, WebStaticConfig.class);
        ctx.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
    }

    @AfterEach
    void tearDown() {
        ctx.close();
    }

    private MvcResult fetch(String path) throws Exception {
        return mvc.perform(get(path)).andReturn();
    }

    @Test
    @DisplayName("IT-09-025 1 위젯_진입_파일은_열_때마다_바뀌었는지_묻는다")
    void entryFilesRevalidateEveryTime() throws Exception {
        for (String f : new String[] {"aimbase-chat.umd.global.js", "aimbase-chat.esm.js", "aimbase-chat.d.ts", "guide.html"}) {
            MvcResult r = fetch("/widget/v1/" + f);
            assertThat(r.getResponse().getStatus()).as(f).isEqualTo(200);
            assertThat(r.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).as(f).isEqualTo("no-cache");
        }
    }

    @Test
    @DisplayName("IT-09-025 2 내용_해시가_이름에_붙은_코드_조각은_1년_캐시한다")
    void hashedChunksAreImmutable() throws Exception {
        File dir = new File("src/main/resources/static/widget/v1");
        String[] hashed = dir.list((d, n) -> n.matches("[^/]+-[A-Z0-9]{8}\\.js"));
        assertThat(hashed).isNotEmpty();
        for (String f : Arrays.copyOf(hashed, Math.min(hashed.length, 5))) {
            MvcResult r = fetch("/widget/v1/" + f);
            assertThat(r.getResponse().getStatus()).as(f).isEqualTo(200);
            assertThat(r.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).as(f)
                    .isEqualTo("max-age=31536000, public, immutable");
            assertThat(r.getResponse().getContentAsByteArray()).as(f).isNotEmpty();
        }
    }

    private static final File STATIC_WIDGET = new File("src/main/resources/static/widget");
    private static final String IMMUTABLE = "max-age=31536000, public, immutable";

    @Test
    @DisplayName("TC-CHT-177 1 버전 폴더의 로더, esm, 조각, 목록은 1년 캐시하고 따라가는 주소는 그대로다")
    void pinnedVersionIsImmutable() throws Exception {
        File dir = new File(STATIC_WIDGET, "v1.0.0");
        String[] hashed = dir.list((d, n) -> n.matches("[^/]+-[A-Z0-9]{8}\\.js"));
        assertThat(hashed).isNotEmpty();
        for (String f : new String[] {"aimbase-chat.umd.global.js", "aimbase-chat.esm.js", "aimbase-chat.d.ts",
                "manifest.json", hashed[0]}) {
            MvcResult r = fetch("/widget/v1.0.0/" + f);
            assertThat(r.getResponse().getStatus()).as(f).isEqualTo(200);
            assertThat(r.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).as(f).isEqualTo(IMMUTABLE);
            assertThat(r.getResponse().getContentAsByteArray()).as(f)
                    .isEqualTo(Files.readAllBytes(new File(dir, f).toPath()));
        }
        assertThat(fetch("/widget/v1/aimbase-chat.umd.global.js").getResponse().getHeader(HttpHeaders.CACHE_CONTROL))
                .isEqualTo("no-cache");
    }

    @Test
    @DisplayName("TC-CHT-177 2 없는 버전과 없는 파일은 404")
    void unknownVersionIsNotFound() throws Exception {
        assertThat(fetch("/widget/v9.9.9/aimbase-chat.umd.global.js").getResponse().getStatus()).isEqualTo(404);
        assertThat(fetch("/widget/v1.0.0/nofile.js").getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("TC-CHT-177 3 버전 폴더마다 목록과 파일이 같고 파일마다 크기와 sha384 가 맞다(올린 뒤 고치지 않음)")
    void everyPinnedFolderMatchesItsManifest() throws Exception {
        File[] folders = STATIC_WIDGET.listFiles(f -> f.isDirectory() && f.getName().matches("v\\d+\\.\\d+\\.\\d+"));
        assertThat(folders).isNotEmpty();
        ObjectMapper json = new ObjectMapper();
        for (File folder : folders) {
            JsonNode manifest = json.readTree(new File(folder, "manifest.json"));
            assertThat("v" + manifest.get("version").asText()).isEqualTo(folder.getName());
            assertThat(manifest.get("created_at").asText()).as(folder.getName()).endsWith("+09:00");
            Set<String> listed = new TreeSet<>();
            for (JsonNode file : manifest.get("files")) {
                String name = file.get("name").asText();
                listed.add(name);
                byte[] body = Files.readAllBytes(new File(folder, name).toPath());
                assertThat(body.length).as(folder.getName() + "/" + name).isEqualTo(file.get("bytes").asInt());
                String sha = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-384").digest(body));
                assertThat(sha).as(folder.getName() + "/" + name).isEqualTo(file.get("sha384").asText());
            }
            Set<String> present = new TreeSet<>(Arrays.asList(folder.list()));
            present.remove("manifest.json");
            assertThat(present).as(folder.getName()).isEqualTo(listed);
        }
    }
}
