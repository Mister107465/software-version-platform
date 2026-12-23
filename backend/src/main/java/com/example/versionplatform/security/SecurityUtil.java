package com.example.versionplatform.security;

import com.example.versionplatform.common.BusinessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtil {

    private SecurityUtil() {
    }

    public static UserPrincipal currentUserOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
            return principal;
        }
        return null;
    }

    public static UserPrincipal requireUser() {
        UserPrincipal principal = currentUserOrNull();
        if (principal == null) {
            throw BusinessException.unauthorized("请先登录");
        }
        return principal;
    }

    public static Long currentUserId() {
        return requireUser().getId();
    }

    public static boolean hasAuthority(String authority) {
        UserPrincipal principal = currentUserOrNull();
        return principal != null && principal.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(authority));
    }

    public static boolean isAdmin() {
        return hasAuthority("ROLE_ADMIN");
    }

    public static void requireOwnerOrAdmin(Long ownerId, String resourceName) {
        UserPrincipal principal = requireUser();
        if (!principal.getId().equals(ownerId) && !isAdmin()) {
            throw BusinessException.forbidden("无权访问该" + resourceName);
        }
    }
}

