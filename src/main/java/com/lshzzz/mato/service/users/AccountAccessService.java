package com.lshzzz.mato.service.users;

import com.lshzzz.mato.exception.CustomException;
import com.lshzzz.mato.exception.ErrorCode;
import com.lshzzz.mato.model.users.CustomUserDetails;
import com.lshzzz.mato.model.users.Users;
import com.lshzzz.mato.repository.IpBanRepository;
import com.lshzzz.mato.repository.UsersRepository;
import com.lshzzz.mato.utils.users.AuthTokenPolicy;
import com.lshzzz.mato.utils.users.JwtUtil;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccountAccessService {
    private final UsersRepository usersRepository;
    private final IpBanRepository ipBanRepository;
    private final JwtUtil jwtUtil;

    public Users requireActiveUser(String userId) {
        Users user = usersRepository.findByUserIdAndDeletedAtIsNull(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.UNAUTHORIZED));
        if (user.isBanned()) {
            throw new CustomException(ErrorCode.USER_BANNED);
        }
        return user;
    }

    public void checkIp(String ip) {
        if (ipBanRepository.existsByIp(ip)) {
            throw new CustomException(ErrorCode.IP_BANNED);
        }
    }

    public UsernamePasswordAuthenticationToken authenticate(String token) {
        try {
            if (!AuthTokenPolicy.ACCESS_CATEGORY.equals(jwtUtil.getCategory(token))) {
                throw new CustomException(ErrorCode.UNAUTHORIZED);
            }
            Users user = requireActiveUser(jwtUtil.getUsername(token));
            CustomUserDetails principal = new CustomUserDetails(user.getUserId(), user.getNickname(),
                user.getRole().getGrantedAuthorities());
            return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        } catch (JwtException | IllegalArgumentException exception) {
            throw new CustomException(ErrorCode.UNAUTHORIZED);
        }
    }
}
