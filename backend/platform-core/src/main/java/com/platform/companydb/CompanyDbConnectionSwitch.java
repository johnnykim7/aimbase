package com.platform.companydb;

import com.platform.api.ErrorCodeException;
import com.platform.domain.ConnectionEntity;
import com.platform.policy.AuditLogger;
import com.platform.repository.ConnectionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/**
 * CR-245 BIZ-359: 회사 시스템 DB 연결을 끄고 다시 켠다. 설정과 저장된 비밀번호는 건드리지 않는다.
 *
 * <p>DATABASE 밖 종류는 켜짐 칸을 보는 곳이 없어 꺼도 계속 쓰이므로 받지 않는다.
 */
@Service
public class CompanyDbConnectionSwitch {

    public static final String NOT_SWITCHABLE = "connection_not_switchable";
    public static final String DISABLED = "connection_disabled";
    static final String AUDIT_DISABLE = "connection_disable";
    static final String AUDIT_ENABLE = "connection_enable";

    private final ConnectionRepository connectionRepository;
    private final AuditLogger auditLogger;

    public CompanyDbConnectionSwitch(ConnectionRepository connectionRepository, AuditLogger auditLogger) {
        this.connectionRepository = connectionRepository;
        this.auditLogger = auditLogger;
    }

    /** 바뀔 때만 쓰고 감사 기록을 남긴다. 이미 그 상태면 아무것도 쓰지 않고 지금 연결을 돌려준다. */
    @Transactional
    public ConnectionEntity setEnabled(String id, boolean enabled, String userId) {
        ConnectionEntity connection = find(id);
        if (!CompanyDbConfig.isCompanyDb(connection)) {
            throw new ErrorCodeException(HttpStatus.BAD_REQUEST, NOT_SWITCHABLE);
        }
        if (connectionRepository.updateEnabled(id, enabled) > 0) {
            auditLogger.log(enabled ? AUDIT_ENABLE : AUDIT_DISABLE, id, userId, null,
                    Map.of("type", connection.getType(), "name", connection.getName()), null);
            return find(id);
        }
        return connection;
    }

    private ConnectionEntity find(String id) {
        return connectionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Connection not found: " + id));
    }
}
