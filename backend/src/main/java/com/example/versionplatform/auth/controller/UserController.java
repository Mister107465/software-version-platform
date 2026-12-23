package com.example.versionplatform.auth.controller;

import com.example.versionplatform.auth.dto.ChangePasswordRequest;
import com.example.versionplatform.auth.dto.UpdateProfileRequest;
import com.example.versionplatform.auth.dto.UserVO;
import com.example.versionplatform.auth.service.AuthService;
import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.security.SecurityUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "个人中心")
@RestController
@RequestMapping("/api/v1/users/me")
@RequiredArgsConstructor
public class UserController {

    private final AuthService authService;

    @Operation(summary = "修改个人资料")
    @PutMapping
    public ApiResponse<UserVO> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.ok(authService.updateProfile(SecurityUtil.currentUserId(), request));
    }

    @Operation(summary = "修改密码（会注销全部会话）")
    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(SecurityUtil.currentUserId(), request);
        return ApiResponse.ok();
    }
}

