package com.example.versionplatform.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class UserPrincipal implements UserDetails {

    private final Long id;
    private final String username;
    private final String passwordHash;
    private final String nickname;
    private final boolean active;
    private final List<String> roleCodes;
    private final List<String> permissions;
    private final List<GrantedAuthority> authorities;

    public UserPrincipal(Long id, String username, String passwordHash, String nickname, boolean active,
                         List<String> roleCodes, List<String> permissions) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.nickname = nickname;
        this.active = active;
        this.roleCodes = List.copyOf(roleCodes);
        this.permissions = List.copyOf(permissions);
        List<GrantedAuthority> list = new ArrayList<>();
        for (String role : roleCodes) {
            list.add(new SimpleGrantedAuthority("ROLE_" + role));
        }
        for (String permission : permissions) {
            list.add(new SimpleGrantedAuthority(permission));
        }
        this.authorities = List.copyOf(list);
    }

    public Long getId() {
        return id;
    }

    public String getNickname() {
        return nickname;
    }

    public List<String> getRoleCodes() {
        return roleCodes;
    }

    public List<String> getPermissions() {
        return permissions;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}

