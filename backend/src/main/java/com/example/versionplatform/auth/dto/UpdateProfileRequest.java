package com.example.versionplatform.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @Size(max = 64, message = "昵称最多 64 个字符") String nickname,
        @Email(message = "邮箱格式不正确") @Size(max = 128, message = "邮箱最多 128 个字符") String email,
        @Size(max = 512, message = "头像地址过长") String avatar) {
}

