package com.platform.api;

import com.platform.auth.PlatformRoles;
import com.platform.domain.RoleEntity;
import com.platform.repository.RoleRepository;
import com.platform.repository.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/roles")
@Tag(name = "Roles", description = "역할 관리")
public class RoleController {

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;

    public RoleController(RoleRepository roleRepository, UserRepository userRepository) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
    }

    @GetMapping
    @Operation(summary = "역할 목록 조회")
    public ApiResponse<?> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.page(roleRepository.findAll(PageRequest.of(page, size)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "역할 생성")
    public ApiResponse<RoleEntity> create(@Valid @RequestBody RoleRequest request) {
        String resolvedId = request.id() != null && !request.id().isBlank() ? request.id() : java.util.UUID.randomUUID().toString();
        // CR-220 BIZ-327: 회사 사용자 토큰의 역할이 이 번호라, 플랫폼 역할 이름이면 그 사용자가 플랫폼 역할을 갖는다
        if (PlatformRoles.isReserved(resolvedId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "role_id_reserved");
        }
        if (roleRepository.existsById(resolvedId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Role already exists: " + resolvedId);
        }
        RoleEntity entity = new RoleEntity();
        entity.setId(resolvedId);
        entity.setName(request.name());
        entity.setPermissions(request.permissions());
        return ApiResponse.ok(roleRepository.save(entity));
    }

    @GetMapping("/{id}")
    @Operation(summary = "역할 상세 조회")
    public ApiResponse<RoleEntity> get(@PathVariable String id) {
        return roleRepository.findById(id)
                .map(ApiResponse::ok)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Role not found: " + id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "역할 수정")
    public ApiResponse<RoleEntity> update(@PathVariable String id,
                                           @Valid @RequestBody RoleRequest request) {
        RoleEntity entity = roleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Role not found: " + id));
        entity.setName(request.name());
        entity.setPermissions(request.permissions());
        return ApiResponse.ok(roleRepository.save(entity));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "역할 삭제")
    public void delete(@PathVariable String id) {
        if (userRepository.existsByRoleId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Role is in use: " + id);
        }
        roleRepository.deleteById(id);
    }

    public record RoleRequest(
            String id,
            @NotBlank String name,
            @NotNull Map<String, Object> permissions
    ) {}
}
