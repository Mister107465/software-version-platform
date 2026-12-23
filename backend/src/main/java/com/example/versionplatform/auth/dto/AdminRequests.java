package com.example.versionplatform.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class AdminRequests {

    private AdminRequests() {
    }

    public record UpdateStatusRequest(@NotBlank(message = "状态不能为空") String status) {
    }

    public record AssignRolesRequest(@NotNull(message = "角色列表不能为空") List<Long> roleIds) {
    }

    public record RoleSaveRequest(
            @NotBlank(message = "角色编码不能为空")
            @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,31}$", message = "角色编码需为大写字母、数字、下划线，2-32 位")
            String code,
            @NotBlank(message = "角色名称不能为空") @Size(max = 64) String name,
            @Size(max = 255) String description,
            List<Long> permissionIds) {
    }

    public record RoleVO(Long id, String code, String name, String description, Integer builtIn,
                         List<Long> permissionIds, List<String> permissionCodes) {
    }
}

