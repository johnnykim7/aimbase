package com.platform.agent.runner;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Comparator;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * CR-217 BIZ-324: 소비앱 공용 실행기의 회사 계정 폴더.
 *
 * <p>회사 폴더는 기준 폴더 아래 회사 테넌트 ID 이름의 폴더이고, 처음 쓸 때 700 으로 만든다. 회사 테넌트 ID 는 회사 준비 형식
 * (BIZ-322)이어야 한다. 그 밖의 값은 폴더 밖을 가리킬 수 있어 받지 않는다.</p>
 */
public class CompanyAccounts {

    private static final Logger log = LoggerFactory.getLogger(CompanyAccounts.class);

    static final Pattern ACCOUNT = Pattern.compile("^[a-z][a-z0-9_]{2,49}$");
    public static final String ERR_INVALID = "company_account_invalid";
    public static final String ERR_WITH_CONFIG_DIR = "company_account_with_config_dir";
    public static final String ERR_TOKEN_REQUIRED = "mcp_tenant_token_required";

    private final RunnerProperties props;

    public CompanyAccounts(RunnerProperties props) {
        this.props = props;
    }

    public static boolean isValid(String account) {
        return account != null && ACCOUNT.matcher(account).matches();
    }

    /** 회사 Claude 계정 폴더(CLAUDE_CONFIG_DIR). 없으면 만든다. */
    public Path claudeDir(String account) {
        return ensure(props.getCompanyClaudeBase(), account);
    }

    /** 회사 Codex 계정 폴더(CODEX_HOME). 없으면 만든다. */
    public Path codexDir(String account) {
        return ensure(props.getCompanyCodexBase(), account);
    }

    /** 그 회사의 Claude, Codex 계정 폴더를 지운다. 없으면 그대로 끝난다. */
    public void delete(String account) {
        requireValid(account);
        deleteTree(folder(props.getCompanyClaudeBase(), account));
        deleteTree(folder(props.getCompanyCodexBase(), account));
        log.info("[CR-217] 회사 계정 폴더 지움: account={}", account);
    }

    static void requireValid(String account) {
        if (!isValid(account)) {
            throw new RunnerAccountTokenService.TokenRejected(400, ERR_INVALID);
        }
    }

    static Path folder(String base, String account) {
        requireValid(account);
        Path root = Path.of(base).toAbsolutePath().normalize();
        Path dir = root.resolve(account).normalize();
        if (!dir.getParent().equals(root)) {
            throw new RunnerAccountTokenService.TokenRejected(400, ERR_INVALID);
        }
        return dir;
    }

    private static Path ensure(String base, String account) {
        Path dir = folder(base, account);
        if (Files.isDirectory(dir)) return dir;
        try {
            Files.createDirectories(dir.getParent());
            try {
                Files.createDirectory(dir, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            } catch (UnsupportedOperationException e) {
                Files.createDirectory(dir);
            }
        } catch (FileAlreadyExistsException e) {
            return dir;
        } catch (IOException e) {
            throw new IllegalStateException("company_account_folder_failed:" + account, e);
        }
        log.info("[CR-217] 회사 계정 폴더 만듦: {}", dir);
        return dir;
    }

    private static void deleteTree(Path dir) {
        if (!Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        } catch (IOException e) {
            throw new IllegalStateException("company_account_delete_failed:" + dir.getFileName(), e);
        }
    }
}
