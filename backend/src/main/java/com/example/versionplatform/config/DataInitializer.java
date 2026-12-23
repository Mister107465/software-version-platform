package com.example.versionplatform.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.system.entity.SysPermission;
import com.example.versionplatform.system.entity.SysRole;
import com.example.versionplatform.system.entity.SysRolePermission;
import com.example.versionplatform.system.entity.SysUser;
import com.example.versionplatform.system.entity.SysUserRole;
import com.example.versionplatform.system.mapper.SysPermissionMapper;
import com.example.versionplatform.system.mapper.SysRoleMapper;
import com.example.versionplatform.system.mapper.SysRolePermissionMapper;
import com.example.versionplatform.system.mapper.SysUserMapper;
import com.example.versionplatform.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 初始化权限点、内置角色与演示账号（幂等）。
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final SysPermissionMapper permissionMapper;
    private final SysRoleMapper roleMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties appProperties;

    private record Perm(String code, String name, String type, int sort) {
    }

    private static final List<Perm> PERMISSIONS = List.of(
            new Perm("version:write", "维护软件与版本草稿", "API", 10),
            new Perm("version:submit", "提交版本审核", "API", 20),
            new Perm("version:review", "审核版本", "API", 30),
            new Perm("version:publish", "发布/弃用/召回版本", "API", 40),
            new Perm("dep:write", "维护依赖包与依赖版本", "API", 50),
            new Perm("dep:publish", "发布/下架依赖版本", "API", 60),
            new Perm("dep:resolve", "依赖解析预览", "API", 70),
            new Perm("dashboard:view", "查看管理概览", "API", 80),
            new Perm("user:manage", "管理用户", "API", 90),
            new Perm("role:manage", "管理角色与权限", "API", 100),
            new Perm("source:manage", "管理分发源", "API", 110),
            new Perm("audit:read", "查看审计日志", "API", 120)
    );

    private static final Map<String, List<String>> ROLE_PERMISSIONS = new LinkedHashMap<>();

    static {
        ROLE_PERMISSIONS.put("PUBLISHER", List.of("version:write", "version:submit", "dep:write", "dep:publish",
                "dep:resolve", "dashboard:view"));
        ROLE_PERMISSIONS.put("REVIEWER", List.of("version:review", "version:publish", "dep:resolve", "dashboard:view",
                "audit:read"));
        ROLE_PERMISSIONS.put("USER", List.of("dep:resolve"));
    }

    @Override
    @Transactional
    public void run(String... args) {
        initPermissions();
        initRoles();
        if (appProperties.isSeedDemo()) {
            initDemoUsers();
        }
    }

    private void initPermissions() {
        LocalDateTime now = LocalDateTime.now();
        for (Perm def : PERMISSIONS) {
            SysPermission existing = permissionMapper.selectOne(new LambdaQueryWrapper<SysPermission>()
                    .eq(SysPermission::getCode, def.code()));
            if (existing == null) {
                SysPermission permission = new SysPermission();
                permission.setCode(def.code());
                permission.setName(def.name());
                permission.setType(def.type());
                permission.setSort(def.sort());
                permission.setCreatedAt(now);
                permissionMapper.insert(permission);
            }
        }
    }

    private void initRoles() {
        LocalDateTime now = LocalDateTime.now();
        // 超级管理员拥有全部权限
        SysRole admin = ensureRole("ADMIN", "超级管理员", "拥有平台全部权限", 1, now);
        for (SysPermission permission : permissionMapper.selectList(null)) {
            ensureRolePermission(admin.getId(), permission.getId(), now);
        }
        for (Map.Entry<String, List<String>> entry : ROLE_PERMISSIONS.entrySet()) {
            SysRole role = switch (entry.getKey()) {
                case "PUBLISHER" -> ensureRole("PUBLISHER", "发布者", "维护软件版本与依赖草稿并提交审核", 1, now);
                case "REVIEWER" -> ensureRole("REVIEWER", "审核员", "审核发布版本、查看审计与概览", 1, now);
                default -> ensureRole("USER", "普通用户", "创建管理自己的实例、生成启动方案、上传日志", 1, now);
            };
            for (String code : entry.getValue()) {
                SysPermission permission = permissionMapper.selectOne(new LambdaQueryWrapper<SysPermission>()
                        .eq(SysPermission::getCode, code));
                if (permission != null) {
                    ensureRolePermission(role.getId(), permission.getId(), now);
                }
            }
        }
    }

    private SysRole ensureRole(String code, String name, String description, int builtIn, LocalDateTime now) {
        SysRole role = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getCode, code));
        if (role == null) {
            role = new SysRole();
            role.setCode(code);
            role.setName(name);
            role.setDescription(description);
            role.setBuiltIn(builtIn);
            role.setCreatedAt(now);
            roleMapper.insert(role);
        }
        return role;
    }

    private void ensureRolePermission(Long roleId, Long permissionId, LocalDateTime now) {
        Long count = rolePermissionMapper.selectCount(new LambdaQueryWrapper<SysRolePermission>()
                .eq(SysRolePermission::getRoleId, roleId).eq(SysRolePermission::getPermissionId, permissionId));
        if (count == null || count == 0) {
            SysRolePermission link = new SysRolePermission();
            link.setRoleId(roleId);
            link.setPermissionId(permissionId);
            link.setCreatedAt(now);
            rolePermissionMapper.insert(link);
        }
    }

    private void initDemoUsers() {
        LocalDateTime now = LocalDateTime.now();
        List<String> created = new ArrayList<>();
        ensureUser("admin", "Admin@123456", "平台管理员", "admin@example.com", "ADMIN", now, created);
        ensureUser("publisher", "Publisher@123", "版本发布员", "publisher@example.com", "PUBLISHER", now, created);
        ensureUser("reviewer", "Reviewer@123", "版本审核员", "reviewer@example.com", "REVIEWER", now, created);
        ensureUser("user", "User@123456", "演示用户", "user@example.com", "USER", now, created);
        if (!created.isEmpty()) {
            log.info("已初始化演示账号：{}（初始密码见项目 README）", created);
        }
    }

    private void ensureUser(String username, String rawPassword, String nickname, String email, String roleCode,
                            LocalDateTime now, List<String> created) {
        SysUser existing = userMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (existing != null) {
            return;
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setNickname(nickname);
        user.setEmail(email);
        user.setStatus("ACTIVE");
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        user.setDeleted(0);
        userMapper.insert(user);
        SysRole role = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getCode, roleCode));
        if (role != null) {
            SysUserRole relation = new SysUserRole();
            relation.setUserId(user.getId());
            relation.setRoleId(role.getId());
            relation.setCreatedAt(now);
            userRoleMapper.insert(relation);
        }
        created.add(username);
    }
}
