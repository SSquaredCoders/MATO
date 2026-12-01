package com.lshzzz.mato.model.users;

import java.util.Collection;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

@Getter
public class CustomUserDetails implements UserDetails {

    private final String username;
    private final String nickname;
    private final Collection<? extends GrantedAuthority> authorities;
    private final String password;
    private final boolean accountNonLocked;

    public CustomUserDetails(String username, String nickname,
        Collection<? extends GrantedAuthority> authorities) {
        this.username = username;
        this.nickname = nickname;
        this.authorities = authorities;
        this.password = null;
        this.accountNonLocked = true;
    }

    // Users 엔티티 기반 생성자 (로그인 시 사용)
    public CustomUserDetails(Users user) {
        this.username = user.getUserId();
        this.nickname = user.getNickname();
        this.authorities = user.getRole().getGrantedAuthorities();
        this.password = user.getPassword();
        this.accountNonLocked = !user.isBanned();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return accountNonLocked;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}