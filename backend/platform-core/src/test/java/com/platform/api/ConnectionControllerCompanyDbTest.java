package com.platform.api;

import com.platform.action.AdapterRegistry;
import com.platform.companydb.CompanyDbConfig;
import com.platform.companydb.CompanyDbConnectionTester;
import com.platform.companydb.CompanyDbTestReasonCode;
import com.platform.domain.ConnectionEntity;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.ConnectionManagementService;
import com.platform.repository.ConnectionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("회사 시스템 DB 연결 등록, 가림, 수정, 시험 (CR-215)")
class ConnectionControllerCompanyDbTest {

    private ConnectionRepository repository;
    private CompanyDbConnectionTester tester;
    private ConnectionController controller;

    @BeforeEach
    void setUp() {
        repository = mock(ConnectionRepository.class);
        tester = mock(CompanyDbConnectionTester.class);
        controller = new ConnectionController(repository, mock(AdapterRegistry.class),
                mock(ConnectionAdapterFactory.class), mock(ConnectionManagementService.class), tester);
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
}
