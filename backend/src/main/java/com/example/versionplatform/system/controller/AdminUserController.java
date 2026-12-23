package com.example.versionplatform.system.controller;

import com.example.versionplatform.auth.dto.AdminRequests.AssignRolesRequest;
import com.example.versionplatform.auth.dto.AdminRequests.UpdateStatusRequest;
import com.example.versionplatform.auth.dto.UserVO;
import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.common.PageResult;
import com.example.versionplatform.system.service.UserAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理端-用户")
@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('user:manage')")
public class AdminUserController {

    private final UserAdminService userAdminService;

    @Operation(summary = "用户分页列表")
    @GetMapping
    public ApiResponse<PageResult<UserVO>> page(@RequestParam(defaultValue = "1") long pageNum,
                                                @RequestParam(defaultValue = "10") long pageSize,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) String status) {
        return ApiResponse.ok(userAdminService.page(pageNum, pageSize, keyword, status));
    }

    @Operation(summary = "启用/停用用户")
    @PatchMapping("/{id}/status")
    public ApiResponse<UserVO> updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateStatusRequest request) {
        return ApiResponse.ok(userAdminService.updateStatus(id, request.status()));
    }

    @Operation(summary = "给用户分配角色")
    @PutMapping("/{id}/roles")
    public ApiResponse<UserVO> assignRoles(@PathVariable Long id, @Valid @RequestBody AssignRolesRequest request) {
        return ApiResponse.ok(userAdminService.assignRoles(id, request.roleIds()));
    }
}

