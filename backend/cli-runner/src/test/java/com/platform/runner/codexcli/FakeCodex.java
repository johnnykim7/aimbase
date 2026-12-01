package com.platform.runner.codexcli;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * 시험용 가짜 codex. 계정 폴더(CODEX_HOME)의 mode 파일로 동작을 고르고, 턴마다 받은 명령, 질문, 폴더,
 * 머리글 환경 변수를 같은 폴더에 남긴다. 계정 폴더가 프로세스에 닿았는지도 이것으로 본다.
 */
final class FakeCodex {

    static final String SCRIPT = """
            #!/bin/bash
            dir="$CODEX_HOME"
            n=$(( $(cat "$dir/count" 2>/dev/null || echo 0) + 1 ))
            echo "$n" > "$dir/count"
            printf '%s\\n' "$@" > "$dir/args-$n"
            pwd -P > "$dir/cwd-$n"
            cat > "$dir/stdin-$n"
            env | grep '^AIMBASE_CODEX_MCP_' > "$dir/env-$n"
            prev=""; i=0
            for a in "$@"; do
              if [ "$prev" = "--image" ]; then i=$((i+1)); cp "$a" "$dir/img-$n-$i"; echo "$a" >> "$dir/imgpath-$n"; fi
              prev="$a"
            done
            mode=$(cat "$dir/mode" 2>/dev/null || echo ok)
            case "$mode" in
              ok)
                echo '{"type":"thread.started","thread_id":"th-1"}'
                echo '{"type":"item.completed","item":{"id":"m1","type":"agent_message","text":"answer '"$n"'"}}'
                echo '{"type":"turn.completed","usage":{"input_tokens":10,"cached_input_tokens":0,"output_tokens":3}}'
                ;;
              failed) echo '{"type":"turn.failed","error":{"message":"model overloaded"}}' ;;
              limit) echo '{"type":"turn.failed","error":{"message":"You have hit your usage limit"}}' ;;
              exit1)
                echo '{"type":"thread.started","thread_id":"th-1"}'
                echo '{"type":"turn.completed","usage":{}}'
                exit 1 ;;
              noend)
                echo '{"type":"thread.started","thread_id":"th-1"}'
                echo 'mcp server aimbase-server failed to start' >&2 ;;
              hang)
                echo '{"type":"thread.started","thread_id":"th-1"}'
                echo '{"type":"item.completed","item":{"id":"m1","type":"agent_message","text":"partial"}}'
                touch "$dir/ready-$n"
                exec sleep 30 ;;
            esac
            """;

    private FakeCodex() {}

    static Path write(Path dir) throws IOException {
        Path p = dir.resolve("codex-stub.sh");
        Files.writeString(p, SCRIPT);
        Files.setPosixFilePermissions(p, EnumSet.of(PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE));
        return p;
    }

    static Path home(Path dir, String name, String mode) throws IOException {
        Path home = Files.createDirectories(dir.resolve(name));
        Files.writeString(home.resolve("mode"), mode);
        return home;
    }

    static CodexCliWorker.Config config(Path binary, Duration turnTimeout) {
        return new CodexCliWorker.Config(binary.toString(), null, turnTimeout, null, null, null);
    }

    static int turns(Path home) throws IOException {
        Path count = home.resolve("count");
        return Files.exists(count) ? Integer.parseInt(Files.readString(count).trim()) : 0;
    }

    static List<String> args(Path home, int n) throws IOException {
        return Files.readAllLines(home.resolve("args-" + n));
    }

    static String read(Path home, String name) throws IOException {
        return Files.readString(home.resolve(name));
    }

    static void await(BooleanSupplier condition) throws InterruptedException {
        long until = System.currentTimeMillis() + 10_000;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > until) throw new AssertionError("condition not met within 10s");
            Thread.sleep(20);
        }
    }
}
