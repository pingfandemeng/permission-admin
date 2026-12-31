package com.example.permission.security;

import com.example.permission.common.constant.Constants;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serializable;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 登录用户主体：存入 Redis 会话，也作为 SecurityContext 的 principal
 */
@Data
@NoArgsConstructor
public class LoginUser implements UserDetails, Serializable {

    private static final long serialVersionUID = 1L;

    /** 用户ID */
    private Long userId;
    /** 用户名 */
    private String username;
    /** 昵称 */
    private String nickname;
    /** 密码不写入 Redis 会话，仅满足 UserDetails 契约 */
    @JsonIgnore
    private String password;
    /** 账号状态：0 正常，1 停用 */
    private Integer status;
    /** 是否需要强制修改初始密码（登录时快照；改密后会话会被清空） */
    private Boolean needChangePwd;
    /** 角色标识集合，如 [admin] */
    private List<String> roles = Collections.emptyList();
    /** 权限标识集合，如 [system:user:list, ...]；超管为 [*:*:*] */
    private List<String> permissions = Collections.emptyList();
    /** 当前请求的 JWT（不持久化到 Redis 也不返回前端） */
    private transient String token;

    /** 登录时间戳（秒级，用于 TTL 计算） */
    private Long loginTime;

    /** 最近一笔临时授权到期时间（毫秒），到期后需重算权限 */
    private Long tempAuthExpireAt;

    @JsonIgnore
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return permissions.stream()
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
    }

    @JsonIgnore
    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @JsonIgnore
    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @JsonIgnore
    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @JsonIgnore
    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @JsonIgnore
    @Override
    public boolean isEnabled() {
        return status == null || status == 0;
    }

    @JsonIgnore
    public boolean isAdmin() {
        return roles != null && roles.contains(Constants.ROLE_ADMIN);
    }
}
