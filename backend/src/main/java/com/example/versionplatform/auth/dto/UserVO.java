package com.example.versionplatform.auth.dto;

import java.time.LocalDateTime;
import java.util.List;

public record UserVO(Long id, String username, String nickname, String email, String avatar, String status,
                     List<String> roles, List<String> permissions,
                     LocalDateTime lastLoginAt, LocalDateTime createdAt) {
}

