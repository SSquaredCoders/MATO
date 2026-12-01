package com.lshzzz.mato.controller.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lshzzz.mato.model.users.Role;
import com.lshzzz.mato.model.users.Users;
import com.lshzzz.mato.model.v2.V2CreateRoomRequest;
import com.lshzzz.mato.model.v2.V2MapSongDefinition;
import com.lshzzz.mato.model.v2.V2ServerEnvelope;
import com.lshzzz.mato.model.v2.persistence.V2MapEntity;
import com.lshzzz.mato.repository.IpBanRepository;
import com.lshzzz.mato.repository.MapRepository;
import com.lshzzz.mato.repository.UsersRepository;
import com.lshzzz.mato.repository.V2MapEntityRepository;
import com.lshzzz.mato.repository.V2MapSongEntityRepository;
import com.lshzzz.mato.service.users.RefreshTokenService;
import com.lshzzz.mato.service.v2.V2RoomRuntimeService;
import com.lshzzz.mato.utils.users.AuthTokenPolicy;
import com.lshzzz.mato.utils.users.BanWebSocketInterceptor;
import com.lshzzz.mato.utils.users.JwtUtil;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminApiTest {
    @Autowired MockMvc mvc;
    @Autowired UsersRepository users;
    @Autowired IpBanRepository ipBans;
    @Autowired V2MapEntityRepository maps;
    @Autowired V2MapSongEntityRepository songs;
    @Autowired MapRepository legacyMaps;
    @Autowired EntityManager entityManager;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JwtUtil jwt;
    @Autowired ObjectMapper mapper;
    @Autowired V2RoomRuntimeService rooms;
    @Autowired BanWebSocketInterceptor socketInterceptor;
    @MockitoBean RefreshTokenService refreshTokens;
    @MockitoSpyBean SimpMessagingTemplate messaging;

    private Users admin;
    private Users user;
    private String adminToken;
    private String userToken;

    @BeforeEach
    void setUp() {
        admin = users.save(Users.builder().userId("test-admin").nickname("Admin").role(Role.ADMIN)
            .password(passwordEncoder.encode("test-password")).build());
        user = users.save(Users.builder().userId("test-user").nickname("Player").role(Role.USER)
            .password(passwordEncoder.encode("test-password")).build());
        adminToken = token(admin, "USER");
        userToken = token(user, "ADMIN");
    }

    @Test
    void adminAuthorizationUsesLiveDatabaseRoleNotTokenClaims() throws Exception {
        for (String endpoint : List.of("users", "ip-bans", "maps", "rooms")) {
            mvc.perform(get("/api/admin/" + endpoint))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("ADMIN_REQUIRED"));
            mvc.perform(get("/api/admin/" + endpoint).header("Authorization", userToken))
                .andExpect(status().isForbidden());
            mvc.perform(get("/api/admin/" + endpoint).header("Authorization", adminToken))
                .andExpect(status().isOk());
        }
        mvc.perform(get("/api/users/me").header("Authorization", adminToken))
            .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void ordinaryUserCannotCallAnyModerationAction() throws Exception {
        mvc.perform(put("/api/admin/users/{id}/ban", admin.getId()).header("Authorization", userToken))
            .andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/users/{id}/ban", user.getId()).header("Authorization", userToken))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/ip-bans").header("Authorization", userToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"ip\":\"203.0.113.1\"}"))
            .andExpect(status().isForbidden());
        for (String endpoint : List.of("ip-bans/1", "maps/1", "rooms/demo-room")) {
            mvc.perform(delete("/api/admin/" + endpoint).header("Authorization", userToken))
                .andExpect(status().isForbidden());
        }
    }

    @Test
    void banRejectsLoginAndExistingRestAndStompTokensUntilUnbanned() throws Exception {
        mvc.perform(put("/api/admin/users/{id}/ban", user.getId()).header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"test moderation\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.banned").value(true))
            .andExpect(jsonPath("$.banReason").value("test moderation"));
        verify(refreshTokens).deleteRefreshToken(user.getUserId());

        mvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"test-user\",\"password\":\"test-password\"}"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("USER_BANNED"));
        mvc.perform(post("/login").param("username", "test-user").param("password", "test-password"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("USER_BANNED"));
        mvc.perform(get("/api/users/me").header("Authorization", userToken))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("USER_BANNED"));
        assertThatThrownBy(() -> connect(userToken, "198.51.100.1"))
            .isInstanceOf(MessageDeliveryException.class).hasMessageContaining("USER_BANNED");

        mvc.perform(delete("/api/admin/users/{id}/ban", user.getId()).header("Authorization", adminToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.banned").value(false));
        mvc.perform(get("/api/users/me").header("Authorization", userToken)).andExpect(status().isOk());
        assertThat(connect(userToken, "198.51.100.1").getUser().getName()).isEqualTo(user.getUserId());
    }

    @Test
    void deletedUsersAndMalformedOrRefreshTokensCannotAuthenticate() throws Exception {
        user.delete();
        mvc.perform(get("/api/users/me").header("Authorization", userToken))
            .andExpect(status().isUnauthorized());
        assertThatThrownBy(() -> connect(userToken, "198.51.100.1"))
            .hasMessageContaining("UNAUTHORIZED");
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer invalid"))
            .andExpect(status().isUnauthorized());
        String refresh = jwt.createJwt(AuthTokenPolicy.REFRESH_CATEGORY, admin.getUserId(), "Admin",
            "ADMIN", AuthTokenPolicy.REFRESH_TOKEN_TTL);
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + refresh))
            .andExpect(status().isUnauthorized());
        assertThatThrownBy(() -> connect("Bearer " + refresh, "198.51.100.1"))
            .hasMessageContaining("UNAUTHORIZED");
    }

    @Test
    void existingStompSessionCannotSendAfterAccountBan() {
        var connected = connect(userToken, "198.51.100.1");
        user.ban("test");
        var send = StompHeaderAccessor.create(StompCommand.SEND);
        send.setUser(connected.getUser());
        send.setSessionAttributes(connected.getSessionAttributes());
        send.setDestination("/app/v2/game.send");
        assertThatThrownBy(() -> socketInterceptor.preSend(
            MessageBuilder.createMessage(new byte[0], send.getMessageHeaders()), null))
            .hasMessageContaining("USER_BANNED");
    }

    @Test
    void cannotBanSelfOrAnotherAdmin() throws Exception {
        Users other = users.save(Users.builder().userId("other-admin").nickname("Other").role(Role.ADMIN)
            .password("unused").build());
        for (Long id : List.of(admin.getId(), other.getId())) {
            mvc.perform(put("/api/admin/users/{id}/ban", id).header("Authorization", adminToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("ADMIN_PROTECTED"));
        }
        assertThat(admin.isBanned()).isFalse();
        assertThat(other.isBanned()).isFalse();
    }

    @Test
    void loginAndSignupRecordProxyIpAndUserSearchIsPaginated() throws Exception {
        mvc.perform(post("/api/users/register").header("CF-Connecting-IP", "203.0.113.8")
                .header("X-Forwarded-For", "192.0.2.1").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"userId":"new-user","password":"test-password","confirmPassword":"test-password","nickname":"New"}
                    """)).andExpect(status().isOk());
        mvc.perform(post("/api/users/login").header("X-Forwarded-For", "198.51.100.7, 127.0.0.1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"new-user\",\"password\":\"test-password\"}"))
            .andExpect(status().isOk()).andExpect(header().exists("Authorization"));
        mvc.perform(get("/api/admin/users").param("q", "new-user").param("size", "1")
                .header("Authorization", adminToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.items[0].signupIp").value("203.0.113.8"))
            .andExpect(jsonPath("$.items[0].lastLoginIp").value("198.51.100.7"))
            .andExpect(jsonPath("$.items[0].lastLoginAt").isNotEmpty())
            .andExpect(jsonPath("$.items[0].password").doesNotExist());
        mvc.perform(get("/api/admin/users").param("q", "198.51.100.7").header("Authorization", adminToken))
            .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/admin/users").param("size", "101").header("Authorization", adminToken))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/users").param("page", "bad").header("Authorization", adminToken))
            .andExpect(status().isBadRequest());
    }

    @Test
    void formLoginWorksAndRecordsClientIp() throws Exception {
        mvc.perform(post("/login").param("username", "test-user").param("password", "test-password")
                .header("CF-Connecting-IP", "203.0.113.44"))
            .andExpect(status().isOk()).andExpect(header().exists("Authorization"));
        assertThat(user.getLastLoginIp()).isEqualTo("203.0.113.44");
    }

    @Test
    void ipBanRejectsRestHandshakeAndConnectedStompFramesAndCanBeRemoved() throws Exception {
        var result = mvc.perform(post("/api/admin/ip-bans").header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ip\":\"2001:db8::1\",\"reason\":\"test\"}"))
            .andExpect(status().isCreated()).andReturn();
        long id = mapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(get("/api/admin/ip-bans").header("Authorization", adminToken))
            .andExpect(jsonPath("$.items[0].createdBy").value("test-admin"));
        mvc.perform(get("/api/users/check-userId").param("userId", "someone")
                .header("CF-Connecting-IP", "2001:0db8:0:0:0:0:0:1"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("IP_BANNED"));
        for (String path : List.of("/ws/game", "/ws/info")) {
            mvc.perform(get(path).header("X-Forwarded-For", "2001:db8::1, 127.0.0.1"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("IP_BANNED"));
        }
        assertThatThrownBy(() -> connect(null, "2001:db8:0:0:0:0:0:1"))
            .hasMessageContaining("IP_BANNED");
        mvc.perform(post("/api/admin/ip-bans").header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"ip\":\"2001:db8:0:0::1\"}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("IP_ALREADY_BANNED"));
        mvc.perform(delete("/api/admin/ip-bans/{id}", id).header("Authorization", adminToken))
            .andExpect(status().isNoContent());
        assertThat(connect(null, "2001:db8:0:0:0:0:0:1").getUser()).isNull();
    }

    @Test
    void invalidIpLiteralsAreRejectedWithoutResolvingHostnames() throws Exception {
        for (String ip : List.of("localhost", "1.2.3", "256.0.0.1", "127.1", "192.0.2.1/24", "fe80::1%1")) {
            mvc.perform(post("/api/admin/ip-bans").header("Authorization", adminToken)
                    .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(java.util.Map.of("ip", ip))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("INVALID_IP_ADDRESS"));
        }
    }

    @Test
    void adminListsAndDeletesOtherAuthorsMapsInBothStores() throws Exception {
        V2MapEntity map = createMap("private");
        long songId = map.getSongs().getFirst().getId();
        mvc.perform(get("/api/admin/maps").header("Authorization", adminToken).param("q", "Private"))
            .andExpect(jsonPath("$.items[0].createdBy").value("Player"))
            .andExpect(jsonPath("$.items[0].visibility").value("private"))
            .andExpect(jsonPath("$.items[0].version").value("v2"));
        mvc.perform(delete("/api/admin/maps/{id}", map.getId()).header("Authorization", adminToken))
            .andExpect(status().isNoContent());
        entityManager.flush();
        assertThat(maps.findById(map.getId())).isEmpty();
        assertThat(songs.findById(songId)).isEmpty();

        var legacy = legacyMaps.save(com.lshzzz.mato.model.map.Map.builder().userId(user.getUserId())
            .name("Legacy").description("test").isPublic(false).mapSongs(new ArrayList<>()).build());
        mvc.perform(get("/api/admin/maps").param("version", "legacy").header("Authorization", adminToken))
            .andExpect(jsonPath("$.items[0].createdBy").value(user.getUserId()));
        mvc.perform(delete("/api/admin/maps/{id}", legacy.getId()).param("version", "legacy")
                .header("Authorization", adminToken)).andExpect(status().isNoContent());
        assertThat(legacyMaps.findById(legacy.getId())).isEmpty();
    }

    @Test
    void viewerCannotImpersonateOwnerButPublicReadsAndOwnerEditsStillWork() throws Exception {
        V2MapEntity privateMap = createMap("private");
        mvc.perform(delete("/api/v2/maps/{id}", privateMap.getId()).param("viewer", "Player"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v2/maps/{id}", privateMap.getId()).param("viewer", "Player"))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/v2/maps/{id}/songs", privateMap.getId()).param("viewer", "Player"))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/v2/maps").param("viewer", "Player"))
            .andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/v2/maps/{id}", privateMap.getId()).header("Authorization", userToken))
            .andExpect(status().isOk());
        mvc.perform(delete("/api/v2/maps/{id}", privateMap.getId()).param("viewer", "Player")
                .header("Authorization", adminToken)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v2/rooms").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(new V2CreateRoomRequest("forged-private", "Player", privateMap.getId()))))
            .andExpect(status().isNotFound());

        V2MapEntity publicMap = createMap("public");
        mvc.perform(get("/api/v2/maps/{id}", publicMap.getId())).andExpect(status().isOk());
        mvc.perform(get("/api/v2/maps/{id}/songs", publicMap.getId())).andExpect(status().isOk());
        mvc.perform(delete("/api/v2/maps/{id}", privateMap.getId()).header("Authorization", userToken))
            .andExpect(status().isNoContent());
    }

    @Test
    void closingRoomRemovesRuntimeMembershipAndNotifiesClients() throws Exception {
        rooms.createRoom(new V2CreateRoomRequest("admin-close-test", "Player", null));
        rooms.joinRoom("close-session", "admin-close-test", "Player");
        mvc.perform(delete("/api/admin/rooms/admin-close-test").header("Authorization", adminToken))
            .andExpect(status().isNoContent());
        assertThat(rooms.getLobbyRooms()).noneMatch(room -> room.name().equals("admin-close-test"));
        assertThat(rooms.handleDisconnect("close-session")).isNull();
        var envelope = ArgumentCaptor.forClass(V2ServerEnvelope.class);
        verify(messaging).convertAndSend(eq("/topic/v2/rooms/admin-close-test"), envelope.capture());
        assertThat(envelope.getValue().type()).isEqualTo("room.closed");
        assertThat(envelope.getValue().payload().snapshot()).isNull();
        assertThat(envelope.getValue().payload().accepted()).isTrue();
        mvc.perform(get("/api/v2/rooms/admin-close-test")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/admin/rooms/admin-close-test").header("Authorization", adminToken))
            .andExpect(status().isNotFound());
    }

    private String token(Users account, String claimRole) {
        return "Bearer " + jwt.createJwt(AuthTokenPolicy.ACCESS_CATEGORY, account.getUserId(),
            account.getNickname(), claimRole, AuthTokenPolicy.ACCESS_TOKEN_TTL);
    }

    private StompHeaderAccessor connect(String authorization, String ip) {
        StompHeaderAccessor headers = StompHeaderAccessor.create(StompCommand.CONNECT);
        headers.setSessionId("test-session");
        headers.setSessionAttributes(new HashMap<>(java.util.Map.of("clientIp", ip)));
        if (authorization != null) {
            headers.setNativeHeader("Authorization", authorization);
        }
        headers.setLeaveMutable(true);
        socketInterceptor.preSend(MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders()), null);
        return headers;
    }

    private V2MapEntity createMap(String visibility) {
        return maps.saveAndFlush(V2MapEntity.create("Private map", "test", "Player", "normal", visibility,
            false, "author-order", "single-lock", "advance-on-correct", 30, 2, 8,
            List.of(new V2MapSongDefinition("hint", "title", "artist", List.of("answer")))));
    }
}
