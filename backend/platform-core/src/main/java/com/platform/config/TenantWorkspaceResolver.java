package com.platform.config;

import com.platform.tenant.TenantContext;
import com.platform.tool.ToolContext;
import com.platform.tool.workspace.WorkspaceAccessException;
import com.platform.tool.workspace.WorkspaceResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/**
 * CR-255 (BIZ-376): 서버의 파일 도구가 경로를 푸는 하나뿐인 자리. 작업 폴더와 요청한 경로가 그 회사 폴더 안이 아니면
 * 예외를 던진다. 도구를 부르는 길(대화, /mcp, 워크플로우 단계, 예약 실행, 관리 화면)마다 검사하면 한 길을 빠뜨리기
 * 쉬워, 파일을 열려면 반드시 지나는 여기에 둔다.
 *
 * <p>문맥의 작업 폴더는 믿지 않는다. /mcp 에서는 부르는 쪽이 머리글로 적는 값이다.
 */
public class TenantWorkspaceResolver extends WorkspaceResolver {

    private static final Logger log = LoggerFactory.getLogger(TenantWorkspaceResolver.class);

    private final WorkspaceProperties properties;

    public TenantWorkspaceResolver(WorkspaceProperties properties) {
        super(properties.getBase(), properties.whitelistPaths());
        this.properties = properties;
    }

    @Override
    public Path getWorkspaceRoot(ToolContext ctx) {
        ToolContext owned = withRequestTenant(ctx);
        return requireOwned(super.getWorkspaceRoot(owned), owned);
    }

    @Override
    public Path resolve(ToolContext ctx, String path) {
        ToolContext owned = withRequestTenant(ctx);
        return requireOwned(super.resolve(owned, path), owned);
    }

    /** 문맥 없이 부르는 실행은 테넌트가 비어 있어 모두 {@code default} 폴더를 같이 썼다. 지금 요청의 테넌트로 채운다. */
    private static ToolContext withRequestTenant(ToolContext ctx) {
        if (ctx.tenantId() != null && !ctx.tenantId().isBlank()) return ctx;
        return ctx.withTenantId(TenantContext.getTenantId());
    }

    private Path requireOwned(Path path, ToolContext ctx) {
        Path normalized = path.toAbsolutePath().normalize();
        if (!properties.isInsideTenantFolder(normalized, ctx.tenantId(), ctx.sessionId())) {
            log.warn("[CR-255] 회사 폴더 밖 접근 거절: tenant={}, path={}", ctx.tenantId(), normalized);
            throw new WorkspaceAccessException("허용된 작업 폴더 밖입니다: " + path);
        }
        return normalized;
    }
}
