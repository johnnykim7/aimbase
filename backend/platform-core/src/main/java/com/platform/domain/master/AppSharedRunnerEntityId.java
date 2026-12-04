package com.platform.domain.master;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class AppSharedRunnerEntityId implements Serializable {

    @Column(name = "domain_app", length = 50)
    private String domainApp;

    @Column(name = "agent_name", length = 200)
    private String agentName;

    public AppSharedRunnerEntityId() {}

    public AppSharedRunnerEntityId(String domainApp, String agentName) {
        this.domainApp = domainApp;
        this.agentName = agentName;
    }

    public String getDomainApp() { return domainApp; }
    public String getAgentName() { return agentName; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof AppSharedRunnerEntityId that)) return false;
        return Objects.equals(domainApp, that.domainApp) && Objects.equals(agentName, that.agentName);
    }

    @Override
    public int hashCode() {
        return Objects.hash(domainApp, agentName);
    }
}
