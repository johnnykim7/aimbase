package com.platform.api;

import com.platform.action.AdapterRegistry;
import com.platform.companydb.CompanyDbConfig;
import com.platform.companydb.CompanyDbConnectionSwitch;
import com.platform.companydb.CompanyDbConnectionTester;
import com.platform.companydb.CompanyDbTestReasonCode;
import com.platform.domain.ConnectionEntity;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.ConnectionManagementService;
import com.platform.policy.AuditLogger;
import com.platform.repository.ConnectionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("회사 시스템 DB 연결 등록, 가림, 수정, 시험 (CR-215)")
class ConnectionControllerCompanyDbTest {

    private ConnectionRepository repository;
    private CompanyDbConnectionTester tester;
    private ConnectionController controller;
    private ConnectionManagementService management;
    private AuditLogger audit;

    @BeforeEach
    void setUp() {
        repository = mock(ConnectionRepository.class);
        tester = mock(CompanyDbConnectionTester.class);
        management = mock(ConnectionManagementService.class);
        audit = mock(AuditLogger.class);
        controller = new ConnectionController(repository, mock(AdapterRegistry.class),
                mock(ConnectionAdapterFactory.class), management, tester,
                new CompanyDbConnectionSwitch(repository, audit));
        when(repository.save(any(ConnectionEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static Map<String, Object> config(String host, String password) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("host", host);
        c.put("port", 5432);
        c.put("database", "erp");
        c.put("username", "erp_ro");
        if (password != null) c.put("password", password);
        return c;
    }

    private static ConnectionController.ConnectionRequest request(String adapter, Map<String, Object> config) {
        return new ConnectionController.ConnectionRequest("erp", "ERP 읽기", adapter, "DATABASE", config);
    }

    private static ConnectionEntity stored() {
        ConnectionEntity e = new ConnectionEntity();
        e.setId("erp");
        e.setName("ERP 읽기");
        e.setAdapter("postgresql");
        e.setType("DATABASE");
        e.setStatus("connected");
        e.setConfig(config("10.0.0.5", "real-pw"));
        return e;
    }

    @Test
    void tc_cdb_001_createChecksValuesBeforeSaving() {
        ApiResponse<ConnectionEntity> created = controller.create(request("postgresql", config("10.0.0.5", "real-pw")));
        assertThat(created.data().getStatus()).isEqualTo("disconnected");

        Map<String, Object> zeroPort = config("10.0.0.5", "pw");
        zeroPort.put("port", 0);
        for (ConnectionController.ConnectionRequest bad : List.of(
                request("postgresql", config("10.0.0.5", null)),
                request("postgresql", config("10.0.0.5", "***")),
                request("postgresql", zeroPort),
                request("mysql", config("10.0.0.5", "pw")))) {
            assertThatThrownBy(() -> controller.create(bad)).isInstanceOf(IllegalArgumentException.class);
        }
        verify(repository, org.mockito.Mockito.times(1)).save(any(ConnectionEntity.class));
    }

    @Test
    void tc_cdb_002_responsesHideThePasswordButStoreIt() {
        org.mockito.ArgumentCaptor<ConnectionEntity> saved = org.mockito.ArgumentCaptor.forClass(ConnectionEntity.class);
        ApiResponse<ConnectionEntity> created = controller.create(request("postgresql", config("10.0.0.5", "real-pw")));
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getConfig()).containsEntry("password", "real-pw");
        assertThat(created.data().getConfig()).containsEntry("password", "***");

        when(repository.findById("erp")).thenReturn(Optional.of(stored()));
        assertThat(controller.get("erp").data().getConfig()).containsEntry("password", "***");
        when(repository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(stored())));
        @SuppressWarnings("unchecked")
        List<ConnectionEntity> listed = (List<ConnectionEntity>) controller.list(0, 20, null).data();
        assertThat(listed.get(0).getConfig()).containsEntry("password", "***");
        when(repository.findByType("DATABASE")).thenReturn(List.of(stored()));
        @SuppressWarnings("unchecked")
        List<ConnectionEntity> byType = (List<ConnectionEntity>) controller.list(0, 20, "DATABASE").data();
        assertThat(byType.get(0).getConfig()).containsEntry("password", "***");
    }

    @Test
    void tc_cdb_003_updateKeepsOrRequiresThePassword() {
        ConnectionEntity entity = stored();
        when(repository.findById("erp")).thenReturn(Optional.of(entity));

        ApiResponse<ConnectionEntity> renamed = controller.update("erp", request("postgresql", config("10.0.0.5", "***")));
        assertThat(entity.getConfig()).containsEntry("password", "real-pw");
        assertThat(renamed.data().getConfig()).containsEntry("password", "***");

        controller.update("erp", request("postgresql", config("10.0.0.5", null)));
        assertThat(entity.getConfig()).containsEntry("password", "real-pw");

        assertThatThrownBy(() -> controller.update("erp", request("postgresql", config("10.0.0.9", null))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(CompanyDbConfig.PASSWORD_REQUIRED_FOR_NEW_TARGET);
        assertThatThrownBy(() -> controller.update("erp", request("postgresql", config("10.0.0.9", "***"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(entity.getConfig()).containsEntry("host", "10.0.0.5").containsEntry("password", "real-pw");

        controller.update("erp", request("postgresql", config("10.0.0.9", "new-pw")));
        assertThat(entity.getConfig()).containsEntry("host", "10.0.0.9").containsEntry("password", "new-pw");
    }

    @Test
    void tc_cdb_006_testResultSetsTheConnectionStatus() {
        ConnectionEntity entity = stored();
        when(repository.findById("erp")).thenReturn(Optional.of(entity));
        OffsetDateTime now = OffsetDateTime.now();

        when(tester.test(entity)).thenReturn(new CompanyDbConnectionTester.Result(
                true, false, 12, List.of(), 0, null, null, now));
        Map<String, Object> ok = controller.test("erp").data();
        assertThat(ok).containsEntry("ok", true).containsEntry("writable", false).containsKey("reason")
                .containsEntry("reason_code", null);
        assertThat(entity.getStatus()).isEqualTo("connected");

        when(tester.test(entity)).thenReturn(new CompanyDbConnectionTester.Result(
                false, null, -1, List.of(), 0, "FATAL: password authentication failed",
                CompanyDbTestReasonCode.AUTH_FAILED, now));
        assertThat(controller.test("erp").data()).containsEntry("ok", false).containsEntry("connected", false)
                .containsEntry("reason_code", "AUTH_FAILED");
        assertThat(entity.getStatus()).isEqualTo("error");

        when(tester.test(entity)).thenReturn(new CompanyDbConnectionTester.Result(
                true, true, 12, List.of("INSERT ON public.orders"), 3, null, CompanyDbTestReasonCode.WRITABLE, now));
        assertThat(controller.test("erp").data()).containsEntry("ok", false).containsEntry("write_privilege_count", 3)
                .containsEntry("reason_code", "WRITABLE");
        assertThat(entity.getStatus()).isEqualTo("error");
    }

    @Test
    void tc_cdb_002_httpConnectionsAreMaskedAsBefore() {
        ConnectionEntity http = new ConnectionEntity();
        http.setId("law");
        http.setName("법제처");
        http.setAdapter("http");
        http.setType("HTTP");
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("password", "not-a-db-field");
        config.put("auth", new LinkedHashMap<>(Map.of("value", "key-1")));
        http.setConfig(config);
        when(repository.findById("law")).thenReturn(Optional.of(http));

        Map<String, Object> shown = controller.get("law").data().getConfig();
        assertThat(shown).containsEntry("password", "not-a-db-field");
        assertThat(((Map<?, ?>) shown.get("auth")).get("value")).isEqualTo("***");
        verify(tester, never()).test(any());
    }

    private static ConnectionEntity stored(boolean enabled) {
        ConnectionEntity e = stored();
        e.setEnabled(enabled);
        return e;
    }

    @Test
    @DisplayName("TC-CDB-015 끄기와 켜기는 바뀔 때만 켜짐 칸을 쓰고 감사 기록을 남긴다. 같은 상태면 그대로다")
    void tc_cdb_015_disableAndEnableAreIdempotentAndAudited() {
        when(repository.findById("erp")).thenReturn(Optional.of(stored(true)), Optional.of(stored(false)));
        when(repository.updateEnabled("erp", false)).thenReturn(1);
        ConnectionEntity disabled = controller.disable("erp").data();
        assertThat(disabled.isEnabled()).isFalse();
        assertThat(disabled.getConfig().get("password")).isEqualTo("***");

        when(repository.findById("erp")).thenReturn(Optional.of(stored(false)));
        when(repository.updateEnabled("erp", false)).thenReturn(0);
        assertThat(controller.disable("erp").data().isEnabled()).isFalse();
        verify(audit, times(1)).log(eq("connection_disable"), eq("erp"), any(), isNull(), anyMap(), isNull());

        when(repository.findById("erp")).thenReturn(Optional.of(stored(false)), Optional.of(stored(true)));
        when(repository.updateEnabled("erp", true)).thenReturn(1);
        ConnectionEntity enabled = controller.enable("erp").data();
        assertThat(enabled.isEnabled()).isTrue();
        assertThat(enabled.getConfig().get("password")).isEqualTo("***");
        verify(audit, times(1)).log(eq("connection_enable"), eq("erp"), any(), isNull(), anyMap(), isNull());
        // 설정과 비밀번호는 켜짐 칸만 바꾸는 문장으로 건드리지 않는다
        verify(repository, never()).save(any(ConnectionEntity.class));
    }

    @Test
    @DisplayName("TC-CDB-015 DATABASE 밖 종류는 400, 없는 연결은 404, PLATFORM_MANAGED 는 403 이고 아무것도 쓰지 않는다")
    void tc_cdb_015_rejectsOtherTypesMissingAndPlatformManaged() {
        ConnectionEntity llm = stored();
        llm.setType("llm");
        when(repository.findById("llm")).thenReturn(Optional.of(llm));
        assertThatThrownBy(() -> controller.disable("llm"))
                .isInstanceOfSatisfying(ErrorCodeException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.code()).isEqualTo("connection_not_switchable");
                });

        when(repository.findById("none")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> controller.enable("none"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN)).when(management).checkTenantCanModifyConnections();
        assertThatThrownBy(() -> controller.disable("erp"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        verify(repository, never()).updateEnabled(anyString(), anyBoolean());
        verify(audit, never()).log(anyString(), anyString(), any(), any(), anyMap(), any());
    }

    @Test
    @DisplayName("TC-CDB-017 끈 연결의 시험은 접속하지 않고 409 connection_disabled 이며 연결 상태를 쓰지 않는다")
    void tc_cdb_017_disabledConnectionTestIsRejectedWithoutConnecting() {
        when(repository.findById("erp")).thenReturn(Optional.of(stored(false)));
        assertThatThrownBy(() -> controller.test("erp"))
                .isInstanceOfSatisfying(ErrorCodeException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.code()).isEqualTo("connection_disabled");
                });
        verify(tester, never()).test(any());
        verify(repository, never()).save(any(ConnectionEntity.class));

        when(repository.findById("erp")).thenReturn(Optional.of(stored(false)));
        ConnectionEntity shown = controller.get("erp").data();
        assertThat(shown.isEnabled()).isFalse();
        assertThat(shown.getConfig().get("password")).isEqualTo("***");
    }

    @Test
    @DisplayName("TC-CDB-018 켜짐 칸은 수정 저장에서 빠져 시험 결과 저장과 수정이 끈 것을 되돌리지 않는다")
    void tc_cdb_018_enabledColumnIsNotWrittenByOtherSaves() throws Exception {
        jakarta.persistence.Column column = ConnectionEntity.class.getDeclaredField("enabled")
                .getAnnotation(jakarta.persistence.Column.class);
        assertThat(column.updatable()).isFalse();
        assertThat(column.insertable()).isTrue();
        assertThat(new ConnectionEntity().isEnabled()).isTrue();
    }
}
