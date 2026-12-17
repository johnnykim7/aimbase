package com.platform.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * CR-045: 워크스페이스 설정의 단일 진실 원천.
 *
 * L0(ChatController), L1(WorkspaceResolver), L2(WorkspacePolicyEngine)
 * 3개 방어선이 모두 이 객체를 참조한다.
 */
@ConfigurationProperties(prefix = "aimbase.workspace")
public class WorkspaceProperties {

    private static final String CHAT_DIR = "chat";
    /** 작업 폴더 바로 아래의 공유 링크 사본. 모든 테넌트 것이 같이 들어 있어 이 이름의 테넌트에게도 열지 않는다. */
    private static final String SHARES_DIR = "shares";
    private static final String NO_TENANT = "default";
    private static final Pattern SESSION_FOLDER =
            Pattern.compile("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");

    private String base = "/data/workspaces";

    private List<String> whitelistRoots = new ArrayList<>();

    /**
     * CR-187: 작업 폴더를 api 공용 폴더와 따로 붙인 실행기. 항목은 「실행기 이름=폴더」.
     * api 와 그 실행기가 같은 호스트 폴더를 이 경로로 붙여야, 서버가 잡은 대화 폴더를 실행기가 그대로 쓰고
     * 실행기가 만든 파일을 서버가 그대로 읽는다. 이 폴더들은 허용 폴더에 저절로 든다.
     */
    private Map<String, String> runnerBaseByName = Map.of();

    public String getBase() { return base; }
    public void setBase(String base) { this.base = base; }

    public List<String> getWhitelistRoots() { return whitelistRoots; }
    public void setWhitelistRoots(List<String> whitelistRoots) { this.whitelistRoots = whitelistRoots; }

    public List<String> getRunnerBases() {
        return runnerBaseByName.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList();
    }

    /** 잘못 적은 항목을 건너뛰면 대화 폴더가 다시 실행기 밖에 잡히므로 기동을 멈춘다. */
    public void setRunnerBases(List<String> entries) {
        Map<String, String> parsed = new LinkedHashMap<>();
        if (entries != null) {
            for (String entry : entries) {
                if (entry == null || entry.isBlank()) continue;
                int eq = entry.indexOf('=');
                String name = eq > 0 ? entry.substring(0, eq).trim() : "";
                String dir = eq > 0 ? entry.substring(eq + 1).trim() : "";
                if (name.isEmpty() || dir.isEmpty() || !Path.of(expandHome(dir)).isAbsolute()) {
                    throw new IllegalArgumentException(
                            "aimbase.workspace.runner-bases 항목은 「실행기 이름=절대 경로」여야 합니다: " + entry);
                }
                parsed.put(name, dir);
            }
        }
        this.runnerBaseByName = Map.copyOf(parsed);
    }

    /** @return 그 실행기 작업 폴더. 따로 붙이지 않은 실행기나 이름이 없으면 null. */
    public String runnerBase(String runnerName) {
        if (runnerName == null || runnerName.isBlank()) return null;
        return runnerBaseByName.get(runnerName.trim());
    }

    /**
     * 화이트리스트를 절대경로 Path 목록으로 정규화. 홈 디렉토리(~) 전개 포함.
     * 화이트리스트가 비어 있으면 게이트를 끈 것이라 실행기 폴더도 더하지 않는다.
     */
    public List<Path> whitelistPaths() {
        if (whitelistRoots == null || whitelistRoots.isEmpty()) return List.of();
        return Stream.concat(whitelistRoots.stream(), runnerBaseByName.values().stream())
                .map(WorkspaceProperties::expandHome)
                .map(Path::of)
                .map(Path::toAbsolutePath)
                .map(Path::normalize)
                .distinct()
                .toList();
    }

    /**
     * 주어진 경로가 화이트리스트 내부에 있는지 확인.
     * whitelistRoots가 비어 있으면 항상 true (하위 호환: 게이트 비활성).
     */
    public boolean isInsideWhitelist(Path target) {
        List<Path> roots = whitelistPaths();
        if (roots.isEmpty()) return true;
        Path normalized = target.toAbsolutePath().normalize();
        return roots.stream().anyMatch(normalized::startsWith);
    }

    /**
     * CR-255 (BIZ-376): 그 회사가 열 수 있는 자리인지. 작업 폴더(공용과 실행기별) 안은 테넌트로 나뉘어 있으므로
     * {@code {테넌트}/} 와 {@code chat/{테넌트}/} 만 연다. 작업 폴더와 겹치지 않는 허용 폴더는 운영자가 모두에게 연
     * 폴더라 그대로 연다. 바로 가기로 빠져나가지 못하게 실제 경로로 견준다.
     *
     * @param tenantId  없으면 {@code default}
     * @param sessionId 테넌트로 나누기 전(CR-217 전)의 대화 폴더를 그 대화에서 열 때 쓴다. 없으면 null
     */
    public boolean isInsideTenantFolder(Path target, String tenantId, String sessionId) {
        Path real = realPath(target);
        if (real == null) return false;
        List<Path> roots = whitelistPaths().stream().map(WorkspaceProperties::realPath).filter(Objects::nonNull).toList();
        if (!roots.isEmpty() && roots.stream().noneMatch(real::startsWith)) return false;

        List<Path> areas = Stream.concat(Stream.of(base), runnerBaseByName.values().stream())
                .filter(dir -> dir != null && !dir.isBlank())
                .map(dir -> realPath(Path.of(expandHome(dir))))
                .filter(Objects::nonNull)
                .toList();
        Optional<Path> area = areas.stream().filter(real::startsWith).max(Comparator.comparingInt(Path::getNameCount));
        if (area.isPresent()) {
            return isTenantPath(area.get().relativize(real), tenantId, sessionId);
        }
        return roots.stream().filter(real::startsWith).anyMatch(root -> areas.stream().noneMatch(a -> a.startsWith(root)));
    }

    private static boolean isTenantPath(Path relative, String tenantId, String sessionId) {
        String tenant = tenantId == null || tenantId.isBlank() ? NO_TENANT : tenantId;
        String first = relative.getName(0).toString();
        if (!CHAT_DIR.equals(first)) {
            return first.equals(tenant) && !SHARES_DIR.equals(first);
        }
        if (relative.getNameCount() < 2) return false;
        String second = relative.getName(1).toString();
        // 대화 번호는 부르는 쪽이 적는 값이라, 다른 테넌트의 이름을 적어 통과하지 못하게 모양까지 본다.
        return second.equals(tenant) || (second.equals(sessionId) && SESSION_FOLDER.matcher(second).matches());
    }

    /** 있는 데까지 바로 가기를 풀고 아직 없는 나머지를 붙인 경로. 끊긴 바로 가기처럼 풀 수 없으면 null. */
    private static Path realPath(Path path) {
        Path normalized = path.toAbsolutePath().normalize();
        for (Path p = normalized; p != null; p = p.getParent()) {
            if (!Files.exists(p, LinkOption.NOFOLLOW_LINKS)) continue;
            try {
                return p.toRealPath().resolve(p.relativize(normalized)).normalize();
            } catch (IOException e) {
                return null;
            }
        }
        return null;
    }

    private static String expandHome(String raw) {
        if (raw == null) return null;
        if (raw.startsWith("~")) {
            return System.getProperty("user.home") + raw.substring(1);
        }
        return raw;
    }
}
