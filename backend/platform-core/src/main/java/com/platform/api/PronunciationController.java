package com.platform.api;

import com.platform.domain.PronunciationEntity;
import com.platform.speech.PronunciationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** CR-261: 발음 사전(PRD-718). 테넌트 관리자만 부른다. */
@RestController
@RequestMapping("/api/v1/pronunciations")
@Tag(name = "Pronunciation", description = "발음 사전 (CR-261)")
public class PronunciationController {

    private final PronunciationService service;

    public PronunciationController(PronunciationService service) {
        this.service = service;
    }

    public record PronunciationRequest(String term, String spoken) {}

    @GetMapping
    @Operation(summary = "발음 목록 조회")
    public ApiResponse<List<PronunciationEntity>> list() {
        return ApiResponse.ok(service.list());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "발음 추가")
    public ApiResponse<PronunciationEntity> create(@RequestBody PronunciationRequest request) {
        return ApiResponse.ok(service.create(request.term(), request.spoken()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "발음 편집")
    public ApiResponse<PronunciationEntity> update(@PathVariable UUID id, @RequestBody PronunciationRequest request) {
        return ApiResponse.ok(service.update(id, request.term(), request.spoken()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "발음 삭제")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
