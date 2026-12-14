package com.platform.domain;

import io.hypersistence.utils.hibernate.type.json.JsonBinaryType;
import jakarta.persistence.*;
import org.hibernate.annotations.Type;

import java.time.OffsetDateTime;
import java.util.Map;

@Entity
@Table(name = "connections")
public class ConnectionEntity {

    @Id
    @Column(length = 100)
    private String id;

    @Column(length = 200, nullable = false)
    private String name;

    @Column(length = 50, nullable = false)
    private String adapter;

    @Column(length = 20, nullable = false)
    private String type;

    @Type(JsonBinaryType.class)
    @Column(columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> config;

    @Column(length = 20)
    private String status = "disconnected";

    /**
     * CR-245 BIZ-359: 끄기, 켜기 창구만 쓴다. 시험 결과 저장과 수정은 읽어 둔 연결을 통째로 저장하므로, 그 사이에
     * 끈 것이 읽어 둔 값으로 다시 켜지지 않게 수정 저장에서 뺀다.
     */
    @Column(nullable = false, updatable = false)
    private boolean enabled = true;

    @Type(JsonBinaryType.class)
    @Column(name = "health_config", columnDefinition = "jsonb")
    private Map<String, Object> healthConfig;

    @Column(name = "created_at")
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @PreUpdate
    protected void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getAdapter() { return adapter; }
    public void setAdapter(String adapter) { this.adapter = adapter; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public Map<String, Object> getConfig() { return config; }
    public void setConfig(Map<String, Object> config) { this.config = config; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public Map<String, Object> getHealthConfig() { return healthConfig; }
    public void setHealthConfig(Map<String, Object> healthConfig) { this.healthConfig = healthConfig; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    /** CR-197: 연결 조회 응답용 사본(ConnectionSecretMasker)이 생성 시각을 그대로 옮긴다. */
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    /** CR-123: 어댑터 캐시 키가 updatedAt 을 쓰므로 테스트에서 버전을 명시할 수 있게 노출. */
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}
