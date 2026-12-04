package com.platform.runner.codexcli;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CR-219 TC-CODEX-018. 문구는 우진비드 실행기 기록(2026-12-01 ~ 12-04, 실행기 시간대 UTC)에 남은 Codex 0.169.0 원문이다.
 */
class CodexUsageLimitResetTest {

    private static final String LIMIT = "You’ve hit your usage limit. Upgrade to Pro (https://chatgpt.com/explore/pro),"
            + " visit https://chatgpt.com/settings/usage to purchase more credits or try again at ";

    private static Clock utc(String at) {
        return Clock.fixed(Instant.parse(at), ZoneOffset.UTC);
    }

    private static String failure(String codexMessage, Clock clock) {
        CodexEventReader reader = new CodexEventReader(null, clock);
        reader.accept(Map.of("type", "turn.failed", "error", Map.of("message", codexMessage)));
        return reader.failureMessage(1, "");
    }

    @Test
    void real_codex_messages_fill_resets_at_in_runner_zone() {
        assertThat(failure(LIMIT + "12:43 PM.", utc("2026-12-03T12:03:35Z")))
                .isEqualTo("cli_account_limited:resets_at=1796301780:type=usage_limit:codex turn failed: "
                        + LIMIT + "12:43 PM.");
        assertThat(failure(LIMIT + "4:56 AM.", utc("2026-12-04T00:08:20Z")))
                .startsWith("cli_account_limited:resets_at=1796360160:type=usage_limit:");
        assertThat(failure(LIMIT + "Dec 2nd, 2026 1:33 AM.", utc("2026-12-01T21:03:15Z")))
                .startsWith("cli_account_limited:resets_at=1796175180:type=usage_limit:");
    }

    @Test
    void time_only_message_is_that_time_on_the_runner_date() {
        // 서울 시간대 실행기에서 Codex 는 서울 시각으로 쓴다. 12:43 KST 는 03:43 UTC 다.
        Clock seoul = Clock.fixed(Instant.parse("2026-12-03T03:03:35Z"), ZoneId.of("Asia/Seoul"));
        assertThat(CodexEventReader.retryAtEpochSecond(LIMIT + "12:43 PM.", seoul)).isEqualTo(1796269380L);

        // Codex 의 retry_suffix 는 문장 첫머리라 대문자로 시작한다.
        assertThat(CodexEventReader.retryAtEpochSecond("Usage limit reached. Try again at 12:05 AM.",
                utc("2026-12-03T00:01:00Z"))).isEqualTo(Instant.parse("2026-12-03T00:05:00Z").getEpochSecond());
    }

    @Test
    void dated_message_reads_ordinal_day_suffixes() {
        Clock now = utc("2026-12-01T21:03:15Z");
        assertThat(CodexEventReader.retryAtEpochSecond("try again at Jan 1st, 2027 12:00 AM.", now))
                .isEqualTo(Instant.parse("2027-01-01T00:00:00Z").getEpochSecond());
        assertThat(CodexEventReader.retryAtEpochSecond("try again at Dec 11th, 2026 11:59 PM.", now))
                .isEqualTo(Instant.parse("2026-12-11T23:59:00Z").getEpochSecond());
        assertThat(CodexEventReader.retryAtEpochSecond("try again at Dec 23rd, 2026 9:07 AM.", now))
                .isEqualTo(Instant.parse("2026-12-23T09:07:00Z").getEpochSecond());
    }

    @Test
    void unreadable_time_keeps_head_empty_and_message_as_is() {
        Clock now = utc("2026-12-03T12:03:35Z");
        for (String tail : new String[]{"later.", "noon.", "Foo 2nd, 2026 1:33 AM.", "Feb 30th, 2027 1:00 AM.", "13:05 PM."}) {
            String message = "You’ve hit your usage limit. Try again " + (tail.equals("later.") ? "" : "at ") + tail;
            assertThat(failure(message, now))
                    .isEqualTo("cli_account_limited:resets_at=:type=usage_limit:codex turn failed: " + message);
        }
    }

    @Test
    void time_without_usage_limit_is_not_a_limit_head() {
        assertThat(failure("server busy, try again at 12:43 PM.", utc("2026-12-03T12:03:35Z")))
                .isEqualTo("codex turn failed: server busy, try again at 12:43 PM.");
    }
}
