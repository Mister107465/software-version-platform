package com.example.versionplatform.auth.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.versionplatform.auth.dto.AuthResponse;
import com.example.versionplatform.auth.dto.ChangePasswordRequest;
import com.example.versionplatform.auth.dto.LoginRequest;
import com.example.versionplatform.auth.dto.RegisterRequest;
import com.example.versionplatform.auth.dto.UpdateProfileRequest;
import com.example.versionplatform.auth.dto.UserVO;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.config.AppProperties;
import com.example.versionplatform.security.AuthUserLoader;
import com.example.versionplatform.security.JwtService;
import com.example.versionplatform.security.UserPrincipal;
import com.example.versionplatform.system.entity.SysPermission;
import com.example.versionplatform.system.entity.SysRefreshToken;
import com.example.versionplatform.system.entity.SysRole;
import com.example.versionplatform.system.entity.SysUser;
import com.example.versionplatform.system.entity.SysUserRole;
import com.example.versionplatform.system.mapper.SysRefreshTokenMapper;
import com.example.versionplatform.system.mapper.SysRoleMapper;
import com.example.versionplatform.system.mapper.SysPermissionMapper;
import com.example.versionplatform.system.mapper.SysUserMapper;
import com.example.versionplatform.system.mapper.SysUserRoleMapper;
import com.example.versionplatform.system.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysPermissionMapper permissionMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRefreshTokenMapper refreshTokenMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthUserLoader authUserLoader;
    private final AppProperties appProperties;
    private final AuditService auditService;

    private final SecureRandom secureRandom = new SecureRandom();

    @Transactional
    public UserVO register(RegisterRequest request) {
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, request.username()));
        if (exists != null && exists > 0) {
            throw BusinessException.conflict("用户名已被占用");
        }
        LocalDateTime now = LocalDateTime.now();
        SysUser user = new SysUser();
        user.setUsername(request.username().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setNickname(StringUtils.hasText(request.nickname()) ? request.nickname().trim() : request.username().trim());
        user.setEmail(StringUtils.hasText(request.email()) ? request.email().trim() : null);
        user.setStatus("ACTIVE");
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        user.setDeleted(0);
        userMapper.insert(user);

        SysRole defaultRole = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getCode, "USER"));
        if (defaultRole == null) {
            throw new IllegalStateException("系统缺少默认角色 USER，请检查初始化数据");
        }
        SysUserRole relation = new SysUserRole();
        relation.setUserId(user.getId());
        relation.setRoleId(defaultRole.getId());
        relation.setCreatedAt(now);
        userRoleMapper.insert(relation);

        auditService.recordAs(user.getUsername(), user.getId(), "SUCCESS", "auth", "register", "user", user.getId(),
                "新用户注册");
        return buildUserVO(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, request.username().trim())
                .eq(SysUser::getDeleted, 0));
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            auditService.recordAs(request.username(), user == null ? null : user.getId(), "FAILURE",
                    "auth", "login", "user", user == null ? null : user.getId(), "用户名或密码错误");
            throw BusinessException.unauthorized("用户名或密码错误");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            auditService.recordAs(user.getUsername(), user.getId(), "FAILURE", "auth", "login", "user",
                    user.getId(), "账号已停用");
            throw BusinessException.forbidden("账号已停用，请联系管理员");
        }
        LocalDateTime now = LocalDateTime.now();
        user.setLastLoginAt(now);
        user.setUpdatedAt(now);
        userMapper.updateById(user);
        auditService.recordAs(user.getUsername(), user.getId(), "SUCCESS", "auth", "login", "user", user.getId(),
                "登录成功");
        return issueAuthResponse(user);
    }

    @Transactional
    public AuthResponse refresh(String refreshToken) {
        String hash = sha256(refreshToken);
        SysRefreshToken stored = refreshTokenMapper.selectOne(new LambdaQueryWrapper<SysRefreshToken>()
                .eq(SysRefreshToken::getTokenHash, hash));
        LocalDateTime now = LocalDateTime.now();
        if (stored == null || Integer.valueOf(1).equals(stored.getRevoked()) || stored.getExpiresAt().isBefore(now)) {
            throw BusinessException.unauthorized("登录已失效，请重新登录");
        }
        int revoked = refreshTokenMapper.update(null, new LambdaUpdateWrapper<SysRefreshToken>()
                .eq(SysRefreshToken::getId, stored.getId()).eq(SysRefreshToken::getRevoked, 0)
                .set(SysRefreshToken::getRevoked, 1));
        if (revoked == 0) {
            throw BusinessException.unauthorized("登录已失效，请重新登录");
        }
        SysUser user = userMapper.selectById(stored.getUserId());
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            throw BusinessException.unauthorized("登录已失效，请重新登录");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw BusinessException.forbidden("账号已停用，请联系管理员");
        }
        return issueAuthResponse(user);
    }

    public void logout(String refreshToken) {
        if (!StringUtils.hasText(refreshToken)) {
            return;
        }
        refreshTokenMapper.update(null, new LambdaUpdateWrapper<SysRefreshToken>()
                .eq(SysRefreshToken::getTokenHash, sha256(refreshToken)).set(SysRefreshToken::getRevoked, 1));
    }

    public UserVO me(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            throw BusinessException.unauthorized("用户不存在");
        }
        return buildUserVO(user);
    }

    @Transactional
    public UserVO updateProfile(Long userId, UpdateProfileRequest request) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            throw BusinessException.notFound("用户不存在");
        }
        if (request.nickname() != null) {
            user.setNickname(request.nickname().trim());
        }
        if (request.email() != null) {
            user.setEmail(StringUtils.hasText(request.email()) ? request.email().trim() : null);
        }
        if (request.avatar() != null) {
            user.setAvatar(StringUtils.hasText(request.avatar()) ? request.avatar().trim() : null);
        }
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        auditService.record("auth", "update-profile", "user", userId, "修改个人资料");
        return buildUserVO(user);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            throw BusinessException.notFound("用户不存在");
        }
        if (!passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
            throw BusinessException.badRequest("原密码不正确");
        }
        if (request.oldPassword().equals(request.newPassword())) {
            throw BusinessException.badRequest("新密码不能与原密码相同");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        revokeAllTokens(userId);
        auditService.record("auth", "change-password", "user", userId, "修改密码并注销全部会话");
    }

    public void revokeAllTokens(Long userId) {
        refreshTokenMapper.update(null, new LambdaUpdateWrapper<SysRefreshToken>()
                .eq(SysRefreshToken::getUserId, userId).eq(SysRefreshToken::getRevoked, 0)
                .set(SysRefreshToken::getRevoked, 1));
    }

    public UserVO buildUserVO(SysUser user) {
        List<String> roles = roleMapper.selectByUserId(user.getId()).stream().map(SysRole::getCode).toList();
        List<String> permissions = permissionMapper.selectByUserId(user.getId()).stream()
                .map(SysPermission::getCode).toList();
        return new UserVO(user.getId(), user.getUsername(), user.getNickname(), user.getEmail(), user.getAvatar(),
                user.getStatus(), roles, permissions, user.getLastLoginAt(), user.getCreatedAt());
    }

    private AuthResponse issueAuthResponse(SysUser user) {
        UserPrincipal principal = authUserLoader.loadById(user.getId())
                .orElseThrow(() -> BusinessException.unauthorized("用户不存在或已停用"));
        String accessToken = jwtService.generateAccessToken(principal);
        String refreshToken = createRefreshToken(user.getId());
        return new AuthResponse(accessToken, refreshToken, "Bearer", jwtService.getAccessTokenSeconds(),
                buildUserVO(user));
    }

    private String createRefreshToken(Long userId) {
        byte[] random = new byte[48];
        secureRandom.nextBytes(random);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        SysRefreshToken token = new SysRefreshToken();
        token.setUserId(userId);
        token.setTokenHash(sha256(raw));
        token.setExpiresAt(LocalDateTime.now().plusDays(appProperties.getJwt().getRefreshTokenDays()));
        token.setRevoked(0);
        token.setCreatedAt(LocalDateTime.now());
        refreshTokenMapper.insert(token);
        return raw;
    }

    public static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
