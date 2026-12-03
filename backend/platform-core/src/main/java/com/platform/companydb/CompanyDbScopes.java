package com.platform.companydb;

import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CR-215: 워크플로우 단계가 연 회사 시스템 DB 조회 범위(BIZ-318).
 *
 * <p>LLM_CALL 단계가 실행되는 동안만 열려 있다. CLI 가 통로 aimbase-data 로 company_db_query 를 부르면 서버는
 * 머리글의 run 번호로 이 범위를 찾는다. 같은 run 의 단계가 동시에 열면 합친다. 테넌트를 열쇠에 넣어 다른 테넌트
 * 키로 들어온 호출은 같은 run 번호를 대도 범위를 찾지 못한다.
 */
@Component
public class CompanyDbScopes {

    /** 테넌트와 run 번호 열쇠마다, 단계 번호별로 연 연결. */
    private final Map<String, Map<String, Set<String>>> open = new ConcurrentHashMap<>();

    /** 범위를 연다. 돌려받은 것을 닫으면(try-with-resources) 그 단계 범위만 빠진다. */
    public Opened open(String tenantId, String runId, String stepId, List<String> connectionIds) {
        String key = key(tenantId, runId);
        open.compute(key, (k, steps) -> {
            Map<String, Set<String>> next = steps == null ? new ConcurrentHashMap<>() : steps;
            next.put(stepId, Set.copyOf(connectionIds));
            return next;
        });
        return () -> open.computeIfPresent(key, (k, steps) -> {
            steps.remove(stepId);
            return steps.isEmpty() ? null : steps;
        });
    }

    /** 그 run 에 지금 열린 연결. 열린 범위가 없으면 빈 집합이다. */
    public Set<String> allowed(String tenantId, String runId) {
        if (runId == null || runId.isBlank()) return Set.of();
        Map<String, Set<String>> steps = open.get(key(tenantId, runId));
        if (steps == null) return Set.of();
        Set<String> all = new HashSet<>();
        steps.values().forEach(all::addAll);
        return all;
    }

    private static String key(String tenantId, String runId) {
        return (tenantId == null ? "" : tenantId) + "|" + runId;
    }

    public interface Opened extends AutoCloseable {
        @Override
        void close();
    }
}
