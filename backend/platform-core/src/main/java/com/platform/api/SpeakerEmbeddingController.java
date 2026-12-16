package com.platform.api;

import com.platform.auth.UserPrincipal;
import com.platform.speech.meeting.SpeakerEmbeddingService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

/**
 * CR-247: 목소리 특징값 만들기(PRD-703). 소비앱 서버가 담당자 목소리를 등록할 때 부른다.
 */
@RestController
@RequestMapping("/api/v1/speech")
public class SpeakerEmbeddingController {

    private final SpeakerEmbeddingService service;

    public SpeakerEmbeddingController(SpeakerEmbeddingService service) {
        this.service = service;
    }

    @PostMapping(value = "/speaker-embeddings", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestParam("file") MultipartFile file)
            throws IOException {
        try {
            Map<String, Object> data = service.create(file.getBytes(), file.getOriginalFilename(),
                    file.getContentType(), userId());
            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (SpeakerEmbeddingService.EmbeddingException e) {
            return ResponseEntity.status(e.status()).body(ApiResponse.error(e.code()));
        }
    }

    private static String userId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return null;
        if (auth.getPrincipal() instanceof UserPrincipal p) return p.getId();
        return auth.getName();
    }
}
