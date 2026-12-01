package com.lshzzz.mato.utils.users.filter;

import com.lshzzz.mato.exception.CustomException;
import com.lshzzz.mato.exception.ErrorCode;
import com.lshzzz.mato.model.users.Users;
import com.lshzzz.mato.service.users.AccountAccessService;
import com.lshzzz.mato.service.users.RefreshTokenService;
import com.lshzzz.mato.utils.users.AuthTokenPolicy;
import com.lshzzz.mato.utils.users.JwtUtil;
import com.lshzzz.mato.utils.users.SecurityErrorResponse;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

@RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {
    private final JwtUtil jwtUtil;
    private final RefreshTokenService refreshTokenService;
    private final AccountAccessService accountAccessService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
        FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                String token = header.substring(7);
                try {
                    if (!AuthTokenPolicy.ACCESS_CATEGORY.equals(jwtUtil.getCategory(token))) {
                        throw new CustomException(ErrorCode.UNAUTHORIZED);
                    }
                } catch (ExpiredJwtException expired) {
                    if (!AuthTokenPolicy.ACCESS_CATEGORY.equals(expired.getClaims().get("category"))) {
                        throw new CustomException(ErrorCode.UNAUTHORIZED);
                    }
                    token = refresh(expired.getClaims().get("username", String.class), response);
                }
                var authentication = accountAccessService.authenticate(token);
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (CustomException exception) {
                SecurityContextHolder.clearContext();
                SecurityErrorResponse.write(response, exception.getErrorCode());
                return;
            } catch (JwtException | IllegalArgumentException exception) {
                SecurityContextHolder.clearContext();
                SecurityErrorResponse.write(response, ErrorCode.UNAUTHORIZED);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private String refresh(String username, HttpServletResponse response) {
        Users user = accountAccessService.requireActiveUser(username);
        String stored = refreshTokenService.getRefreshToken(username);
        if (stored == null
            || !AuthTokenPolicy.REFRESH_CATEGORY.equals(jwtUtil.getCategory(stored))
            || !username.equals(jwtUtil.getUsername(stored))) {
            throw new CustomException(ErrorCode.UNAUTHORIZED);
        }
        String access = jwtUtil.createJwt(AuthTokenPolicy.ACCESS_CATEGORY, username, user.getNickname(),
            user.getRole().name(), AuthTokenPolicy.ACCESS_TOKEN_TTL);
        String refresh = jwtUtil.createJwt(AuthTokenPolicy.REFRESH_CATEGORY, username, user.getNickname(),
            user.getRole().name(), AuthTokenPolicy.REFRESH_TOKEN_TTL);
        refreshTokenService.deleteRefreshToken(username);
        refreshTokenService.saveRefreshToken(username, refresh, AuthTokenPolicy.REFRESH_TOKEN_TTL);
        response.setHeader("Authorization", "Bearer " + access);
        return access;
    }
}
