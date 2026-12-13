package com.platform.tool.builtin;

import com.platform.companydb.CompanyDbConfig;
import com.platform.companydb.CompanyDbConnector;
import com.platform.companydb.CompanyDbScopes;
import com.platform.domain.ConnectionEntity;
import com.platform.repository.ConnectionRepository;
import com.platform.tool.ApprovalState;
import com.platform.tool.PermissionLevel;
import com.platform.tool.ToolContext;
import com.platform.tool.ToolResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("끈 회사 시스템 연결의 조회 (CR-245)")
class CompanyDbQueryToolDisabledTest {

    private static final String TENANT = "t1";
    private static final String RUN = "run-1";

    private static ConnectionEntity connection(boolean enabled) {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("host", "127.0.0.1");
        config.put("port", 5432);
        config.put("database", "erp");
        config.put("username", "erp_ro");
        config.put("password", "stored-pw");
        ConnectionEntity e = new ConnectionEntity();
        e.setId("office-sys-1");
        e.setName("ERP");
        e.setAdapter("postgresql");
        e.setType("DATABASE");
        e.setConfig(config);
        e.setEnabled(enabled);
        return e;
    }

    private static ToolContext ctx() {
        return new ToolContext(TENANT, null, null, RUN, null, null, null, null, null,
                PermissionLevel.READ_ONLY, ApprovalState.NOT_REQUIRED, null, false, 0);
    }

    @Test
    @DisplayName("TC-CDB-016 범위 안의 끈 연결은 접속하지 않고 CONNECTION_DISABLED, 다시 켜면 저장된 비밀번호로 접속한다")
    void tc_cdb_016_disabledConnectionIsRejectedAndReenabledOneConnects() throws Exception {
        ConnectionRepository repository = mock(ConnectionRepository.class);
        CompanyDbConnector connector = mock(CompanyDbConnector.class);
        when(connector.open(any())).thenThrow(new SQLException("refused", "08001"));
        CompanyDbScopes scopes = new CompanyDbScopes();
        CompanyDbQueryTool tool = new CompanyDbQueryTool(repository, scopes, connector);
        Map<String, Object> input = Map.of("connection_id", "office-sys-1", "sql", "SELECT 1");

        try (CompanyDbScopes.Opened ignored = scopes.open(TENANT, RUN, "s1", List.of("office-sys-1"))) {
            when(repository.findById("office-sys-1")).thenReturn(Optional.of(connection(false)));
            ToolResult rejected = tool.execute(input, ctx());
            assertThat(rejected.success()).isFalse();
            assertThat(rejected.summary())
                    .isEqualTo("CONNECTION_DISABLED: company system connection is turned off: office-sys-1");
            verify(connector, never()).open(any());

            when(repository.findById("office-sys-1")).thenReturn(Optional.of(connection(true)));
            tool.execute(input, ctx());
            ArgumentCaptor<CompanyDbConfig> used = ArgumentCaptor.forClass(CompanyDbConfig.class);
            verify(connector).open(used.capture());
            assertThat(used.getValue().password()).isEqualTo("stored-pw");
        }
    }
}
