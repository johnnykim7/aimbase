package com.platform.api;

import com.platform.domain.RoleEntity;
import com.platform.repository.RoleRepository;
import com.platform.repository.UserRepository;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * CR-220 BIZ-327: 회사 역할 번호로 플랫폼 역할 이름을 쓰지 못한다.
 */
class RoleControllerCr220Test {

    private final RoleRepository roles = mock(RoleRepository.class);
    private final RoleController controller = new RoleController(roles, mock(UserRepository.class));

    @ParameterizedTest
    @ValueSource(strings = {"super_admin", "SUPER_ADMIN", "Super_Admin", "app_prepare", "APP_PREPARE"})
    void platformRoleName_isRejected(String id) {
        assertThatThrownBy(() -> controller.create(new RoleController.RoleRequest(id, "x", Map.of())))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).isEqualTo("role_id_reserved");
                });
        verify(roles, never()).save(any());
    }

    @Test
    void ordinaryRoleName_isSaved() {
        when(roles.existsById("auditor")).thenReturn(false);
        when(roles.save(any(RoleEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = controller.create(new RoleController.RoleRequest("auditor", "감사", Map.of()));

        assertThat(result.data().getId()).isEqualTo("auditor");
    }
}
