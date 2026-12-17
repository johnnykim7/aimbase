package com.platform.domain.master;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.time.OffsetDateTime;

@Entity
@Table(name = "tenants")
public class TenantEntity {

    @Id
    @Column(length = 100)
    private String id;

    @Column(length = 200, nullable = false)
    private String name;

    @Column(length = 20, nullable = false)
    private String status = "active"; // active, suspended, deleted

    @Column(name = "db_host", length = 255, nullable = false)
    private String dbHost;

    @Column(name = "db_port", nullable = false)
    private Integer dbPort = 5432;

    @Column(name = "db_name", length = 100, nullable = false)
    private String dbName;

    /** DB 계정은 응답에 싣지 않는다(BIZ-372). */
    @JsonIgnore
    @Column(name = "db_username", length = 100, nullable = false)
    private String dbUsername;

    @JsonIgnore
    @Column(name = "db_password_encrypted", nullable = false)
    private String dbPasswordEncrypted;

    @Column(name = "app_id", length = 100)
    private String appId;

    /** CR-023: 소비앱 식별 (AXOPM, LexFlow, ChatPilot 등) */
    @Column(name = "domain_app", length = 50)
    private String domainApp;

    @Column(name = "admin_email", length = 255)
    private String adminEmail;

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
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getDbHost() { return dbHost; }
    public void setDbHost(String dbHost) { this.dbHost = dbHost; }
    public Integer getDbPort() { return dbPort; }
    public void setDbPort(Integer dbPort) { this.dbPort = dbPort; }
    public String getDbName() { return dbName; }
    public void setDbName(String dbName) { this.dbName = dbName; }
    public String getDbUsername() { return dbUsername; }
    public void setDbUsername(String dbUsername) { this.dbUsername = dbUsername; }
    public String getDbPasswordEncrypted() { return dbPasswordEncrypted; }
    public void setDbPasswordEncrypted(String dbPasswordEncrypted) { this.dbPasswordEncrypted = dbPasswordEncrypted; }
    public String getAppId() { return appId; }
    public void setAppId(String appId) { this.appId = appId; }
    public String getDomainApp() { return domainApp; }
    public void setDomainApp(String domainApp) { this.domainApp = domainApp; }
    public String getAdminEmail() { return adminEmail; }
    public void setAdminEmail(String adminEmail) { this.adminEmail = adminEmail; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
