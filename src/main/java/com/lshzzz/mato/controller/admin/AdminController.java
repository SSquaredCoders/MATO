package com.lshzzz.mato.controller.admin;

import com.lshzzz.mato.model.admin.AdminDtos.*;
import com.lshzzz.mato.model.v2.V2RoomSummary;
import com.lshzzz.mato.service.admin.AdminService;
import com.lshzzz.mato.service.v2.V2RoomEventPublisher;
import com.lshzzz.mato.service.v2.V2RoomRuntimeService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {
    private final AdminService adminService;
    private final V2RoomRuntimeService roomRuntimeService;
    private final V2RoomEventPublisher roomEventPublisher;

    @GetMapping("/users")
    public PageResponse<UserResponse> getUsers(@RequestParam(defaultValue = "") String q,
        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return adminService.getUsers(q, page, size);
    }

    @PutMapping("/users/{id}/ban")
    public UserResponse banUser(@PathVariable long id,
        @Valid @RequestBody(required = false) BanRequest request) {
        return adminService.banUser(id, request == null ? null : request.reason());
    }

    @DeleteMapping("/users/{id}/ban")
    public UserResponse unbanUser(@PathVariable long id) {
        return adminService.unbanUser(id);
    }

    @GetMapping("/ip-bans")
    public PageResponse<IpBanResponse> getIpBans(@RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size) {
        return adminService.getIpBans(page, size);
    }

    @PostMapping("/ip-bans")
    @ResponseStatus(HttpStatus.CREATED)
    public IpBanResponse addIpBan(@Valid @RequestBody IpBanRequest request, Principal principal) {
        return adminService.addIpBan(request, principal.getName());
    }

    @DeleteMapping("/ip-bans/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeIpBan(@PathVariable long id) {
        adminService.removeIpBan(id);
    }

    @GetMapping("/maps")
    public PageResponse<MapResponse> getMaps(@RequestParam(defaultValue = "v2") String version,
        @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size) {
        return adminService.getMaps(version, q, page, size);
    }

    @DeleteMapping("/maps/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMap(@PathVariable long id, @RequestParam(defaultValue = "v2") String version) {
        adminService.deleteMap(version, id);
    }

    @GetMapping("/rooms")
    public List<V2RoomSummary> getRooms() {
        return roomRuntimeService.getLobbyRooms();
    }

    @DeleteMapping("/rooms/{roomName}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void closeRoom(@PathVariable String roomName) {
        roomEventPublisher.publish(roomRuntimeService.closeRoom(roomName));
    }
}
