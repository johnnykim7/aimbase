package com.platform.repository;

import com.platform.domain.ConnectionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ConnectionRepository extends JpaRepository<ConnectionEntity, String> {
    List<ConnectionEntity> findByType(String type);
    List<ConnectionEntity> findByAdapter(String adapter);
    List<ConnectionEntity> findByStatus(String status);

    /** CR-245: 켜짐 칸만 바꾼다. 이미 그 값이면 0 이고 아무것도 쓰지 않는다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE connections SET enabled = :enabled, updated_at = now() WHERE id = :id AND enabled <> :enabled",
            nativeQuery = true)
    int updateEnabled(@Param("id") String id, @Param("enabled") boolean enabled);
}
