package com.example.versionplatform.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.versionplatform.auth.dto.UserVO;
import com.example.versionplatform.auth.service.AuthService;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.common.PageResult;
import com.example.versionplatform.security.SecurityUtil;
import com.example.versionplatform.system.entity.SysRole;
import com.example.versionplatform.system.entity.SysUser;
import com.example.versionplatform.system.entity.SysUserRole;
import com.example.versionplatform.system.mapper.SysRoleMapper;
import com.example.versionplatform.system.mapper.SysUserMapper;
import com.example.versionplatform.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class UserAdminService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final AuthService authService;
    private final AuditService auditService;

    public PageResult<UserVO> page(long pageNum, long pageSize, String keyword, String status) {
        long pn = Math.max(1, pageNum);
        long ps = Math.min(100, Math.max(1, pageSize));
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getDeleted, 0);
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(SysUser::getUsername, kw)
                    .or().like(SysUser::getNickname, kw)
                    .or().like(SysUser::getEmail, kw));
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(SysUser::getStatus, status.trim());
        }
        wrapper.orderByDesc(SysUser::getId);
        Page<SysUser> page = userMapper.selectPage(new Page<>(pn, ps), wrapper);
        List<UserVO> records = page.getRecords().stream().map(authService::buildUserVO).toList();
        return PageResult.of(records, page.getTotal(), pn, ps);
    }

    @Transactional
    public UserVO updateStatus(Long userId, String status) {
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw BusinessException.badRequest("状态只能是 ACTIVE 或 DISABLED");
        }
        SysUser user = userMapper.selectById(userId);
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            throw BusinessException.notFound("用户不存在");
        }
        if (Objects.equals(userId, SecurityUtil.currentUserId()) && "DISABLED".equals(status)) {
            throw BusinessException.badRequest("不能停用当前登录账号");
        }
        if ("ADMIN".equals(roleCodeOf(userId)) && "DISABLED".equals(status)) {
            throw BusinessException.badRequest("不能停用超级管理员账号");
        }
        user.setStatus(status);
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        if ("DISABLED".equals(status)) {
            authService.revokeAllTokens(userId);
        }
        auditService.record("user", "update-status", "user", userId, "设置用户状态为 " + status);
        return authService.buildUserVO(user);
    }

    private String roleCodeOf(Long userId) {
        List<SysRole> roles = roleMapper.selectByUserId(userId);
        return roles.stream().anyMatch(r -> "ADMIN".equals(r.getCode())) ? "ADMIN" : null;
    }

    @Transactional
    public UserVO assignRoles(Long userId, List<Long> roleIds) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            throw BusinessException.notFound("用户不存在");
        }
        List<Long> distinctIds = roleIds == null ? List.of() : roleIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) {
            throw BusinessException.badRequest("至少需要保留一个角色");
        }
        for (Long roleId : distinctIds) {
            if (roleMapper.selectById(roleId) == null) {
                throw BusinessException.badRequest("角色不存在：" + roleId);
            }
        }
        boolean wasAdmin = roleCodeOf(userId) != null;
        boolean willAdmin = distinctIds.stream().anyMatch(id -> {
            SysRole role = roleMapper.selectById(id);
            return role != null && "ADMIN".equals(role.getCode());
        });
        if (wasAdmin && !willAdmin) {
            Long adminRoleId = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getCode, "ADMIN")).getId();
            Long adminCount = userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, adminRoleId));
            long activeAdmins = 0;
            if (adminCount != null) {
                for (SysUserRole ur : userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, adminRoleId))) {
                    SysUser u = userMapper.selectById(ur.getUserId());
                    if (u != null && "ACTIVE".equals(u.getStatus()) && !Objects.equals(u.getDeleted(), 1)) {
                        activeAdmins++;
                    }
                }
            }
            if (activeAdmins <= 1) {
                throw BusinessException.badRequest("系统至少需要保留一名超级管理员");
            }
        }
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId));
        LocalDateTime now = LocalDateTime.now();
        for (Long roleId : distinctIds) {
            SysUserRole relation = new SysUserRole();
            relation.setUserId(userId);
            relation.setRoleId(roleId);
            relation.setCreatedAt(now);
            userRoleMapper.insert(relation);
        }
        user.setUpdatedAt(now);
        userMapper.updateById(user);
        auditService.record("user", "assign-roles", "user", userId, "分配角色 " + distinctIds);
        return authService.buildUserVO(user);
    }
}

