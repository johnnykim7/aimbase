package com.platform.repository;

import com.platform.domain.PronunciationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** CR-261: 발음 사전 저장소. */
public interface PronunciationRepository extends JpaRepository<PronunciationEntity, UUID> {

    List<PronunciationEntity> findAllByOrderByTermAsc();
}
