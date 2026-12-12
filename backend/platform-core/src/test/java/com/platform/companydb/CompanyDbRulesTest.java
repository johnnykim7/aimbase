package com.platform.companydb;

import com.platform.domain.ConnectionEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

@DisplayName("회사 시스템 DB 연결 값, 문장, 범위 규칙 (CR-215)")
class CompanyDbRulesTest {

    static Map<String, Object> config(Object port, String password) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("host", "10.0.0.5");
        c.put("port", port);
        c.put("database", "erp");
        c.put("username", "erp_ro");
        if (password != null) c.put("password", password);
        return c;
    }

    @Test
    void tc_cdb_001_configNeedsAllFiveValuesAndAValidPort() {
        assertThat(CompanyDbConfig.parse("postgresql", config(5432, "pw")).jdbcUrl())
                .isEqualTo("jdbc:postgresql://10.0.0.5:5432/erp");
        assertThat(CompanyDbConfig.parse("postgresql", config("5432", "pw")).port()).isEqualTo(5432);
        assertThatThrownBy(() -> CompanyDbConfig.parse("postgresql", config(5432, null)))
                .isInstanceOf(CompanyDbConfig.InvalidCompanyDbConfig.class);
        assertThatThrownBy(() -> CompanyDbConfig.parse("postgresql", config(0, "pw")))
                .isInstanceOf(CompanyDbConfig.InvalidCompanyDbConfig.class);
        assertThatThrownBy(() -> CompanyDbConfig.parse("postgresql", config("abc", "pw")))
                .isInstanceOf(CompanyDbConfig.InvalidCompanyDbConfig.class);
        assertThatThrownBy(() -> CompanyDbConfig.parse("postgresql", config(65536, "pw")))
                .isInstanceOf(CompanyDbConfig.InvalidCompanyDbConfig.class);
        assertThatThrownBy(() -> CompanyDbConfig.parse("mysql", config(3306, "pw")))
                .isInstanceOf(CompanyDbConfig.InvalidCompanyDbConfig.class);
        assertThatThrownBy(() -> CompanyDbConfig.parse("postgresql", null))
                .isInstanceOf(CompanyDbConfig.InvalidCompanyDbConfig.class);
    }

    @Test
    void tc_cdb_014_sqlStatesOfAFailedConnectMapToOneReasonCode() {
        assertThat(code("08001")).isEqualTo(CompanyDbTestReasonCode.UNREACHABLE);
        assertThat(code("08004")).isEqualTo(CompanyDbTestReasonCode.UNREACHABLE);
        assertThat(code("08006")).isEqualTo(CompanyDbTestReasonCode.UNREACHABLE);
        assertThat(code("28P01")).isEqualTo(CompanyDbTestReasonCode.AUTH_FAILED);
        assertThat(code("28000")).isEqualTo(CompanyDbTestReasonCode.AUTH_FAILED);
        assertThat(code("3D000")).isEqualTo(CompanyDbTestReasonCode.DB_NOT_FOUND);
        assertThat(code("42501")).isEqualTo(CompanyDbTestReasonCode.NO_CONNECT_PRIVILEGE);
        assertThat(code("53300")).isEqualTo(CompanyDbTestReasonCode.UNKNOWN);
        assertThat(code("57P03")).isEqualTo(CompanyDbTestReasonCode.UNKNOWN);
        assertThat(code(null)).isEqualTo(CompanyDbTestReasonCode.UNKNOWN);
    }

    @Test
    void tc_cdb_014_brokenStoredConfigIsConfigInvalidWithoutConnecting() {
        ConnectionEntity stored = new ConnectionEntity();
        stored.setId("erp");
        stored.setAdapter("postgresql");
        stored.setType(CompanyDbConfig.TYPE);
        stored.setConfig(config(0, "pw"));
        CompanyDbConnector connector = mock(CompanyDbConnector.class);

        CompanyDbConnectionTester.Result result = new CompanyDbConnectionTester(connector).test(stored);

        assertThat(result.connected()).isFalse();
        assertThat(result.reasonCode()).isEqualTo(CompanyDbTestReasonCode.CONFIG_INVALID);
        assertThat(result.toResponse()).containsEntry("reason_code", "CONFIG_INVALID").containsEntry("ok", false);
        verifyNoInteractions(connector);
    }

    private static CompanyDbTestReasonCode code(String sqlState) {
        return CompanyDbTestReasonCode.ofConnectFailure(new SQLException("failed", sqlState));
    }

    @Test
    void tc_cdb_005_passwordNeverShowsInTextOrReasons() {
        CompanyDbConfig c = CompanyDbConfig.parse("postgresql", config(5432, "s3cret!"));
        assertThat(c.toString()).doesNotContain("s3cret!");
        assertThat(c.redact("FATAL: bad value s3cret! for user")).isEqualTo("FATAL: bad value *** for user");
    }

    @Test
    void tc_cdb_003_sameTargetIgnoresPasswordOnly() {
        assertThat(CompanyDbConfig.sameTarget(config(5432, "a"), config("5432", null))).isTrue();
        Map<String, Object> moved = config(5432, null);
        moved.put("host", "10.0.0.6");
        assertThat(CompanyDbConfig.sameTarget(moved, config(5432, "a"))).isFalse();
        assertThat(CompanyDbConfig.sameTarget(config(5433, null), config(5432, "a"))).isFalse();
    }

    @Test
    void tc_cdb_007_oneSelectOrWithStatementOnly() {
        assertThat(CompanyDbSql.normalize("  SELECT 1; ")).isEqualTo("SELECT 1");
        assertThat(CompanyDbSql.normalize("with a as (select 1) select * from a"))
                .isEqualTo("with a as (select 1) select * from a");
        assertThatThrownBy(() -> CompanyDbSql.normalize("SELECT 1; DELETE FROM t"))
                .isInstanceOf(CompanyDbSql.Rejected.class).hasMessageContaining("one statement");
        assertThatThrownBy(() -> CompanyDbSql.normalize("DELETE FROM t"))
                .isInstanceOf(CompanyDbSql.Rejected.class).hasMessageContaining("SELECT or WITH");
        assertThatThrownBy(() -> CompanyDbSql.normalize("SELECTED"))
                .isInstanceOf(CompanyDbSql.Rejected.class);
        assertThatThrownBy(() -> CompanyDbSql.normalize("  "))
                .isInstanceOf(CompanyDbSql.Rejected.class).hasMessageContaining("required");
    }

    @Test
    void tc_cdb_011_scopesOfOneRunAreMergedAndClosedPerStep() {
        CompanyDbScopes scopes = new CompanyDbScopes();
        CompanyDbScopes.Opened a = scopes.open("t1", "run-1", "s1", List.of("a"));
        CompanyDbScopes.Opened b = scopes.open("t1", "run-1", "s2", List.of("b"));
        assertThat(scopes.allowed("t1", "run-1")).isEqualTo(Set.of("a", "b"));
        assertThat(scopes.allowed("t2", "run-1")).isEmpty();
        assertThat(scopes.allowed("t1", "run-2")).isEmpty();
        assertThat(scopes.allowed("t1", null)).isEmpty();

        a.close();
        assertThat(scopes.allowed("t1", "run-1")).isEqualTo(Set.of("b"));
        b.close();
        assertThat(scopes.allowed("t1", "run-1")).isEmpty();
    }
}
