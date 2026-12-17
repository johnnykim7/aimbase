package com.platform.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.attachment.PdfVisionResolver;
import com.platform.llm.model.ToolCall;
import com.platform.mcp.server.McpExposurePolicy;
import com.platform.monitoring.PlatformMetrics;
import com.platform.orchestrator.approval.ToolApprovalGate;
import com.platform.rag.MCPRagClient;
import com.platform.tenant.TenantContext;
import com.platform.tool.ApprovalState;
import com.platform.tool.McpExposureLevel;
import com.platform.tool.PermissionLevel;
import com.platform.tool.ToolContext;
import com.platform.tool.ToolExecutor;
import com.platform.tool.ToolRegistry;
import com.platform.tool.ToolResult;
import com.platform.tool.builtin.LSPTool;
import com.platform.tool.builtin.NotebookEditTool;
import com.platform.tool.builtin.ParseDocumentTool;
import com.platform.tool.builtin.TempCleanupTool;
import com.platform.tool.lsp.LSPClientManager;
import com.platform.tool.nativetool.SafeEditTool;
import com.platform.tool.workspace.WorkspaceAccessException;
import com.platform.tool.workspace.WorkspacePolicyEngine;
import com.platform.tool.workspace.WorkspaceResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** CR-255 BIZ-376, BIZ-377: 서버에 실린 파일 도구가 다른 회사 폴더를 열지 않고, 셸은 실리지 않는다. */
class TenantFileToolsTest {

    private static final String SECRET = "secret_key: 다른 회사 값";

    /** parse_document 는 실행 전 입력 검사에서, 나머지는 경로를 풀 때 거절한다. 다른 이유로 실패한 것과 가린다. */
    private static final String REFUSED = "작업 폴더 밖|outside workspace whitelist";

    @TempDir
    Path base;

    private final SdkToolBeanConfig config = new SdkToolBeanConfig();
    private Path mine;
    private Path theirFile;
    private WorkspaceResolver resolver;
    private Map<String, ToolExecutor> tools;
    private ToolRegistry registry;

    @BeforeEach
    void setUp() throws Exception {
        base = base.toRealPath();
        mine = Files.createDirectories(base.resolve("tenant_a/general"));
        theirFile = Files.createDirectories(base.resolve("tenant_b/general")).resolve("secret.yml");
        Files.writeString(theirFile, SECRET);

        WorkspaceProperties props = new WorkspaceProperties();
        props.setBase(base.toString());
        props.setWhitelistRoots(List.of(base.toString()));
        resolver = config.workspaceResolver(props);
        WorkspacePolicyEngine policy = config.workspacePolicyEngine(resolver, props);
        SafeEditTool safeEdit = config.safeEditTool(resolver, policy);

        tools = new LinkedHashMap<>();
        for (ToolExecutor tool : List.of(
                config.fileReadTool(resolver, policy), config.fileWriteTool(resolver, policy),
                config.downloadFileTool(resolver, policy), config.globTool(resolver), config.grepTool(resolver),
                safeEdit, config.patchApplyTool(safeEdit), config.pathInfoTool(resolver),
                config.structuredSearchTool(resolver), config.documentSectionReadTool(resolver),
                config.workspaceSnapshotTool(resolver), config.zipExtractTool(resolver),
                new TempCleanupTool(resolver), new NotebookEditTool(resolver),
                new LSPTool(mock(LSPClientManager.class), resolver),
                new ParseDocumentTool(mock(MCPRagClient.class), props, mock(PdfVisionResolver.class)))) {
            tools.put(tool.getDefinition().name(), tool);
        }
        McpExposurePolicy exposure = mock(McpExposurePolicy.class);
        when(exposure.resolve(any())).thenReturn(McpExposureLevel.CLI);
        ToolApprovalGate approvals = mock(ToolApprovalGate.class);
        when(approvals.check(any(), any(), any(), any())).thenReturn(ToolApprovalGate.Verdict.go());
        registry = new ToolRegistry(List.copyOf(tools.values()), mock(PlatformMetrics.class), exposure, approvals);
        Method register = ToolRegistry.class.getDeclaredMethod("registerBuiltins");
        register.setAccessible(true);
        register.invoke(registry);
        TenantContext.setTenantId("tenant_a");
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    /** 대화와 워크플로우 단계가 넘기는 문맥. 작업 폴더를 주지 않으면 테넌트의 general 폴더다. */
    private static ToolContext context(String tenant, Path workspace) {
        return new ToolContext(tenant, null, null, null, null, null, null, null, null,
                PermissionLevel.FULL, ApprovalState.NOT_REQUIRED,
                workspace == null ? null : workspace.toString(), false, 0, null);
    }

    @Test
    @DisplayName("TC-TWS-006 문맥에 테넌트가 없으면 요청의 테넌트, 그것도 없으면 default 폴더")
    void context_without_tenant_uses_the_request_tenant() {
        ToolContext empty = ToolContext.minimal(null, null);
        assertThat(resolver.getWorkspaceRoot(empty)).isEqualTo(mine);
        assertThatThrownBy(() -> resolver.resolve(empty, theirFile.toString()))
                .isInstanceOf(WorkspaceAccessException.class);

        TenantContext.clear();
        assertThat(resolver.getWorkspaceRoot(empty)).isEqualTo(base.resolve("default/general"));
        assertThatThrownBy(() -> resolver.resolve(empty, mine.toString())).isInstanceOf(WorkspaceAccessException.class);
    }

    @Test
    @DisplayName("TC-TWS-007 어느 파일 도구로도 다른 회사 파일을 읽거나 고치지 못한다")
    void no_file_tool_opens_another_tenant() throws IOException {
        String file = theirFile.toString();
        String folder = theirFile.getParent().toString();
        Path theirZipFolder = Files.createDirectories(theirFile.resolveSibling("aimbase-zip-1"));
        Map<String, List<Map<String, Object>>> calls = new LinkedHashMap<>();
        calls.put("builtin_file_read", List.of(Map.of("file_path", file),
                Map.of("file_path", "../../tenant_b/general/secret.yml")));
        calls.put("file_write", List.of(Map.of("file_path", folder + "/new.txt", "content", "x"),
                Map.of("file_path", file, "content", "x", "overwrite", true)));
        calls.put("download_file", List.of(Map.of("url", "http://127.0.0.1:1/a", "file_path", folder + "/a")));
        calls.put("builtin_glob", List.of(Map.of("pattern", "*", "path", folder), Map.of("pattern", folder + "/*.yml")));
        calls.put("builtin_grep", List.of(Map.of("pattern", "secret_key", "path", folder, "output_mode", "content")));
        calls.put("builtin_safe_edit", List.of(Map.of("file_path", file, "old_string", "secret_key", "new_string", "x")));
        calls.put("builtin_path_info", List.of(Map.of("path", file)));
        calls.put("builtin_structured_search",
                List.of(Map.of("query", "secret_key", "search_type", "config_key", "path", folder)));
        calls.put("builtin_document_section_read", List.of(Map.of("file_path", file, "line_range", "1-5")));
        calls.put("zip_extract", List.of(Map.of("zip_path", file)));
        calls.put("temp_cleanup", List.of(Map.of("temp_path", theirZipFolder.toString())));
        calls.put("notebook_edit", List.of(Map.of("file_path", folder + "/a.ipynb", "action", "read_cell")));
        calls.put("lsp", List.of(Map.of("action", "hover", "language", "java", "file_path", file,
                "line", 1, "character", 1)));
        calls.put("parse_document", List.of(Map.of("file_path", file)));

        assertThat(tools.keySet()).containsAll(calls.keySet());
        calls.forEach((name, inputs) -> inputs.forEach(input -> {
            ToolCall call = new ToolCall("c1", name, input);
            ToolResult withContext = registry.execute(call, context("tenant_a", null));
            String byName = registry.execute(call);
            assertThat(withContext.success()).as(name + " " + input).isFalse();
            assertThat(withContext.summary() + withContext.output()).as(name + " " + input)
                    .containsPattern(REFUSED).doesNotContain(SECRET);
            assertThat(byName).as(name + " " + input).containsPattern(REFUSED).doesNotContain(SECRET);
        }));
        assertThat(theirFile).hasContent(SECRET);
        assertThat(theirFile.resolveSibling("new.txt")).doesNotExist();
        assertThat(theirZipFolder).exists();
    }

    @Test
    @DisplayName("TC-TWS-007 호출하는 쪽이 작업 폴더 자리에 다른 회사 폴더를 적어도 열지 않는다")
    void workspace_path_of_another_tenant_is_refused() {
        ToolContext forged = context("tenant_a", theirFile.getParent());
        for (Map.Entry<String, Map<String, Object>> call : Map.<String, Map<String, Object>>of(
                "builtin_workspace_snapshot", Map.of(),
                "builtin_glob", Map.of("pattern", "*"),
                "builtin_file_read", Map.of("file_path", "secret.yml")).entrySet()) {
            ToolResult result = registry.execute(new ToolCall("c1", call.getKey(), call.getValue()), forged);
            assertThat(result.success()).as(call.getKey()).isFalse();
            assertThat(result.summary()).contains("작업 폴더 밖");
        }
    }

    @Test
    @DisplayName("TC-TWS-008 다른 회사가 만든 수정안은 미리 보기도 적용도 못 한다")
    void patch_of_another_tenant_is_refused() throws IOException {
        ToolResult patch = registry.execute(new ToolCall("c1", "builtin_safe_edit", Map.of("file_path",
                theirFile.toString(), "old_string", "secret_key", "new_string", "open_key")), context("tenant_b", null));
        assertThat(patch.success()).isTrue();
        Object patchId = ((Map<?, ?>) patch.output()).get("patchId");

        for (boolean confirm : List.of(false, true)) {
            ToolResult applied = registry.execute(new ToolCall("c2", "builtin_patch_apply",
                    Map.of("patch_id", patchId, "confirm", confirm)), context("tenant_a", null));
            assertThat(applied.success()).isFalse();
            assertThat(applied.summary()).contains("작업 폴더 밖").doesNotContain("secret_key");
        }
        assertThat(theirFile).hasContent(SECRET);
    }

    @Test
    @DisplayName("TC-TWS-009 폴더를 훑는 도구는 바로 가기 파일의 내용을 내지 않는다")
    void scanning_tools_skip_symlinks() throws IOException {
        Path folder = Files.createDirectories(mine.resolve("conf"));
        Files.writeString(folder.resolve("own.yml"), "secret_key: 내 값");
        Files.createSymbolicLink(folder.resolve("link.yml"), theirFile);
        Files.createSymbolicLink(folder.resolve("linked"), theirFile.getParent());

        for (Map.Entry<String, Map<String, Object>> call : Map.<String, Map<String, Object>>of(
                "builtin_grep", Map.of("pattern", "secret_key", "output_mode", "content"),
                "builtin_structured_search", Map.of("query", "secret_key", "search_type", "config_key"),
                "builtin_workspace_snapshot", Map.of("depth", 3)).entrySet()) {
            ToolResult result = registry.execute(new ToolCall("c1", call.getKey(), call.getValue()),
                    context("tenant_a", null));
            assertThat(result.success()).as(call.getKey()).isTrue();
            assertThat(result.summary() + result.output()).as(call.getKey())
                    .contains("own.yml").doesNotContain(SECRET).doesNotContain("secret.yml");
        }
    }

    @Test
    @DisplayName("TC-TWS-010 압축은 그 호출의 작업 폴더에 풀리고, 찾고 지울 수 있다")
    void zip_is_extracted_inside_the_workspace() throws IOException {
        Path run = Files.createDirectories(base.resolve("tenant_a/runs/r1"));
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(run.resolve("in.zip")))) {
            zip.putNextEntry(new ZipEntry("doc/a.txt"));
            zip.write("본문".getBytes());
            zip.closeEntry();
        }
        ToolContext ctx = context("tenant_a", run);

        ToolResult unzipped = registry.execute(new ToolCall("c1", "zip_extract", Map.of("zip_path", "in.zip")), ctx);
        String folder = new ObjectMapper().readTree(unzipped.summary()).get("temp_path").asText();
        assertThat(Path.of(folder)).startsWith(run);

        ToolResult found = registry.execute(new ToolCall("c2", "builtin_glob",
                Map.of("pattern", "**/*.txt", "path", folder)), ctx);
        assertThat(String.valueOf(found.output())).contains("a.txt");

        registry.execute(new ToolCall("c3", "temp_cleanup", Map.of("temp_path", folder)), ctx);
        assertThat(Path.of(folder)).doesNotExist();
    }

    @Test
    @DisplayName("TC-TWS-013 서버에는 셸이 없고, 이름으로 부르면 어디서 실행할지 알려 준다")
    void server_has_no_shell() {
        assertThat(SdkToolBeanConfig.class.getDeclaredMethods()).extracting(Method::getName).doesNotContain("bashTool");
        assertThat(registry.getRegisteredToolNames()).doesNotContain("bash");
        ToolCall bash = new ToolCall("c1", "bash", Map.of("command", "env"));
        assertThat(registry.execute(bash)).contains("서버는 셸을 실행하지 않습니다");
        assertThat(registry.execute(bash, context("tenant_a", null)).summary())
                .contains("서버는 셸을 실행하지 않습니다");
    }

    @Test
    @DisplayName("작업 폴더를 쓰는 SDK 도구는 빠짐없이 이 시험의 대상이다")
    @SuppressWarnings({"unchecked", "rawtypes"})
    void every_workspace_tool_is_covered() {
        List<? extends Class<?>> registered = Arrays.stream(SdkToolBeanConfig.class.getDeclaredMethods())
                .filter(m -> ToolExecutor.class.isAssignableFrom(m.getReturnType()) && m.getParameterCount() > 0)
                .<Class<?>>map(Method::getReturnType)
                .toList();
        assertThat(registered).isNotEmpty();
        assertThat(tools.values()).extracting(Object::getClass).containsAll((List) registered);
    }
}
