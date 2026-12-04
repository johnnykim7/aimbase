package com.platform.runner.codexcli;

import com.platform.llm.model.LLMStreamChunk;
import com.platform.llm.model.ObservedToolEvent;
import com.platform.llm.model.TokenUsage;
import com.platform.runner.claudecli.ClaudeCliWorker;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CR-210: {@code codex exec --json} 이 한 줄씩 내는 사건을 읽어 한 턴의 결과를 모은다.
 *
 * <p>성공은 {@code turn.completed} 를 받고 {@code turn.failed} 가 없는 턴뿐이다(CR-112 성공 둔갑 막기).
 * 턴의 답은 마지막 {@code agent_message} 다. 앞 글은 도구를 부르기 전의 진행 안내라 답에 넣지 않는다.
 */
public final class CodexEventReader {

    /** Codex 구독 한도 문구. 이 글이 실패 사유에 있으면 CR-161 한도 머리로 바꾼다(BIZ-128). */
    private static final List<String> USAGE_LIMIT_MARKS = List.of("usage limit", "out of credits");
    static final String USAGE_LIMIT_HEAD = usageLimitHead("");
    /**
     * CR-219: Codex 0.169.0 format_retry_timestamp 의 두 형식. 같은 날이면 {@code 12:43 PM}, 다른 날이면
     * {@code Dec 2nd, 2026 1:33 AM} 이고 Codex 프로세스의 로컬 시간대로 분까지 쓴다.
     */
    private static final Pattern RETRY_AT = Pattern.compile(
            "try again at (?:([a-z]{3}) (\\d{1,2})(?:st|nd|rd|th), (\\d{4}) )?(\\d{1,2}):(\\d{2}) ([ap]m)",
            Pattern.CASE_INSENSITIVE);
    private static final List<String> MONTHS =
            List.of("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec");

    private final Consumer<LLMStreamChunk.ObservedTool> observeConsumer;
    /** 실행기 JVM 시간대. Codex 는 실행기가 띄운 자식 프로세스라 같은 TZ, /etc/localtime 으로 시각을 쓴다. */
    private final Clock clock;
    private final Map<String, Pending> pending = new LinkedHashMap<>();
    private final List<ObservedToolEvent> observed = new ArrayList<>();

    private String threadId;
    private String answer = "";
    private TokenUsage usage = new TokenUsage(0, 0);
    private boolean completed;
    private String turnFailure;
    private String lastError;
    private int toolCalls;

    private record Pending(String tool, Map<String, Object> input, long startMs) {}

    public CodexEventReader(Consumer<LLMStreamChunk.ObservedTool> observeConsumer) {
        this(observeConsumer, Clock.systemDefaultZone());
    }

    CodexEventReader(Consumer<LLMStreamChunk.ObservedTool> observeConsumer, Clock clock) {
        this.observeConsumer = observeConsumer;
        this.clock = clock;
    }

    @SuppressWarnings("unchecked")
    public void accept(Map<String, Object> event) {
        if (event == null || !(event.get("type") instanceof String type)) return;
        switch (type) {
            case "thread.started" -> {
                if (event.get("thread_id") instanceof String id && !id.isBlank()) threadId = id;
            }
            case "item.started" -> {
                if (event.get("item") instanceof Map<?, ?> item) itemStarted((Map<String, Object>) item);
            }
            case "item.completed" -> {
                if (event.get("item") instanceof Map<?, ?> item) itemCompleted((Map<String, Object>) item);
            }
            case "turn.completed" -> {
                completed = true;
                if (event.get("usage") instanceof Map<?, ?> u) usage = usage(u);
            }
            case "turn.failed" -> {
                Object message = event.get("error") instanceof Map<?, ?> err ? err.get("message") : null;
                turnFailure = message != null ? message.toString() : "turn.failed";
            }
            case "error" -> {
                if (event.get("message") != null) lastError = event.get("message").toString();
            }
            default -> { }
        }
    }

    private void itemStarted(Map<String, Object> item) {
        if (!"mcp_tool_call".equals(item.get("type")) || !(item.get("id") instanceof String id)) return;
        if (pending.containsKey(id)) return;
        String tool = str(item.get("tool"));
        Map<String, Object> input = arguments(item);
        pending.put(id, new Pending(tool, input, System.currentTimeMillis()));
        toolCalls++;
        if (observeConsumer != null) {
            observeConsumer.accept(new LLMStreamChunk.ObservedTool(id, tool, input, null, null));
        }
    }

    private void itemCompleted(Map<String, Object> item) {
        String kind = str(item.get("type"));
        if ("agent_message".equals(kind)) {
            answer = item.get("text") != null ? item.get("text").toString() : "";
        } else if ("mcp_tool_call".equals(kind)) {
            String id = str(item.get("id"));
            Pending p = id != null ? pending.remove(id) : null;
            if (p == null) {
                // item.started 없이 끝만 온 호출도 기록한다.
                p = new Pending(str(item.get("tool")), arguments(item), System.currentTimeMillis());
                toolCalls++;
            }
            String output = toolOutput(item);
            long durationMs = System.currentTimeMillis() - p.startMs();
            observed.add(new ObservedToolEvent(p.tool(), p.input(), output, durationMs));
            if (observeConsumer != null) {
                observeConsumer.accept(new LLMStreamChunk.ObservedTool(id, p.tool(), p.input(), output, durationMs));
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> arguments(Map<String, Object> item) {
        return item.get("arguments") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    /** 결과 글 조각을 잇는다. 결과 없이 오류로 끝난 호출은 오류 문구를 결과로 본다. */
    private static String toolOutput(Map<String, Object> item) {
        StringBuilder sb = new StringBuilder();
        if (item.get("result") instanceof Map<?, ?> result && result.get("content") instanceof List<?> blocks) {
            for (Object b : blocks) {
                if (b instanceof Map<?, ?> block && "text".equals(block.get("type")) && block.get("text") != null) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(block.get("text"));
                }
            }
        }
        if (sb.length() == 0 && item.get("error") != null) {
            Object err = item.get("error");
            Object message = err instanceof Map<?, ?> m ? m.get("message") : err;
            return "error: " + message;
        }
        return sb.toString();
    }

    /**
     * Codex 의 input_tokens 는 캐시에서 읽은 토큰을 포함한다. 서버 api 의 토큰 칸은 Anthropic 기준(캐시 읽기 제외)이라 뺀다.
     */
    private static TokenUsage usage(Map<?, ?> u) {
        int input = asInt(u.get("input_tokens"));
        int cached = asInt(u.get("cached_input_tokens"));
        int cacheWrite = asInt(u.get("cache_write_input_tokens"));
        int output = asInt(u.get("output_tokens"));
        return new TokenUsage(Math.max(input - cached, 0), output, cacheWrite, cached);
    }

    /** 턴이 성공했는가. 종료 코드는 호출자가 따로 본다. */
    public boolean succeeded() {
        return completed && turnFailure == null;
    }

    /**
     * 실패 사유. Codex 가 남긴 실패 문구를 먼저 쓰고, 없으면 표준오류 끝부분을 싣는다.
     * 구독 한도 문구가 있으면 한도 머리를 붙인다.
     */
    public String failureMessage(int exitCode, String stderrTail) {
        String detail;
        if (turnFailure != null) {
            detail = "codex turn failed: " + turnFailure;
        } else if (!completed) {
            String cause = lastError != null ? lastError : (stderrTail == null || stderrTail.isBlank() ? "(no output)" : stderrTail);
            detail = "codex exited without turn.completed (code=" + exitCode + "): " + cause;
        } else {
            detail = "codex exited with code " + exitCode + (lastError != null ? ": " + lastError : "");
        }
        // 한도 문구가 표준오류에만 남는 경우가 있어, 본문에 없을 때만 표준오류를 덧붙여 판정한다.
        if (!hasUsageLimit(detail) && hasUsageLimit(stderrTail)) detail += " | stderr: " + stderrTail;
        return withUsageLimitHead(detail, clock);
    }

    static String withUsageLimitHead(String failure, Clock clock) {
        if (!hasUsageLimit(failure)) return failure;
        Long resetsAt = retryAtEpochSecond(failure, clock);
        return usageLimitHead(resetsAt != null ? resetsAt.toString() : "") + failure;
    }

    private static String usageLimitHead(String resetsAt) {
        return ClaudeCliWorker.ACCOUNT_LIMITED_PREFIX + "resets_at=" + resetsAt + ":type=usage_limit:";
    }

    /**
     * CR-219: 한도 문구의 {@code try again at <시각>} 을 epoch 초로 읽는다. 시각만 있는 형식은 Codex 가 같은 날일 때만
     * 쓰므로 실행기의 오늘 날짜로 본다. 형식이 다르거나 달 이름을 모르거나 없는 날짜면 null 이다.
     */
    static Long retryAtEpochSecond(String text, Clock clock) {
        if (text == null) return null;
        Matcher m = RETRY_AT.matcher(text);
        if (!m.find()) return null;
        try {
            LocalDate date;
            if (m.group(1) != null) {
                int month = MONTHS.indexOf(m.group(1).toLowerCase(Locale.ROOT)) + 1;
                if (month == 0) return null;
                date = LocalDate.of(Integer.parseInt(m.group(3)), month, Integer.parseInt(m.group(2)));
            } else {
                date = LocalDate.now(clock);
            }
            int hour12 = Integer.parseInt(m.group(4));
            if (hour12 < 1 || hour12 > 12) return null;
            int hour = hour12 % 12 + ("pm".equalsIgnoreCase(m.group(6)) ? 12 : 0);
            LocalTime time = LocalTime.of(hour, Integer.parseInt(m.group(5)));
            return LocalDateTime.of(date, time).atZone(clock.getZone()).toEpochSecond();
        } catch (DateTimeException e) {
            return null;
        }
    }

    static boolean hasUsageLimit(String text) {
        if (text == null) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        return USAGE_LIMIT_MARKS.stream().anyMatch(lower::contains);
    }

    /** 끝을 받지 못한 도구 호출도 입력만이라도 관찰에 남긴다. */
    public List<ObservedToolEvent> observedTools() {
        List<ObservedToolEvent> all = new ArrayList<>(observed);
        for (Pending p : pending.values()) all.add(new ObservedToolEvent(p.tool(), p.input(), null, null));
        return all;
    }

    public String threadId() { return threadId; }
    public String answer() { return answer; }
    public TokenUsage usage() { return usage; }
    public int toolCalls() { return toolCalls; }

    private static String str(Object o) {
        return o != null ? o.toString() : null;
    }

    private static int asInt(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }
}
