package com.platform.repository.master;

import com.platform.domain.master.AppSharedRunnerEntity;
import com.platform.domain.master.AppSharedRunnerEntityId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AppSharedRunnerRepository extends JpaRepository<AppSharedRunnerEntity, AppSharedRunnerEntityId> {

    List<AppSharedRunnerEntity> findByPkDomainApp(String domainApp);
}
