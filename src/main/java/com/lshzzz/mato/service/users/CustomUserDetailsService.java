package com.lshzzz.mato.service.users;

import com.lshzzz.mato.model.users.CustomUserDetails;
import com.lshzzz.mato.model.users.Users;
import com.lshzzz.mato.repository.UsersRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UsersRepository usersRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        // 데이터베이스에서 사용자 검색
        Users user = usersRepository.findByUserIdAndDeletedAtIsNull(email)
            .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        // UserDetails 객체 생성 및 반환
        return new CustomUserDetails(user);
    }
}