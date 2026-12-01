package com.platform.runner.codexcli;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.LLMStreamChunk;
import com.platform.llm.model.ObservedToolEvent;
import com.platform.llm.model.UnifiedMessage;
import com.platform.runner.claudecli.ClaudeCliException;
import com.platform.runner.claudecli.ClaudeCliTimeoutException;
import com.platform.runner.claudecli.ClaudeCliWorker;
import com.platform.runner.claudecli.TurnTimeout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * CR-210: run 하나의 Codex 대화. 턴마다 {@code codex exec} 프로세스 하나를 띄우고 끝나면 닫는다.
 *
 * <p>첫 턴의 {@code thread.started} 로 받은 대화 번호를 기억해 다음 턴은 {@code codex exec resume} 으로 잇는다.
 * 같은 run 의 턴은 하나씩 돈다. 계정 폴더({@code CODEX_HOME})와 모델은 일꾼을 만들 때 정하고, 바뀌면 묶음이
 * 새 일꾼을 만든다(다른 계정 폴더에는 그 대화가 없다).
 */
public class CodexCliWorker {

    private static final Logger log = LoggerFactory.getLogger(CodexCliWorker.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    private static final Object EOF = new Object();
    private static final int STDERR_TAIL_LINES = 20;
    /** 구독 로그인으로 돌게 한다. 이 값이 환경에 있으면 Codex 가 API 키로 붙을 수 있다(사용자 결정 11/29: API 아님). */
    static final List<String> API_KEY_ENV = List.of("OPENAI_API_KEY", "CODEX_API_KEY");
    static final String CODEX_HOME_ENV = "CODEX_HOME";
    static final String REJECT_TOOL_MODE = "Codex 일꾼은 AIMBASE 도구 방식만 씁니다";

    /** NATIVE, HYBRID 연결의 거절 사유(CR-210 7절 4). */
    public static String rejectToolMode(String toolMode) {
        return REJECT_TOOL_MODE + " (tool_mode=" + toolMode + ")";
    }
    static final String REJECT_ATTACHMENT = "Codex 일꾼은 문서 첨부를 받지 않습니다";
    static final String REJECT_EMPTY_IMAGE = "Codex 일꾼이 받은 그림 첨부에 내용이 없습니다";

    /** 묶음 전체에 같은 실행 설정. 턴 시한은 Claude 일꾼과 같은 실행기 설정 한 자리에서 온다(CR-210 7절 8). */
    public record Config(String binary, String mcpConfigJson, Duration turnTimeout, List<String> disabledFeatures,
                         Duration mcpStartupTimeout, Duration mcpToolTimeout) {}

    /** 턴마다 요청에서 오는 값. */
    public record TurnSettings(List<CodexCliCommand.McpServer> mcpServers, String workingDirectory,
                               String systemPromptOverride) {}

    /** 실행기 전체 Codex 프로세스 상한(codex-max-processes). */
    public interface ProcessSlots {
        void acquire(String runId);
        void release();

        ProcessSlots UNLIMITED = new ProcessSlots() {
            @Override public void acquire(String runId) { }
            @Override public void release() { }
        };
    }

    private final String runId;
    private final String model;
    private final String configDir;
    private final Config config;
    private final ProcessSlots slots;
    private final ReentrantLock turnLock = new ReentrantLock();
    private final Object processLock = new Object();
    private final AtomicInteger leases = new AtomicInteger();

    private Process process;
    private volatile boolean interruptRequested;
    private volatile boolean closed;
    private volatile String threadId;
    private volatile long lastActivityMs = System.currentTimeMillis();

    public CodexCliWorker(String runId, String model, String configDir, Config config, ProcessSlots slots) {
        this.runId = runId;
        this.model = model == null || model.isBlank() ? null : model;
        this.configDir = configDir == null || configDir.isBlank() ? null : configDir;
        this.config = config;
        this.slots = slots != null ? slots : ProcessSlots.UNLIMITED;
    }

    /**
     * 한 턴을 돈다. 스트림 요청이면 턴이 끝날 때 답을 한 조각으로 넘긴다. 서버 api 는 받은 조각을 이어 답으로 삼는다.
     */
    public LLMResponse turn(List<UnifiedMessage> messages, TurnSettings settings,
                            Consumer<String> deltaConsumer,
                            Consumer<LLMStreamChunk.ObservedTool> observeConsumer) {
        return turn(messages, settings, deltaConsumer, observeConsumer, null);
    }

    /**
     * CR-192: 요청이 턴 시한을 실었으면 실행기가 요청을 받은 때부터 센다(BIZ-310). 앞 턴 기다리기와 프로세스 자리
     * 기다리기가 그 안에 든다. null 이면 설정값({@code Config.turnTimeout})을 턴 시작부터 센다.
     */
    public LLMResponse turn(List<UnifiedMessage> messages, TurnSettings settings,
                            Consumer<String> deltaConsumer,
                            Consumer<LLMStreamChunk.ObservedTool> observeConsumer,
                            TurnTimeout requestTimeout) {
        if (closed) throw new ClaudeCliException("Codex worker closed (run=" + runId + ")");
        boolean requested = requestTimeout != null;
        Duration timeout = requested ? requestTimeout.limit() : config.turnTimeout();
        if (requested) {
            long wait = requestTimeout.remainingMs(System.currentTimeMillis());
            try {
                if (wait <= 0 || !turnLock.tryLock(wait, TimeUnit.MILLISECONDS)) throw timeoutError(timeout);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ClaudeCliException("interrupted while waiting for the previous codex turn");
            }
        } else {
            turnLock.lock();
        }
        try {
            lastActivityMs = System.currentTimeMillis();
            String resume = threadId;
            String prompt = resume == null
                    ? firstPrompt(messages, settings.systemPromptOverride())
                    : nextPrompt(messages);
            List<ContentBlock.Image> images = resume == null ? firstImages(messages) : nextImages(messages);
            Path imageDir = null;
            try {
                imageDir = images.isEmpty() ? null : Files.createTempDirectory("codex-img-");
                List<String> imagePaths = writeImages(imageDir, images);
                CodexCliCommand.Built built = CodexCliCommand.build(config.binary(), model, resume,
                        config.disabledFeatures(), settings.mcpServers(),
                        config.mcpStartupTimeout(), config.mcpToolTimeout(), imagePaths);
                slots.acquire(runId);
                try {
                    long deadline = requested ? requestTimeout.deadlineMs()
                            : System.currentTimeMillis() + timeout.toMillis();
                    if (deadline <= System.currentTimeMillis()) throw timeoutError(timeout);
                    return runProcess(built, prompt, resume, settings.workingDirectory(), deadline, timeout,
                            deltaConsumer, observeConsumer);
                } finally {
                    slots.release();
                    lastActivityMs = System.currentTimeMillis();
                }
            } catch (IOException e) {
                throw new ClaudeCliException("codex image write failed: " + e.getMessage(), e);
            } finally {
                deleteImages(imageDir);
            }
        } finally {
            turnLock.unlock();
        }
    }

    private ClaudeCliTimeoutException timeoutError(Duration timeout) {
        log.warn("CodexCliWorker turn timeout: run={}, after {}s", runId, timeout.toSeconds());
        return new ClaudeCliTimeoutException("turn timeout after " + timeout.toSeconds() + "s");
    }

    private LLMResponse runProcess(CodexCliCommand.Built built, String prompt, String resume, String workingDirectory,
                                   long deadline, Duration timeout,
                                   Consumer<String> deltaConsumer,
                                   Consumer<LLMStreamChunk.ObservedTool> observeConsumer) {
        ProcessBuilder pb = new ProcessBuilder(built.command());
        pb.redirectErrorStream(false);
        Map<String, String> env = pb.environment();
        API_KEY_ENV.forEach(env::remove);
        if (configDir != null) env.put(CODEX_HOME_ENV, configDir);
        env.putAll(built.env());
        if (workingDirectory != null && !workingDirectory.isBlank()) {
            File wd = new File(workingDirectory);
            if (wd.isDirectory()) {
                pb.directory(wd);
            } else {
                log.warn("CodexCliWorker: workingDirectory '{}' is not a directory, using default cwd", workingDirectory);
            }
        }

        long start = System.currentTimeMillis();
        // 명령에는 머리글 값이 없고 환경 변수 이름만 있다(CR-154).
        // 그림 수와 MCP 서버 수는 첨부가 닿았는지, LLM_CALL 턴에 도구가 빠졌는지 보는 근거다(CR-212).
        log.info("CodexCliWorker turn start: run={}, resume={}, images={}, mcpServers={}, cmd={}, codexHome={}, cwd={}",
                runId, resume, Collections.frequency(built.command(), CodexCliCommand.IMAGE_FLAG),
                built.command().stream().filter(a -> a.startsWith("mcp_servers.") && a.contains(".url=")).count(),
                built.command(), configDir, pb.directory() != null ? pb.directory() : "(default)");

        Process p;
        synchronized (processLock) {
            if (closed) throw new ClaudeCliException("Codex worker closed (run=" + runId + ")");
            interruptRequested = false;
            try {
                p = pb.start();
            } catch (IOException e) {
                throw new ClaudeCliException("codex start failed: " + e.getMessage(), e);
            }
            process = p;
        }

        BlockingQueue<Object> lines = new LinkedBlockingQueue<>();
        Deque<String> stderrTail = new ArrayDeque<>();
        Thread out = Thread.ofPlatform().daemon().name("codex-stdout-" + p.pid()).start(() -> drain(p, lines));
        Thread err = Thread.ofPlatform().daemon().name("codex-stderr-" + p.pid()).start(() -> drainStderr(p, stderrTail));

        try (Writer w = new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8)) {
            w.write(prompt);
        } catch (IOException e) {
            // Codex 가 질문을 읽기 전에 끝난 경우다. 실패 사유는 출력과 표준오류에서 읽는다.
            log.warn("CodexCliWorker: stdin write failed (run={}): {}", runId, e.getMessage());
        }

        CodexEventReader reader = new CodexEventReader(observeConsumer);
        boolean timedOut = false;
        try {
            while (true) {
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0) {
                    timedOut = true;
                    break;
                }
                Object line = lines.poll(remaining, TimeUnit.MILLISECONDS);
                if (line == null) continue;
                if (line == EOF) break;
                Map<String, Object> event;
                try {
                    event = MAPPER.readValue((String) line, MAP_TYPE);
                } catch (Exception e) {
                    log.trace("codex stdout parse skip: {}", line);
                    continue;
                }
                reader.accept(event);
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            killTree(p);
            throw new ClaudeCliException("interrupted while awaiting codex turn");
        }

        if (timedOut) killTree(p);
        int exit = awaitExit(p);
        joinQuietly(out);
        joinQuietly(err);
        synchronized (processLock) {
            process = null;
        }
        long latency = System.currentTimeMillis() - start;
        String tail;
        synchronized (stderrTail) {
            tail = String.join("\n", stderrTail);
        }

        // 턴 도중 닫힌 일꾼은 close() 가 잊은 대화를 다시 기억하지 않는다.
        if (!closed && reader.threadId() != null) {
            threadId = reader.threadId();
        } else if (!closed && resume != null && !reader.succeeded() && !interruptRequested) {
            // 이어 가기 자체가 실패했다. 다음 턴은 새 대화로 지난 대화를 붙여 시작한다.
            threadId = null;
        }
        log.info("CodexCliWorker turn end: run={}, thread={}, exit={}, latencyMs={}, toolCalls={}, completed={}",
                runId, threadId, exit, latency, reader.toolCalls(), reader.succeeded());

        if (closed) {
            throw new ClaudeCliException("Codex worker closed during turn (run=" + runId + ")");
        }
        if (timedOut) throw timeoutError(timeout);
        if (interruptRequested) {
            // CR-175: 사용자가 멈춘 턴이다. 그때까지 받은 답으로 정상 끝내고 대화는 남긴다.
            log.info("CodexCliWorker turn stopped by user: run={}", runId);
        } else if (!reader.succeeded() || exit != 0) {
            String failure = reader.failureMessage(exit, tail);
            log.warn("CodexCliWorker turn failed: run={}, {}", runId, failure);
            throw new ClaudeCliException(failure);
        }

        String answer = reader.answer();
        if (deltaConsumer != null && !answer.isEmpty()) deltaConsumer.accept(answer);
        List<ObservedToolEvent> observed = reader.observedTools();
        return new LLMResponse(
                UUID.randomUUID().toString(),
                model != null ? model : "codex-cli",
                List.of(new ContentBlock.Text(answer)),
                List.of(),
                reader.usage(),
                LLMResponse.FinishReason.END,
                latency,
                0.0,
                observed.isEmpty() ? null : List.copyOf(observed));
    }

    /**
     * 첫 턴 질문: [시스템 메시지, 지난 대화, 이번 질문] 한 덩어리. Claude 일꾼과 같은 규칙이다.
     * 대체 시스템 프롬프트가 있으면 시스템 메시지 자리에 쓰고, 이번 질문 몫 시스템 메시지(CR-178)만 덧붙인다.
     */
    static String firstPrompt(List<UnifiedMessage> messages, String systemPromptOverride) {
        int lastUser = lastUserIndex(messages);
        UnifiedMessage current = messages.get(lastUser);
        rejectAttachments(current);
        boolean override = systemPromptOverride != null && !systemPromptOverride.isBlank();
        StringBuilder sb = new StringBuilder();
        if (override) append(sb, systemPromptOverride);
        for (UnifiedMessage m : messages) {
            if (m.role() == UnifiedMessage.Role.SYSTEM && (!override || m.turnScoped())) append(sb, text(m));
        }
        append(sb, ClaudeCliWorker.previousConversation(messages.subList(0, lastUser)));
        append(sb, text(current));
        return sb.toString();
    }

    /** 다음 턴 질문: Codex 대화가 지난 대화를 들고 있으므로 이번 질문과 이번 질문 몫 시스템 메시지만 쓴다. */
    static String nextPrompt(List<UnifiedMessage> messages) {
        List<UnifiedMessage> current = ClaudeCliWorker.trimToCurrentTurn(messages);
        int lastUser = lastUserIndex(current);
        UnifiedMessage question = current.get(lastUser);
        rejectAttachments(question);
        StringBuilder sb = new StringBuilder();
        for (UnifiedMessage m : current) {
            if (m.role() == UnifiedMessage.Role.SYSTEM) append(sb, text(m));
        }
        append(sb, text(question));
        return sb.toString();
    }

    private static int lastUserIndex(List<UnifiedMessage> messages) {
        if (messages != null) {
            for (int i = messages.size() - 1; i >= 0; i--) {
                if (messages.get(i) != null && messages.get(i).role() == UnifiedMessage.Role.USER) return i;
            }
        }
        throw new IllegalArgumentException("messages has no user message");
    }

    /**
     * 말없이 첨부를 버리면 답이 첨부와 상관없이 나가므로 거절한다(CR-210 7절 11). Codex 는 PDF 를 받지 못해
     * 서버가 쪽 그림과 글로 바꿔 보내므로 여기 오는 문서 블록은 받을 길이 없다(CR-212).
     */
    private static void rejectAttachments(UnifiedMessage message) {
        boolean attached = message.content().stream().anyMatch(b -> b instanceof ContentBlock.Document);
        if (attached) throw new ClaudeCliException(REJECT_ATTACHMENT);
    }

    /** 새 Codex 대화는 지난 대화를 글로만 받으므로 지난 사용자 메시지의 그림까지 싣는다(CR-212). */
    static List<ContentBlock.Image> firstImages(List<UnifiedMessage> messages) {
        List<ContentBlock.Image> images = new ArrayList<>();
        for (UnifiedMessage m : messages) {
            if (m != null && m.role() == UnifiedMessage.Role.USER) images.addAll(images(m));
        }
        return images;
    }

    /** 이어 가는 Codex 대화는 지난 그림을 이미 들고 있어 이번 질문의 그림만 싣는다(CR-212). */
    static List<ContentBlock.Image> nextImages(List<UnifiedMessage> messages) {
        List<UnifiedMessage> current = ClaudeCliWorker.trimToCurrentTurn(messages);
        return images(current.get(lastUserIndex(current)));
    }

    private static List<ContentBlock.Image> images(UnifiedMessage message) {
        List<ContentBlock.Image> images = new ArrayList<>();
        for (ContentBlock b : message.content()) {
            if (b instanceof ContentBlock.Image image) images.add(image);
        }
        return images;
    }

    /** Codex 는 그림을 파일 경로({@code --image})로만 받는다. 턴이 끝나면 {@link #deleteImages} 로 지운다. */
    static List<String> writeImages(Path dir, List<ContentBlock.Image> images) throws IOException {
        List<String> paths = new ArrayList<>();
        for (int i = 0; i < images.size(); i++) {
            ContentBlock.Image image = images.get(i);
            if (image.data() == null || image.data().isBlank()) throw new ClaudeCliException(REJECT_EMPTY_IMAGE);
            Path file = dir.resolve("image-" + (i + 1) + extension(image.mediaType()));
            Files.write(file, Base64.getDecoder().decode(image.data()));
            paths.add(file.toString());
        }
        return paths;
    }

    private static String extension(String mediaType) {
        if (mediaType == null) return ".png";
        return switch (mediaType.toLowerCase(Locale.ROOT)) {
            case "image/jpeg", "image/jpg" -> ".jpg";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            default -> ".png";
        };
    }

    private void deleteImages(Path dir) {
        if (dir == null) return;
        try (Stream<Path> files = Files.walk(dir)) {
            files.sorted(Comparator.reverseOrder()).forEach(f -> f.toFile().delete());
        } catch (IOException e) {
            log.warn("CodexCliWorker: image dir cleanup failed (run={}): {}", runId, e.getMessage());
        }
    }

    private static void append(StringBuilder sb, String part) {
        if (part == null || part.isBlank()) return;
        if (sb.length() > 0) sb.append("\n\n");
        sb.append(part);
    }

    /** 첨부 이름, PDF 에서 추출한 글처럼 블록이 나뉘어 오면 줄을 바꿔 잇는다. 붙여 쓰면 앞 문장과 섞인다. */
    private static String text(UnifiedMessage m) {
        StringBuilder sb = new StringBuilder();
        for (ContentBlock b : m.content()) {
            if (b instanceof ContentBlock.Text t && t.text() != null && !t.text().isEmpty()) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(t.text());
            }
        }
        return sb.toString();
    }

    /**
     * CR-175: 답하고 있는 Codex 를 멈춘다. 그때까지 받은 답으로 턴을 끝내고 대화는 남긴다.
     *
     * @return 돌고 있던 턴을 멈췄으면 true
     */
    public boolean interrupt() {
        synchronized (processLock) {
            if (process == null || !process.isAlive()) return false;
            interruptRequested = true;
            killTree(process);
            return true;
        }
    }

    /** 돌고 있는 프로세스를 끊고 대화를 잊는다. 취소(/v1/cancel)와 정리가 부른다. */
    public void close() {
        closed = true;
        synchronized (processLock) {
            if (process != null) killTree(process);
        }
        threadId = null;
    }

    /** npm 의 codex 는 실제 실행 파일을 자식으로 띄운다. 자식까지 끊어야 프로세스가 남지 않는다. */
    static void killTree(Process p) {
        List<ProcessHandle> children = p.descendants().toList();
        children.forEach(ProcessHandle::destroyForcibly);
        p.destroyForcibly();
    }

    private static int awaitExit(Process p) {
        try {
            if (p.waitFor(10, TimeUnit.SECONDS)) return p.exitValue();
            killTree(p);
            return p.waitFor(5, TimeUnit.SECONDS) ? p.exitValue() : -1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            killTree(p);
            return -1;
        }
    }

    private static void joinQuietly(Thread t) {
        try {
            t.join(5000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void drain(Process p, BlockingQueue<Object> lines) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) lines.offer(trimmed);
            }
        } catch (IOException e) {
            log.debug("codex stdout closed (run={}): {}", runId, e.getMessage());
        } finally {
            lines.offer(EOF);
        }
    }

    private void drainStderr(Process p, Deque<String> tail) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                log.debug("codex stderr (run={}): {}", runId, line);
                if (line.isBlank()) continue;
                synchronized (tail) {
                    tail.addLast(line.trim());
                    while (tail.size() > STDERR_TAIL_LINES) tail.removeFirst();
                }
            }
        } catch (IOException e) {
            log.debug("codex stderr closed (run={}): {}", runId, e.getMessage());
        }
    }

    public void lease() { leases.incrementAndGet(); }
    public void unlease() { leases.decrementAndGet(); }
    public boolean isLeased() { return leases.get() > 0; }
    public boolean isClosed() { return closed; }
    public boolean isRunning() {
        synchronized (processLock) {
            return process != null && process.isAlive();
        }
    }
    public long lastActivityMs() { return lastActivityMs; }
    public String threadId() { return threadId; }
    public String model() { return model; }
    public String configDir() { return configDir; }
}
