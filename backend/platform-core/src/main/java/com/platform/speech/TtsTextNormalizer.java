package com.platform.speech;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * CR-165: 음성 합성 전에 글의 날짜와 시각을 읽는 말로 바꾼다(BIZ-137).
 *
 * <p>복제 목소리 엔진은 {@code 2026-10-31} 을 숫자 하나씩 읽거나 {@code 14:00} 을 "십사 공공" 으로 읽는다.
 * 금액, 백분율 같은 다른 숫자는 엔진이 맞게 읽어 건드리지 않는다.
 *
 * <p>날짜는 네 자리 연도만 본다. 두 자리 연도({@code 26.10.31})는 소수나 판번호와 가릴 수 없다.
 * 시각은 분이 두 자리인 것만 본다. {@code 16:9} 같은 비율을 시각으로 읽지 않기 위해서다.
 *
 * <p>CR-261: 회사가 발음 사전에 등록한 표기(BIZ-396)와 숫자 뒤의 "건"(BIZ-395)도 바꾼다.
 */
public final class TtsTextNormalizer {

    private static final String TIME = "(\\d{1,2}):(\\d{2})(?::(\\d{2}))?";
    private static final String AM = "오전";
    private static final String PM = "오후";

    /** 날짜 뒤에 공백이나 T 로 시각이 붙으면 같이 바꾼다. 구분자는 세 칸이 같아야 한다. */
    private static final Pattern DATE = Pattern.compile(
            "(?<!\\d)(\\d{4})([-./])(\\d{1,2})\\2(\\d{1,2})(?:[ T]" + TIME + ")?(?!\\d)");

    /** 글쓴이가 앞에 붙인 오전, 오후도 같이 잡는다. 그대로 두면 "오후 오후 2시" 로 두 번 읽힌다. */
    private static final Pattern STANDALONE_TIME = Pattern.compile(
            "(?:(" + AM + "|" + PM + ")\\s*)?(?<!\\d)(?<!\\d:)" + TIME + "(?!\\d)(?!:\\d)");

    /** "오후 3:00~5:00" 의 뒤 시각은 앞의 오전, 오후를 잇는다. */
    private static final Pattern RANGE_GAP = Pattern.compile("\\s*[~～\\-]\\s*");

    private static final String SPOKEN_TIME = "(?:" + AM + "|" + PM + ") \\d{1,2}시(?: \\d{1,2}분)?(?: \\d{1,2}초)?";
    private static final String SPOKEN_DATE = "\\d{4}년 \\d{1,2}월 \\d{1,2}일(?: " + SPOKEN_TIME + ")?";
    private static final String SPOKEN = "(" + SPOKEN_DATE + "|" + SPOKEN_TIME + ")";

    /** 엔진이 물결과 붙임표를 읽지 않아 "오후 3시 오후 5시" 로 들린다. 바꾼 말 둘 사이면 "부터, 까지" 로 읽는다. */
    private static final Pattern SPOKEN_RANGE = Pattern.compile(SPOKEN + "\\s*[~～\\-]\\s*" + SPOKEN + "(까지)?");

    private static final String HANGUL = "[가-힣]";
    private static final String PARTICLE = "(?:은|는|이|가|을|를|의|에|에서|에게|과|와|로|으로|만|도|씩|당|까지|부터|마다|보다|처럼"
            + "|나|이나|랑|이랑|하고|이고|이며|이다|입니다)(?:은|는|이|가|을|를|의|도|만)?";

    /** 한글로 끝나는 말 뒤에 다른 낱말이 이어지면 같은 말이 아니다. 조사만 붙은 것은 같은 말이다. */
    private static final String WORD_END = "(?=(?:" + PARTICLE + ")?(?!" + HANGUL + "))";

    /** "3건물", "2건강" 은 그대로 둔다. "건이었습니다", "건인데" 처럼 활용한 말은 끝까지 열어 둔다. */
    private static final Pattern COUNTED_CASES = Pattern.compile(
            "(?<!\\d)(?<!\\d[.,])(\\d[\\d,]{0,20})건(?=(?:" + PARTICLE + "|(?:이|인|입|일)" + HANGUL + "*|째|쯤|가량|정도|이상|이하|미만|초과|중)?(?!["
                    + "가-힣A-Za-z0-9]))");

    /** "껀" 으로 읽을 수의 범위. 사용자가 견본을 듣고 정하기 전에는 아무 수도 바꾸지 않는다(CR-261). */
    private static final LongPredicate TENSE_COUNTS = count -> false;

    /** 발음 사전의 한 줄. 표기를 만나면 발음으로 바꾼다. */
    public record Pronunciation(String term, String spoken) {}

    private TtsTextNormalizer() {}

    public static String normalize(String text) {
        return normalize(text, List.of());
    }

    public static String normalize(String text, List<Pronunciation> pronunciations) {
        return normalize(text, pronunciations, TENSE_COUNTS);
    }

    static String normalize(String text, List<Pronunciation> pronunciations, LongPredicate tenseCounts) {
        if (text == null || text.isEmpty()) return text;
        String spoken = readRanges(replaceTimes(replaceDates(replaceTerms(text, pronunciations))));
        return COUNTED_CASES.matcher(spoken).replaceAll(m -> {
            String digits = m.group(1).replace(",", "");
            return digits.length() < 19 && tenseCounts.test(Long.parseLong(digits)) ? m.group(1) + "껀" : m.group();
        });
    }

    /** 한 번에 훑어 바꾼 결과를 다른 표기로 다시 바꾸지 않는다. 긴 표기를 먼저 견준다. */
    private static String replaceTerms(String text, List<Pronunciation> pronunciations) {
        if (pronunciations.isEmpty()) return text;
        Map<String, String> spokenByTerm = new HashMap<>();
        pronunciations.forEach(p -> spokenByTerm.put(p.term().toLowerCase(Locale.ROOT), p.spoken()));
        String alternatives = spokenByTerm.keySet().stream()
                .sorted((a, b) -> b.length() - a.length())
                .map(TtsTextNormalizer::bounded)
                .collect(Collectors.joining("|"));
        return Pattern.compile(alternatives, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(text)
                .replaceAll(m -> Matcher.quoteReplacement(spokenByTerm.get(m.group().toLowerCase(Locale.ROOT))));
    }

    private static String bounded(String term) {
        char first = term.charAt(0);
        char last = term.charAt(term.length() - 1);
        String before = "";
        if (isAsciiAlnum(first)) before = "(?<![A-Za-z0-9])";
        // "1.3PL" 과 "1,3PL" 의 3 은 앞 숫자의 일부다.
        if (isDigit(first)) before += "(?<!\\d[.,])";
        if (isHangul(first)) before = "(?<!" + HANGUL + ")";
        String after = "";
        if (isAsciiAlnum(last)) after = "(?![A-Za-z0-9])";
        if (isDigit(last)) after += "(?![.,]\\d)";
        if (isHangul(last)) after = WORD_END;
        return before + Pattern.quote(term) + after;
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isAsciiAlnum(char c) {
        return isDigit(c) || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private static boolean isHangul(char c) {
        return c >= '가' && c <= '힣';
    }

    private static String readRanges(String text) {
        return SPOKEN_RANGE.matcher(text).replaceAll("$1부터 $2까지");
    }

    private static String replaceDates(String text) {
        Matcher m = DATE.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String date = spokenDate(m.group(1), m.group(3), m.group(4));
            String replacement;
            if (date == null) {
                replacement = m.group();
            } else if (m.group(5) == null) {
                replacement = date;
            } else {
                String time = spokenTime(null, m.group(5), m.group(6), m.group(7));
                // 시각이 없는 값이면 날짜만 바꾸고 뒤의 글자는 그대로 둔다.
                replacement = time != null
                        ? date + " " + time
                        : date + m.group().substring(m.end(4) - m.start());
            }
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String replaceTimes(String text) {
        Matcher m = STANDALONE_TIME.matcher(text);
        StringBuilder out = new StringBuilder();
        String lastMeridiem = null;
        int lastEnd = -1;
        while (m.find()) {
            String meridiem = m.group(1);
            if (meridiem == null && lastMeridiem != null
                    && RANGE_GAP.matcher(text.substring(lastEnd, m.start())).matches()) {
                meridiem = lastMeridiem;
            }
            String time = spokenTime(meridiem, m.group(2), m.group(3), m.group(4));
            m.appendReplacement(out, Matcher.quoteReplacement(time != null ? time : m.group()));
            lastMeridiem = time != null ? meridiem : null;
            lastEnd = m.end();
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String spokenDate(String year, String month, String day) {
        int y = Integer.parseInt(year);
        int mo = Integer.parseInt(month);
        int d = Integer.parseInt(day);
        try {
            LocalDate.of(y, mo, d);
        } catch (DateTimeException e) {
            return null;
        }
        return y + "년 " + mo + "월 " + d + "일";
    }

    /** meridiem 은 글쓴이가 붙인 오전, 오후. 없으면 24시 표기로 보고 정한다. */
    private static String spokenTime(String meridiem, String hour, String minute, String second) {
        int h = Integer.parseInt(hour);
        int mi = Integer.parseInt(minute);
        int s = second != null ? Integer.parseInt(second) : 0;
        if (h > 23 || mi > 59 || s > 59) return null;
        // "오전 14:00" 은 어느 쪽이 맞는지 알 수 없어 글을 그대로 둔다.
        if (AM.equals(meridiem) && h > 12) return null;

        StringBuilder sb = new StringBuilder();
        if (meridiem != null) {
            sb.append(meridiem).append(' ').append(h > 12 ? h - 12 : h).append("시");
        } else if (h < 12) {
            sb.append(AM).append(' ').append(h).append("시");
        } else {
            sb.append(PM).append(' ').append(h == 12 ? 12 : h - 12).append("시");
        }
        if (mi > 0 || s > 0) sb.append(' ').append(mi).append("분");
        if (s > 0) sb.append(' ').append(s).append("초");
        return sb.toString();
    }
}
