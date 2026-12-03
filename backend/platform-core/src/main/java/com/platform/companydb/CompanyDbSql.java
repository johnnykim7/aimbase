package com.platform.companydb;

import java.util.regex.Pattern;

/**
 * CR-215: company_db_query 가 받는 SQL 한 문장 검사(BIZ-318). data_query 와 같은 규칙이다(BIZ-222).
 *
 * <p>끝의 {@code ;} 하나만 떼고 남은 글에 {@code ;} 가 있으면 거절한다. 문장이 둘이면 두 번째 문장이 읽기 전용
 * 트랜잭션을 끝내고 쓰기 트랜잭션을 열 수 있어서다. 따옴표 안의 {@code ;} 도 거절하는 대신 규칙을 단순하게 둔다.
 */
public final class CompanyDbSql {

    private static final Pattern STATEMENT_HEAD = Pattern.compile("(?is)^(SELECT|WITH)\\b.*");

    private CompanyDbSql() {
    }

    public static String normalize(String sql) {
        if (sql == null || sql.isBlank()) throw new Rejected("sql is required");
        String s = sql.strip();
        if (s.endsWith(";")) s = s.substring(0, s.length() - 1).strip();
        if (s.contains(";")) throw new Rejected("only one statement is allowed");
        if (!STATEMENT_HEAD.matcher(s).matches()) throw new Rejected("only a SELECT or WITH statement is allowed");
        return s;
    }

    public static class Rejected extends IllegalArgumentException {
        public Rejected(String message) {
            super(message);
        }
    }
}
