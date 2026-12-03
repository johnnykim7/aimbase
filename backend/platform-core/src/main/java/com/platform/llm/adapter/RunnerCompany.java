package com.platform.llm.adapter;

/**
 * CR-217 BIZ-322: 소비앱 공용 실행기로 가는 요청의 회사 정보.
 *
 * @param account        회사 테넌트 ID. 실행기는 이 이름의 회사 계정 폴더를 쓴다
 * @param mcpTenantToken 그 회사 테넌트에 묶인 도구 토큰. CLI 가 서버 도구를 부를 때 실행기 키 대신 싣는다
 */
public record RunnerCompany(String account, String mcpTenantToken) {

    /** 실행기의 일꾼 번호. 두 회사가 같은 대화 번호를 써도 일꾼이 섞이지 않게 회사 ID 를 앞에 붙인다. */
    public String runId(String sessionId) {
        return account + ":" + sessionId;
    }
}
