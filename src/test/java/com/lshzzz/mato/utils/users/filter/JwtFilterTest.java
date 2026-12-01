package com.lshzzz.mato.utils.users.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lshzzz.mato.service.users.RefreshTokenService;
import com.lshzzz.mato.service.users.AccountAccessService;
import com.lshzzz.mato.model.users.Role;
import com.lshzzz.mato.model.users.Users;
import com.lshzzz.mato.model.users.CustomUserDetails;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import com.lshzzz.mato.utils.users.AuthTokenPolicy;
import com.lshzzz.mato.utils.users.JwtUtil;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class JwtFilterTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void expiredAccessSlidesRefreshSessionByThirtyDays() throws Exception {
        JwtUtil jwtUtil = mock(JwtUtil.class);
        RefreshTokenService refreshTokenService = mock(RefreshTokenService.class);
        AccountAccessService accountAccessService = mock(AccountAccessService.class);
        FilterChain filterChain = mock(FilterChain.class);
        JwtFilter filter = new JwtFilter(jwtUtil, refreshTokenService, accountAccessService);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader("Authorization", "Bearer expired-access");

        Claims claims = mock(Claims.class);
        when(claims.get("category")).thenReturn(AuthTokenPolicy.ACCESS_CATEGORY);
        when(claims.get("username", String.class)).thenReturn("user@example.com");
        when(jwtUtil.getCategory("expired-access"))
            .thenThrow(new ExpiredJwtException(null, claims, "expired"));
        Users user = Users.builder().userId("user@example.com").nickname("nickname").role(Role.USER).build();
        when(accountAccessService.requireActiveUser("user@example.com")).thenReturn(user);
        when(refreshTokenService.getRefreshToken("user@example.com"))
            .thenReturn("stored-refresh");
        when(jwtUtil.isExpired("stored-refresh")).thenReturn(false);
        when(jwtUtil.getCategory("stored-refresh"))
            .thenReturn(AuthTokenPolicy.REFRESH_CATEGORY);
        when(jwtUtil.getUsername("stored-refresh")).thenReturn("user@example.com");
        when(jwtUtil.createJwt(
            AuthTokenPolicy.ACCESS_CATEGORY,
            "user@example.com",
            "nickname",
            "USER",
            AuthTokenPolicy.ACCESS_TOKEN_TTL
        )).thenReturn("new-access");
        when(jwtUtil.createJwt(
            AuthTokenPolicy.REFRESH_CATEGORY,
            "user@example.com",
            "nickname",
            "USER",
            AuthTokenPolicy.REFRESH_TOKEN_TTL
        )).thenReturn("new-refresh");
        CustomUserDetails principal = new CustomUserDetails(user);
        when(accountAccessService.authenticate("new-access")).thenReturn(
            new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));

        filter.doFilterInternal(request, response, filterChain);

        verify(refreshTokenService).deleteRefreshToken("user@example.com");
        verify(refreshTokenService).saveRefreshToken(
            "user@example.com",
            "new-refresh",
            AuthTokenPolicy.REFRESH_TOKEN_TTL
        );
        verify(filterChain).doFilter(request, response);
        assertThat(response.getHeader("Authorization")).isEqualTo("Bearer new-access");
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName())
            .isEqualTo("user@example.com");
    }
}
