package com.platform.speech;

import com.platform.domain.PronunciationEntity;
import com.platform.repository.PronunciationRepository;
import com.platform.speech.TtsTextNormalizer.Pronunciation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/** CR-261: 회사별 발음 사전(BIZ-396). 표는 테넌트 DB 에 있어 다른 회사의 발음이 섞이지 않는다. */
@Service
public class PronunciationService {

    private static final Logger log = LoggerFactory.getLogger(PronunciationService.class);

    /** pronunciations 표의 열 길이와 같다. */
    private static final int MAX_TERM = 50;
    private static final int MAX_SPOKEN = 100;

    private final PronunciationRepository repository;

    public PronunciationService(PronunciationRepository repository) {
        this.repository = repository;
    }

    public List<PronunciationEntity> list() {
        return repository.findAllByOrderByTermAsc();
    }

    /** 합성할 때마다 읽어 고친 것이 다음 음성부터 적용된다. 읽지 못해도 소리는 내야 하므로 빈 사전으로 본다. */
    public List<Pronunciation> dictionary() {
        try {
            return repository.findAll().stream().map(p -> new Pronunciation(p.getTerm(), p.getSpoken())).toList();
        } catch (RuntimeException e) {
            log.warn("[CR-261] 발음 사전을 읽지 못해 등록한 발음 없이 합성합니다: {}", e.getMessage());
            return List.of();
        }
    }

    public PronunciationEntity create(String term, String spoken) {
        return save(new PronunciationEntity(), term, spoken);
    }

    public PronunciationEntity update(UUID id, String term, String spoken) {
        return save(find(id), term, spoken);
    }

    public void delete(UUID id) {
        repository.delete(find(id));
    }

    private PronunciationEntity find(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new PronunciationException(HttpStatus.NOT_FOUND, PronunciationException.NOT_FOUND));
    }

    private PronunciationEntity save(PronunciationEntity entity, String term, String spoken) {
        entity.setTerm(required(term, MAX_TERM));
        entity.setSpoken(required(spoken, MAX_SPOKEN));
        try {
            return repository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            // 두 사람이 함께 등록해도 한쪽만 남도록 표의 유일 색인으로 가린다.
            throw new PronunciationException(HttpStatus.CONFLICT, PronunciationException.DUPLICATE);
        }
    }

    private static String required(String value, int max) {
        String trimmed = value == null ? "" : value.strip();
        if (trimmed.isEmpty() || trimmed.length() > max) {
            throw new PronunciationException(HttpStatus.BAD_REQUEST, PronunciationException.INVALID);
        }
        return trimmed;
    }
}
