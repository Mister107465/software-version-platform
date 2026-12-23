package com.example.versionplatform.system.controller;

import com.example.versionplatform.auth.dto.AdminRequests.RoleSaveRequest;
import com.example.versionplatform.auth.dto.AdminRequests.RoleVO;
import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.system.entity.SysPermission;
import com.example.versionplatform.system.service.RoleAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理端-角色权限")
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminRoleController {

    private final RoleAdminService roleAdminService;

    @Operation(summary = "角色列表（含权限）")
    @GetMapping("/roles")
    @PreAuthorize("hasAnyAuthority('role:manage', 'user:manage')")
    public ApiResponse<List<RoleVO>> roles() {
        return ApiResponse.ok(roleAdminService.listRoles());
    }

    @Operation(summary = "权限点列表")
    @GetMapping("/permissions")
    @PreAuthorize("hasAnyAuthority('role:manage', 'user:manage')")
    public ApiResponse<List<SysPermission>> permissions() {
        return ApiResponse.ok(roleAdminService.listPermissions());
    }

    @Operation(summary = "新建角色")
    @PostMapping("/roles")
    @PreAuthorize("hasAuthority('role:manage')")
    public ApiResponse<RoleVO> create(@Valid @RequestBody RoleSaveRequest request) {
        return ApiResponse.ok(roleAdminService.createRole(request));
    }

    @Operation(summary = "修改角色及权限")
    @PutMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('role:manage')")
    public ApiResponse<RoleVO> update(@PathVariable Long id, @Valid @RequestBody RoleSaveRequest request) {
        return ApiResponse.ok(roleAdminService.updateRole(id, request));
    }
}
