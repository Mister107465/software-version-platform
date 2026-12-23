package com.example.versionplatform.security;

import com.example.versionplatform.system.entity.SysPermission;
import com.example.versionplatform.system.entity.SysRole;
import com.example.versionplatform.system.entity.SysUser;
import com.example.versionplatform.system.mapper.SysPermissionMapper;
import com.example.versionplatform.system.mapper.SysRoleMapper;
import com.example.versionplatform.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthUserLoader {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysPermissionMapper permissionMapper;

    public Optional<UserPrincipal> loadById(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            return Optional.empty();
        }
        List<String> roles = roleMapper.selectByUserId(userId).stream().map(SysRole::getCode).toList();
        List<String> permissions = permissionMapper.selectByUserId(userId).stream().map(SysPermission::getCode).toList();
        return Optional.of(new UserPrincipal(user.getId(), user.getUsername(), user.getPasswordHash(),
                user.getNickname(), "ACTIVE".equals(user.getStatus()), roles, permissions));
    }
}

