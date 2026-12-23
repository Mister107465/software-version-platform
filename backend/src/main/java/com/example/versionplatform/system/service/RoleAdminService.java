package com.example.versionplatform.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.auth.dto.AdminRequests.RoleVO;
import com.example.versionplatform.auth.dto.AdminRequests.RoleSaveRequest;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.system.entity.SysPermission;
import com.example.versionplatform.system.entity.SysRole;
import com.example.versionplatform.system.entity.SysRolePermission;
import com.example.versionplatform.system.mapper.SysPermissionMapper;
import com.example.versionplatform.system.mapper.SysRoleMapper;
import com.example.versionplatform.system.mapper.SysRolePermissionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RoleAdminService {

    private final SysRoleMapper roleMapper;
    private final SysPermissionMapper permissionMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final AuditService auditService;

    public List<RoleVO> listRoles() {
        List<SysPermission> permissions = listPermissions();
        Map<Long, String> permCode = permissions.stream().collect(Collectors.toMap(SysPermission::getId, SysPermission::getCode));
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getId));
        List<RoleVO> result = new ArrayList<>();
        for (SysRole role : roles) {
            List<SysRolePermission> links = rolePermissionMapper.selectList(
                    new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, role.getId()));
            List<Long> ids = links.stream().map(SysRolePermission::getPermissionId).filter(permCode::containsKey).toList();
            List<String> codes = ids.stream().map(permCode::get).toList();
            result.add(new RoleVO(role.getId(), role.getCode(), role.getName(), role.getDescription(), role.getBuiltIn(), ids, codes));
        }
        return result;
    }

    public List<SysPermission> listPermissions() {
        return permissionMapper.selectList(new LambdaQueryWrapper<SysPermission>().orderByAsc(SysPermission::getSort).orderByAsc(SysPermission::getId));
    }

    @Transactional
    public RoleVO createRole(RoleSaveRequest request) {
        Long exists = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>().eq(SysRole::getCode, request.code()));
        if (exists != null && exists > 0) {
            throw BusinessException.conflict("角色编码已存在");
        }
        SysRole role = new SysRole();
        role.setCode(request.code());
        role.setName(request.name().trim());
        role.setDescription(request.description());
        role.setBuiltIn(0);
        role.setCreatedAt(LocalDateTime.now());
        roleMapper.insert(role);
        replacePermissions(role.getId(), request.permissionIds());
        auditService.record("role", "create", "role", role.getId(), "新建角色 " + role.getCode());
        return toRoleVO(role, request.permissionIds());
    }

    @Transactional
    public RoleVO updateRole(Long roleId, RoleSaveRequest request) {
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) {
            throw BusinessException.notFound("角色不存在");
        }
        if (Integer.valueOf(1).equals(role.getBuiltIn()) && "ADMIN".equals(role.getCode())) {
            throw BusinessException.badRequest("内置超级管理员角色不可修改");
        }
        if (!role.getCode().equals(request.code())) {
            Long exists = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>()
                    .eq(SysRole::getCode, request.code()).ne(SysRole::getId, roleId));
            if (exists != null && exists > 0) {
                throw BusinessException.conflict("角色编码已存在");
            }
            if (Integer.valueOf(1).equals(role.getBuiltIn())) {
                throw BusinessException.badRequest("内置角色编码不可修改");
            }
            role.setCode(request.code());
        }
        role.setName(request.name().trim());
        role.setDescription(request.description());
        roleMapper.updateById(role);
        replacePermissions(roleId, request.permissionIds());
        auditService.record("role", "update", "role", roleId, "修改角色 " + role.getCode());
        return toRoleVO(role, request.permissionIds());
    }

    private void replacePermissions(Long roleId, List<Long> permissionIds) {
        rolePermissionMapper.delete(new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, roleId));
        if (permissionIds == null) {
            return;
        }
        List<Long> validIds = new ArrayList<>(new LinkedHashSet<>(permissionIds));
        LocalDateTime now = LocalDateTime.now();
        for (Long pid : validIds) {
            if (pid == null || permissionMapper.selectById(pid) == null) {
                throw BusinessException.badRequest("权限不存在：" + pid);
            }
            SysRolePermission link = new SysRolePermission();
            link.setRoleId(roleId);
            link.setPermissionId(pid);
            link.setCreatedAt(now);
            rolePermissionMapper.insert(link);
        }
    }

    private RoleVO toRoleVO(SysRole role, List<Long> requestedIds) {
        List<SysRolePermission> links = rolePermissionMapper.selectList(
                new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, role.getId()));
        List<Long> ids = links.stream().map(SysRolePermission::getPermissionId).toList();
        Map<Long, String> codeMap = listPermissions().stream().collect(Collectors.toMap(SysPermission::getId, SysPermission::getCode));
        List<String> codes = ids.stream().map(codeMap::get).filter(Objects::nonNull).toList();
        return new RoleVO(role.getId(), role.getCode(), role.getName(), role.getDescription(), role.getBuiltIn(), ids, codes);
    }
}

