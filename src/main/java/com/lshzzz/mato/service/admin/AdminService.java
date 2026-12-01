package com.lshzzz.mato.service.admin;

import com.lshzzz.mato.exception.CustomException;
import com.lshzzz.mato.exception.ErrorCode;
import com.lshzzz.mato.model.admin.AdminDtos.*;
import com.lshzzz.mato.model.admin.IpBan;
import com.lshzzz.mato.model.users.Role;
import com.lshzzz.mato.model.users.Users;
import com.lshzzz.mato.repository.IpBanRepository;
import com.lshzzz.mato.repository.MapRepository;
import com.lshzzz.mato.repository.UsersRepository;
import com.lshzzz.mato.repository.V2MapEntityRepository;
import com.lshzzz.mato.service.users.RefreshTokenService;
import com.lshzzz.mato.utils.users.ClientIpResolver;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminService {
    private final UsersRepository usersRepository;
    private final IpBanRepository ipBanRepository;
    private final MapRepository mapRepository;
    private final V2MapEntityRepository v2MapRepository;
    private final RefreshTokenService refreshTokenService;

    public PageResponse<UserResponse> getUsers(String query, int page, int size) {
        String pattern = searchPattern(query);
        return PageResponse.from(usersRepository.findAll((root, criteria, cb) ->
            cb.and(cb.isNull(root.get("deletedAt")), cb.or(
                cb.like(cb.lower(root.get("userId")), pattern, '\\'),
                cb.like(cb.lower(root.get("nickname")), pattern, '\\'),
                cb.like(root.get("signupIp"), pattern, '\\'),
                cb.like(root.get("lastLoginIp"), pattern, '\\')
            )), pageRequest(page, size)).map(UserResponse::from));
    }

    @Transactional
    public UserResponse banUser(long id, String reason) {
        Users user = getModeratableUser(id);
        user.ban(reason);
        refreshTokenService.deleteRefreshToken(user.getUserId());
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse unbanUser(long id) {
        Users user = getModeratableUser(id);
        user.unban();
        return UserResponse.from(user);
    }

    public PageResponse<IpBanResponse> getIpBans(int page, int size) {
        return PageResponse.from(ipBanRepository.findAll(pageRequest(page, size)).map(IpBanResponse::from));
    }

    @Transactional
    public IpBanResponse addIpBan(IpBanRequest request, String actor) {
        String ip = ClientIpResolver.normalize(request.ip());
        if (ipBanRepository.existsByIp(ip)) {
            throw new CustomException(ErrorCode.IP_ALREADY_BANNED);
        }
        try {
            return IpBanResponse.from(ipBanRepository.saveAndFlush(new IpBan(ip, request.reason(), actor)));
        } catch (DataIntegrityViolationException exception) {
            throw new CustomException(ErrorCode.IP_ALREADY_BANNED);
        }
    }

    @Transactional
    public void removeIpBan(long id) {
        IpBan ban = ipBanRepository.findById(id)
            .orElseThrow(() -> new CustomException(ErrorCode.IP_BAN_NOT_FOUND));
        ipBanRepository.delete(ban);
    }

    public PageResponse<MapResponse> getMaps(String version, String query, int page, int size) {
        String pattern = searchPattern(query);
        PageRequest pageable = pageRequest(page, size);
        return switch (version) {
            case "v2" -> PageResponse.from(v2MapRepository.findAll((root, criteria, cb) -> cb.or(
                cb.like(cb.lower(root.get("name")), pattern, '\\'),
                cb.like(cb.lower(root.get("createdBy")), pattern, '\\')), pageable)
                .map(map -> new MapResponse(map.getId(), "v2", map.getName(), map.getCreatedBy(),
                    map.getVisibility(), map.getCreatedAt())));
            case "legacy" -> PageResponse.from(mapRepository.findAll((root, criteria, cb) -> cb.or(
                cb.like(cb.lower(root.get("name")), pattern, '\\'),
                cb.like(cb.lower(root.get("userId")), pattern, '\\')), pageable)
                .map(map -> new MapResponse(map.getId(), "legacy", map.getName(), map.getUserId(),
                    Boolean.TRUE.equals(map.getIsPublic()) ? "public" : "private", map.getCreatedAt())));
            default -> throw new CustomException(ErrorCode.INVALID_REQUEST);
        };
    }

    @Transactional
    public void deleteMap(String version, long id) {
        switch (version) {
            case "v2" -> v2MapRepository.delete(v2MapRepository.findById(id)
                .orElseThrow(() -> new CustomException(ErrorCode.MAP_NOT_FOUND)));
            case "legacy" -> mapRepository.delete(mapRepository.findById(id)
                .orElseThrow(() -> new CustomException(ErrorCode.MAP_NOT_FOUND)));
            default -> throw new CustomException(ErrorCode.INVALID_REQUEST);
        }
    }

    private Users getModeratableUser(long id) {
        Users user = usersRepository.findById(id)
            .filter(candidate -> candidate.getDeletedAt() == null)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
        if (user.getRole() == Role.ADMIN) {
            throw new CustomException(ErrorCode.ADMIN_PROTECTED);
        }
        return user;
    }

    private PageRequest pageRequest(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new CustomException(ErrorCode.INVALID_REQUEST);
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
    }

    private String searchPattern(String query) {
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return "%" + normalized.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
