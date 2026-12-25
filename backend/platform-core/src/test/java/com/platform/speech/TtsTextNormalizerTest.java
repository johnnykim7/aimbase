package com.platform.speech;

import com.platform.speech.TtsTextNormalizer.Pronunciation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CR-165: 날짜·시각을 읽는 말로 바꾸기(BIZ-137, TC-TTS-201 ~ 210, 224, 225).
 * CR-261: 발음 사전과 숫자 뒤의 "건"(BIZ-395, BIZ-396, TC-TTS-259 ~ 266).
 */
class TtsTextNormalizerTest {

    private static final List<Pronunciation> THREE_PL = List.of(new Pronunciation("3PL", "쓰리피엘"));

    @ParameterizedTest(name = "{0}")
    @DisplayName("TC-TTS-201 날짜 세 모양")
    @ValueSource(strings = {"2026-10-31", "2026.10.31", "2026/10/31"})
    void convertsThreeDateShapes(String date) {
        assertThat(TtsTextNormalizer.normalize("회의는 " + date + " 입니다"))
                .isEqualTo("회의는 2026년 10월 31일 입니다");
    }

    @Test
    @DisplayName("TC-TTS-202 앞의 0 을 뺀다")
    void dropsLeadingZeros() {
        assertThat(TtsTextNormalizer.normalize("2026-01-05")).isEqualTo("2026년 1월 5일");
    }

    @ParameterizedTest(name = "{0} = {1}")
    @DisplayName("TC-TTS-203 ~ 205 오전, 오후, 0시, 12시, 초")
    @CsvSource({
            "09:05, 오전 9시 5분",
            "9:05, 오전 9시 5분",
            "14:00, 오후 2시",
            "23:59, 오후 11시 59분",
            "00:30, 오전 0시 30분",
            "12:00, 오후 12시",
            "14:00:30, 오후 2시 0분 30초",
            "14:30:00, 오후 2시 30분",
    })
    void convertsTimes(String time, String spoken) {
        assertThat(TtsTextNormalizer.normalize(time)).isEqualTo(spoken);
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("TC-TTS-206 날짜와 시각을 같이 바꾼다")
    @ValueSource(strings = {"2026-10-31 14:00", "2026-10-31T14:00"})
    void convertsDateWithTime(String value) {
        assertThat(TtsTextNormalizer.normalize(value + "에 시작")).isEqualTo("2026년 10월 31일 오후 2시에 시작");
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("TC-TTS-207 ~ 209 없는 날짜·시각, 숫자가 더 붙음, 비율, 전화번호, 두 자리 연도는 그대로")
    @ValueSource(strings = {
            "2026-13-01", "2026-02-30", "25:00", "14:60",
            "12026-10-31", "14:000",
            "16:9", "010-1234-5678", "26.10.31"})
    void keepsValuesThatAreNotDatesOrTimes(String value) {
        String text = "값 " + value + " 끝";
        assertThat(TtsTextNormalizer.normalize(text)).isEqualTo(text);
    }

    @ParameterizedTest(name = "{0} = {1}")
    @DisplayName("TC-TTS-224 글쓴이가 붙인 오전, 오후는 한 번만 읽는다")
    @CsvSource({
            "오후 2:30, 오후 2시 30분",
            "오전 9:05, 오전 9시 5분",
            "오후2:30, 오후 2시 30분",
            "오후 14:30, 오후 2시 30분",
            "오후 12:00, 오후 12시",
            "2026-11-07 오후 2:30, 2026년 11월 7일 오후 2시 30분",
            "'오후 3:00, 9:00', '오후 3시, 오전 9시'",
    })
    void readsWriterMeridiemOnce(String text, String spoken) {
        assertThat(TtsTextNormalizer.normalize(text)).isEqualTo(spoken);
    }

    @ParameterizedTest(name = "{0} = {1}")
    @DisplayName("TC-TTS-225 물결, 붙임표로 이은 날짜·시각은 부터, 까지로 읽는다")
    @CsvSource({
            "오후 3:00~5:00 입니다, 오후 3시부터 오후 5시까지 입니다",
            "오후 3:00 - 5:00, 오후 3시부터 오후 5시까지",
            "14:00~16:00, 오후 2시부터 오후 4시까지",
            "11:30～13:00, 오전 11시 30분부터 오후 1시까지",
            "오후 3:00~5:00까지, 오후 3시부터 오후 5시까지",
            "2026-11-07~2026-11-10, 2026년 11월 7일부터 2026년 11월 10일까지",
            "2026.11.07 ~ 2026.11.10, 2026년 11월 7일부터 2026년 11월 10일까지",
            "2026-11-07 09:00~2026-11-07 18:00, 2026년 11월 7일 오전 9시부터 2026년 11월 7일 오후 6시까지",
    })
    void readsRangesWithButeoKkaji(String text, String spoken) {
        assertThat(TtsTextNormalizer.normalize(text)).isEqualTo(spoken);
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("TC-TTS-225 날짜·시각이 아닌 값 사이의 물결은 그대로")
    @ValueSource(strings = {"16:9 ~ 4:3", "010-1234-5678"})
    void keepsTildeBetweenOtherValues(String value) {
        String text = "값 " + value + " 끝";
        assertThat(TtsTextNormalizer.normalize(text)).isEqualTo(text);
    }

    @Test
    @DisplayName("TC-TTS-224 오전에 13시 이후가 붙으면 어느 쪽인지 몰라 그대로 둔다")
    void keepsConflictingMeridiem() {
        assertThat(TtsTextNormalizer.normalize("값 오전 14:00 끝")).isEqualTo("값 오전 14:00 끝");
    }

    @Test
    @DisplayName("날짜는 맞고 시각이 없는 값이면 날짜만 바꾼다")
    void convertsOnlyDateWhenTimeIsInvalid() {
        assertThat(TtsTextNormalizer.normalize("2026-10-31 25:00")).isEqualTo("2026년 10월 31일 25:00");
    }

    @Test
    @DisplayName("TC-TTS-210 한 글에 여럿, 날짜와 시각 말고는 그대로")
    void convertsOnlyDatesAndTimesInBriefing() {
        String text = "오늘 2026-10-31 09:30 주간 회의에서 12억 4천만 원 매출과 8.5% 성장을 보고했습니다.\n"
                + "다음 회의는 2026.11.07 14:00, 참석 3건, 화면 비율 16:9 입니다.";

        assertThat(TtsTextNormalizer.normalize(text)).isEqualTo(
                "오늘 2026년 10월 31일 오전 9시 30분 주간 회의에서 12억 4천만 원 매출과 8.5% 성장을 보고했습니다.\n"
                        + "다음 회의는 2026년 11월 7일 오후 2시, 참석 3건, 화면 비율 16:9 입니다.");
    }

    @Test
    void keepsNullAndEmpty() {
        assertThat(TtsTextNormalizer.normalize(null)).isNull();
        assertThat(TtsTextNormalizer.normalize("")).isEmpty();
    }

    @ParameterizedTest(name = "TC-TTS-259 {0}")
    @CsvSource(delimiter = '|', value = {
            "월 9,000건을 가정|월 9,000껀을 가정",
            "3000건|3000껀",
            "3~5건|3~5껀",
            "3건, 5건.|3껀, 5껀.",
            "3건입니다|3껀입니다",
            "3건이었습니다|3껀이었습니다",
            "3건까지는 무료|3껀까지는 무료",
            "3건 이상|3껀 이상",
            "3건이상|3껀이상"})
    void 숫자_뒤의_건을_껀으로_읽는다(String text, String spoken) {
        assertThat(TtsTextNormalizer.normalize(text, List.of(), count -> true)).isEqualTo(spoken);
    }

    @Test
    @DisplayName("TC-TTS-259 정한 범위의 수만 바꾼다")
    void 정한_범위의_수만_바꾼다() {
        assertThat(TtsTextNormalizer.normalize("5건, 10건, 9,000건, 1.5건", List.of(), count -> count >= 10))
                .isEqualTo("5건, 10껀, 9,000껀, 1.5건");
    }

    @ParameterizedTest(name = "TC-TTS-260 {0}")
    @ValueSource(strings = {"3000건물", "2건강", "3건설", "3건의서", "조건 3", "이 건은", "사건은"})
    void 다른_낱말의_건은_그대로_둔다(String text) {
        assertThat(TtsTextNormalizer.normalize(text, List.of(), count -> true)).isEqualTo(text);
    }

    @ParameterizedTest(name = "TC-TTS-261 {0}")
    @CsvSource(delimiter = '|', value = {
            "3PL은 상담 단계입니다|쓰리피엘은 상담 단계입니다",
            "3pl 건|쓰리피엘 건",
            "(3PL)|(쓰리피엘)",
            "2026-10-31 3PL 3건|2026년 10월 31일 쓰리피엘 3건"})
    void 발음_사전의_표기를_발음으로_바꾼다(String text, String spoken) {
        assertThat(TtsTextNormalizer.normalize(text, THREE_PL)).isEqualTo(spoken);
    }

    @ParameterizedTest(name = "TC-TTS-262 {0}")
    @ValueSource(strings = {"13PL", "1.3PL", "3PLUS", "A3PL", "3PL2"})
    void 앞뒤에_영문이나_숫자가_붙으면_그대로_둔다(String text) {
        assertThat(TtsTextNormalizer.normalize(text, THREE_PL)).isEqualTo(text);
    }

    @Test
    @DisplayName("TC-TTS-262 한글 표기는 조사만 붙은 것을 바꾼다")
    void 한글_표기의_앞뒤() {
        List<Pronunciation> dictionary = List.of(new Pronunciation("부메랑", "부메랭"));
        assertThat(TtsTextNormalizer.normalize("부메랑은 부메랑에서도 부메랑", dictionary)).isEqualTo("부메랭은 부메랭에서도 부메랭");
        assertThat(TtsTextNormalizer.normalize("새부메랑 부메랑센터", dictionary)).isEqualTo("새부메랑 부메랑센터");
    }

    @Test
    @DisplayName("TC-TTS-263 긴 표기를 먼저 바꾼다")
    void 긴_표기_먼저() {
        assertThat(TtsTextNormalizer.normalize("3PL센터와 3PL", List.of(
                new Pronunciation("3PL", "쓰리피엘"), new Pronunciation("3PL센터", "물류센터"))))
                .isEqualTo("물류센터와 쓰리피엘");
    }

    @Test
    @DisplayName("TC-TTS-264 바꾼 결과를 다시 바꾸지 않는다")
    void 다시_바꾸지_않는다() {
        assertThat(TtsTextNormalizer.normalize("A", List.of(
                new Pronunciation("A", "B"), new Pronunciation("B", "C")))).isEqualTo("B");
    }

    @Test
    @DisplayName("TC-TTS-265 특수 글자는 글자 그대로 다룬다")
    void 특수_글자() {
        assertThat(TtsTextNormalizer.normalize("C++ 과 A.B, AxB", List.of(
                new Pronunciation("C++", "$1\\\\"), new Pronunciation("A.B", "에이비"))))
                .isEqualTo("$1\\\\ 과 에이비, AxB");
    }

    @Test
    @DisplayName("TC-TTS-266 등록한 발음이 없으면 날짜만 바꾼다")
    void 등록한_발음이_없음() {
        assertThat(TtsTextNormalizer.normalize("3PL 2026-10-31", List.of())).isEqualTo("3PL 2026년 10월 31일");
    }
}
