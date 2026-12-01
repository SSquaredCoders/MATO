package com.lshzzz.mato.model.admin;

import com.lshzzz.mato.model.users.Role;
import com.lshzzz.mato.model.users.Users;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Page;

public final class AdminDtos {
    private AdminDtos() {
    }

    public record PageResponse<T>(List<T> items, int page, int size, long totalElements, int totalPages) {
        public static <T> PageResponse<T> from(Page<T> page) {
            return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
        }
    }

    public record UserResponse(Long id, String userId, String nickname, Role role, boolean banned,
        LocalDateTime bannedAt, String banReason, String signupIp, String lastLoginIp,
        LocalDateTime lastLoginAt, LocalDateTime createdAt) {
        public static UserResponse from(Users user) {
            return new UserResponse(user.getId(), user.getUserId(), user.getNickname(), user.getRole(),
                user.isBanned(), user.getBannedAt(), user.getBanReason(), user.getSignupIp(),
                user.getLastLoginIp(), user.getLastLoginAt(), user.getCreatedAt());
        }
    }

    public record BanRequest(@Size(max = 255) String reason) {
    }

    public record IpBanRequest(@NotBlank @Size(max = 45) String ip, @Size(max = 255) String reason) {
    }

    public record IpBanResponse(Long id, String ip, String reason, String createdBy, LocalDateTime createdAt) {
        public static IpBanResponse from(IpBan ban) {
            return new IpBanResponse(ban.getId(), ban.getIp(), ban.getReason(), ban.getCreatedBy(), ban.getCreatedAt());
        }
    }

    public record MapResponse(Long id, String version, String name, String createdBy, String visibility,
        LocalDateTime createdAt) {
    }
}
