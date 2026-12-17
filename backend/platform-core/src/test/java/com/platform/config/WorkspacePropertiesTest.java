package com.platform.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * CR-045: WorkspaceProperties 화이트리스트 판정 테스트.
 */
class WorkspacePropertiesTest {

    @TempDir
    Path root;

    @TempDir
    Path other;

    private WorkspaceProperties props(List<String> roots) {
        WorkspaceProperties p = new WorkspaceProperties();
        p.setWhitelistRoots(roots);
        return p;
    }

    @Test
    void emptyWhitelist_alwaysInside() {
        assertTrue(props(List.of()).isInsideWhitelist(Path.of("/any/path")));
    }

    @Test
    void insideWhitelist_true() {
        WorkspaceProperties p = props(List.of(root.toString()));
        assertTrue(p.isInsideWhitelist(root.resolve("sub")));
    }

    @Test
    void outsideWhitelist_false() {
        WorkspaceProperties p = props(List.of(root.toString()));
        assertFalse(p.isInsideWhitelist(other.resolve("foo")));
    }

    @Test
    void runnerBase_mapsRunnerNameToFolder() {
        WorkspaceProperties p = new WorkspaceProperties();
        p.setRunnerBases(List.of("cli-runner-bp-wes-cs=/data/workspace-wes-cs", " ", "cli-runner-x = /data/x "));
        assertEquals("/data/workspace-wes-cs", p.runnerBase("cli-runner-bp-wes-cs"));
        assertEquals("/data/x", p.runnerBase("cli-runner-x"));
        assertNull(p.runnerBase("cli-runner-bp-wes"));
        assertNull(p.runnerBase(null));
    }

    @Test
    void runnerBase_folderJoinsWhitelist() {
        WorkspaceProperties p = props(List.of(root.toString()));
        p.setRunnerBases(List.of("cli-runner-bp-wes-cs=" + other));
        assertTrue(p.isInsideWhitelist(other.resolve("chat/s1")));
        assertTrue(p.isInsideWhitelist(root.resolve("chat/s1")));
    }

    @Test
    void runnerBase_emptyWhitelistStaysOff() {
        WorkspaceProperties p = props(List.of());
        p.setRunnerBases(List.of("cli-runner-bp-wes-cs=" + other));
        assertTrue(p.whitelistPaths().isEmpty());
    }

    @Test
    void runnerBase_malformedEntryStopsStartup() {
        WorkspaceProperties p = new WorkspaceProperties();
        assertThrows(IllegalArgumentException.class, () -> p.setRunnerBases(List.of("/data/workspace-wes-cs")));
        assertThrows(IllegalArgumentException.class, () -> p.setRunnerBases(List.of("cli-runner-bp-wes-cs=")));
        assertThrows(IllegalArgumentException.class, () -> p.setRunnerBases(List.of("cli-runner-bp-wes-cs=data/x")));
    }

    /** TC-TWS-001 */
    @Test
    void tenantFolder_ownFoldersOpen() {
        WorkspaceProperties p = shared();
        p.setRunnerBases(List.of("cli-runner-a=" + root.resolve("wes-cs"), "cli-runner-b=" + other));
        for (Path area : List.of(root, root.resolve("wes-cs"), other)) {
            assertTrue(p.isInsideTenantFolder(area.resolve("tenant_a/runs/r1/out.txt"), "tenant_a", null));
            assertTrue(p.isInsideTenantFolder(area.resolve("chat/tenant_a/s1/in.pdf"), "tenant_a", "s1"));
        }
    }

    /** TC-TWS-002 */
    @Test
    void tenantFolder_otherTenantAndSharedFoldersClosed() {
        WorkspaceProperties p = shared();
        p.setRunnerBases(List.of("cli-runner-a=" + root.resolve("wes-cs")));
        for (Path area : List.of(root, root.resolve("wes-cs"))) {
            for (String path : List.of("", "chat", "tenant_b/runs/r1", "chat/tenant_b/s1", "tenant_a/../tenant_b/x")) {
                assertFalse(p.isInsideTenantFolder(area.resolve(path), "tenant_a", "s1"), area + " / " + path);
            }
        }
        // 공용 작업 폴더에서 보면 첫 칸이지만, 실행기 작업 폴더의 이름일 뿐 테넌트 폴더가 아니다.
        assertFalse(p.isInsideTenantFolder(root.resolve("wes-cs/tenant_b"), "wes-cs", null));
        assertFalse(p.isInsideTenantFolder(root.resolve("shares/tenant_b/s1"), "shares", null));
        assertFalse(p.isInsideTenantFolder(root.resolve("chat/tenant_b/s1"), "chat", null));
    }

    /** TC-TWS-003 */
    @Test
    void tenantFolder_undividedChatFolderOpensOnlyForItsChat() {
        WorkspaceProperties p = shared();
        String chat = "3f2b8c1e-0000-4000-8000-000000000001";
        Path folder = root.resolve("chat").resolve(chat).resolve("out/a.txt");
        assertTrue(p.isInsideTenantFolder(folder, "tenant_a", chat));
        assertFalse(p.isInsideTenantFolder(folder, "tenant_a", "3f2b8c1e-0000-4000-8000-000000000002"));
        assertFalse(p.isInsideTenantFolder(folder, "tenant_a", null));
        assertFalse(p.isInsideTenantFolder(root.resolve("chat/tenant_b/s1"), "tenant_a", "tenant_b"));
    }

    /** TC-TWS-004 */
    @Test
    void tenantFolder_symlinkIsJudgedByItsTarget() throws Exception {
        WorkspaceProperties p = shared();
        Path mine = Files.createDirectories(root.resolve("tenant_a"));
        Path theirs = Files.createDirectories(root.resolve("tenant_b"));
        Files.createSymbolicLink(mine.resolve("link"), theirs);
        Files.createSymbolicLink(mine.resolve("etc"), Path.of("/etc"));
        Files.createSymbolicLink(mine.resolve("broken"), root.resolve("nowhere"));

        assertFalse(p.isInsideTenantFolder(mine.resolve("link"), "tenant_a", null));
        assertFalse(p.isInsideTenantFolder(mine.resolve("link/new/file.txt"), "tenant_a", null));
        assertFalse(p.isInsideTenantFolder(mine.resolve("etc/hosts"), "tenant_a", null));
        assertFalse(p.isInsideTenantFolder(mine.resolve("broken"), "tenant_a", null));
        assertTrue(p.isInsideTenantFolder(mine.resolve("new/file.txt"), "tenant_a", null));
    }

    /** TC-TWS-005 */
    @Test
    void tenantFolder_followsWhitelist() {
        WorkspaceProperties p = shared();
        p.setWhitelistRoots(List.of(root.toString(), other.toString()));
        assertTrue(p.isInsideTenantFolder(other.resolve("manual.pdf"), "tenant_a", null));
        assertFalse(p.isInsideTenantFolder(Path.of("/etc/hosts"), "tenant_a", null));

        p.setBase(root.resolve("base").toString());
        assertFalse(p.isInsideTenantFolder(root.resolve("base/tenant_b/x"), "tenant_a", null));
        assertFalse(p.isInsideTenantFolder(root.resolve("secret.txt"), "tenant_a", null));
        assertTrue(p.isInsideTenantFolder(root.resolve("base/tenant_a/x"), "tenant_a", null));

        p.setWhitelistRoots(List.of());
        assertFalse(p.isInsideTenantFolder(other.resolve("manual.pdf"), "tenant_a", null));
        assertTrue(p.isInsideTenantFolder(root.resolve("base/tenant_a/x"), "tenant_a", null));
    }

    private WorkspaceProperties shared() {
        WorkspaceProperties p = props(List.of(root.toString()));
        p.setBase(root.toString());
        return p;
    }

    @Test
    void homeExpansion_works() {
        WorkspaceProperties p = props(List.of("~/"));
        Path inside = Path.of(System.getProperty("user.home"), "anything");
        assertTrue(p.isInsideWhitelist(inside));
    }
}
