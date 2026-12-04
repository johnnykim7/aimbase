package com.platform.auth;

import com.platform.domain.master.ApiKeyEntity;
import com.platform.repository.master.ApiKeyRepository;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

/**
 * API 키 발급. 원문은 돌려주기만 하고 표에는 해시와 앞자리만 남긴다(CR-025).
 * 플랫폼 키 창구와 회사 준비 창구(CR-217)가 같은 규칙으로 발급하도록 한 곳에 둔다.
 */
@Component
public class ApiKeyIssuer {

    private static final String PREFIX = "plat-";

    private final ApiKeyRepository apiKeyRepository;

    public ApiKeyIssuer(ApiKeyRepository apiKeyRepository) {
        this.apiKeyRepository = apiKeyRepository;
    }

    public record Issued(ApiKeyEntity entity, String rawKey) {}

    public Issued issue(String name, String domainApp, String tenantId, Map<String, Object> scope,
                        OffsetDateTime expiresAt, String createdBy) {
        String rawKey = PREFIX + UUID.randomUUID().toString().replace("-", "");
        ApiKeyEntity entity = new ApiKeyEntity();
        entity.setId(UUID.randomUUID().toString());
        entity.setName(name);
        entity.setKeyHash(sha256(rawKey));
        entity.setKeyPrefix(rawKey.substring(0, 8));
        entity.setTenantId(tenantId);
        entity.setDomainApp(domainApp);
        entity.setScope(scope);
        entity.setExpiresAt(expiresAt);
        entity.setActive(true);
        entity.setCreatedBy(createdBy);
        apiKeyRepository.save(entity);
        return new Issued(entity, rawKey);
    }

    public static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
