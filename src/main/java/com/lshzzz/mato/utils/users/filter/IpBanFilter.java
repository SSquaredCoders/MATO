package com.lshzzz.mato.utils.users.filter;

import com.lshzzz.mato.exception.CustomException;
import com.lshzzz.mato.service.users.AccountAccessService;
import com.lshzzz.mato.utils.users.ClientIpResolver;
import com.lshzzz.mato.utils.users.SecurityErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.web.filter.OncePerRequestFilter;

@RequiredArgsConstructor
public class IpBanFilter extends OncePerRequestFilter {
    private final AccountAccessService accountAccessService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
        FilterChain chain) throws ServletException, IOException {
        try {
            accountAccessService.checkIp(ClientIpResolver.resolve(request));
        } catch (CustomException exception) {
            SecurityErrorResponse.write(response, exception.getErrorCode());
            return;
        }
        chain.doFilter(request, response);
    }
}
