package com.platform.domain.master;

import jakarta.persistence.*;

import java.time.OffsetDateTime;

/**
 * CR-217 BIZ-324: 소비앱 공용 실행기 지정. 그 소비앱의 회사 테넌트가 {@code agent_name} 실행기를 자기 테넌트에 갖고 있지 않으면
 * host 테넌트에 등록된 같은 이름의 실행기를 쓴다.
 */
@Entity
@Table(name = "app_shared_runners")
public class AppSharedRunnerEntity {

    @EmbeddedId
    private AppSharedRunnerEntityId pk;

    @Column(name = "host_tenant_id", nullable = false, length = 100)
    private String hostTenantId;

    /** 실행기 X-Api-Key. 응답과 기록에 싣지 않는다. */
    @Column(name = "runner_api_key", nullable = false)
    private String runnerApiKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }

    public AppSharedRunnerEntityId getPk() { return pk; }
    public void setPk(AppSharedRunnerEntityId pk) { this.pk = pk; }
    public String getDomainApp() { return pk != null ? pk.getDomainApp() : null; }
    public String getAgentName() { return pk != null ? pk.getAgentName() : null; }
    public String getHostTenantId() { return hostTenantId; }
    public void setHostTenantId(String hostTenantId) { this.hostTenantId = hostTenantId; }
    public String getRunnerApiKey() { return runnerApiKey; }
    public void setRunnerApiKey(String runnerApiKey) { this.runnerApiKey = runnerApiKey; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
