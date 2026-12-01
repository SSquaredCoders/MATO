package com.lshzzz.mato.service.v2;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lshzzz.mato.model.v2.V2CreateMapRequest;
import com.lshzzz.mato.model.v2.V2CreateRoomRequest;
import com.lshzzz.mato.model.v2.V2GamePhase;
import com.lshzzz.mato.model.v2.V2MapSongDefinition;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest(
    classes = V2ServiceTestApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.NONE
)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class V2RoomRuntimeServiceTest {

    @Autowired
    private V2MapCatalogService mapCatalogService;

    @Autowired
    private V2RoomRuntimeService roomRuntimeService;

    @BeforeEach
    void setUp() {
        mapCatalogService.resetForTests();
    }

    @Test
    void createsRoomWithNormalizedName() {
        var snapshot = roomRuntimeService.createRoom(
            new V2CreateRoomRequest(" Ranked Demo ", "guest-host", null)
        );

        assertThat(snapshot.roomName()).isEqualTo("ranked-demo");
        assertThat(snapshot.hostNickname()).isEqualTo("guest-host");
        assertThat(snapshot.participants()).isEmpty();
        assertThat(snapshot.phase()).isEqualTo(V2GamePhase.LOBBY);
    }

    @Test
    void startsDemoRoomAndAdvancesAfterCorrectAnswer() {
        roomRuntimeService.joinRoom("session-host", "demo-room", "host-01");
        roomRuntimeService.joinRoom("session-guest", "demo-room", "guest-01");
        roomRuntimeService.setReady("demo-room", "guest-01", true);

        var started = roomRuntimeService.startGame("demo-room", "host-01");
        assertThat(started.snapshot()).isNotNull();
        assertThat(started.snapshot().phase()).isEqualTo(V2GamePhase.PLAYING);
        assertThat(started.snapshot().round()).isEqualTo(1);
        assertThat(started.snapshot().currentPrompt()).isNotBlank();
        assertThat(started.snapshot().currentHint()).isNotBlank();
        assertThat(started.snapshot().hintRevealAt()).isNotBlank();

        var answered = roomRuntimeService.submitAnswer(
            "demo-room",
            "guest-01",
            "zankoku na tenshi no thesis"
        );

        assertThat(answered.type()).isEqualTo("game.answer.accepted");
        assertThat(answered.snapshot()).isNotNull();
        assertThat(answered.snapshot().round()).isEqualTo(2);
        assertThat(answered.chatMessage()).isNotNull();
        assertThat(answered.chatMessage().content()).isEqualTo("A Cruel Angel's Thesis - Yoko Takahashi");
        assertThat(answered.chatMessage().tone()).isEqualTo("correct");
        assertThat(answered.snapshot().participants())
            .filteredOn(participant -> participant.nickname().equals("guest-01"))
            .singleElement()
            .satisfies(participant -> assertThat(participant.score()).isEqualTo(1));
    }

    @Test
    void acceptsMultipleAliasesAndIgnoresWhitespaceInAnswers() {
        var createdMap = mapCatalogService.createMap(
            new V2CreateMapRequest(
                "Alias Queue",
                "multiple answer aliases",
                "host-01",
                "normal",
                "public",
                true,
                "author-order",
                "single-lock",
                "advance-on-correct",
                20,
                0,
                List.of(
                    new V2MapSongDefinition(
                        "Hint: first song",
                        "Never Gonna Give You Up",
                        "Rick Astley",
                        List.of("never gonna give you up", "rickroll")
                    ),
                    new V2MapSongDefinition(
                        "Hint: second song",
                        "Second Song",
                        "Codex",
                        List.of("second song")
                    )
                )
            )
        );

        roomRuntimeService.createRoom(
            new V2CreateRoomRequest("alias-room", "host-01", createdMap.id())
        );
        roomRuntimeService.joinRoom("session-host", "alias-room", "host-01");
        roomRuntimeService.joinRoom("session-guest", "alias-room", "guest-01");
        roomRuntimeService.setReady("alias-room", "host-01", true);
        roomRuntimeService.setReady("alias-room", "guest-01", true);
        roomRuntimeService.startGame("alias-room", "host-01");

        var answered = roomRuntimeService.submitAnswer(
            "alias-room",
            "guest-01",
            "nevergonnagiveyouup"
        );

        assertThat(answered.type()).isEqualTo("game.answer.accepted");
        assertThat(answered.snapshot()).isNotNull();
        assertThat(answered.snapshot().round()).isEqualTo(2);
    }

    @Test
    void removesGhostParticipantsFromDemoRoomSnapshot() {
        var initialSnapshot = roomRuntimeService.getRoomSnapshot("demo-room");

        assertThat(initialSnapshot.participants()).isEmpty();
        assertThat(roomRuntimeService.getLobbyRooms())
            .singleElement()
            .extracting("participantCount")
            .isEqualTo(0);

        roomRuntimeService.joinRoom("session-host", "demo-room", "host-01");

        var joinedSnapshot = roomRuntimeService.getRoomSnapshot("demo-room");
        assertThat(joinedSnapshot.participants())
            .extracting(participant -> participant.nickname())
            .containsExactly("host-01");

        roomRuntimeService.handleDisconnect("session-host");

        assertThat(roomRuntimeService.getLobbyRooms()).isEmpty();

        var recreatedSnapshot = roomRuntimeService.getRoomSnapshot("demo-room");
        assertThat(recreatedSnapshot.participants()).isEmpty();
    }

    @Test
    void removesCreatedRoomWhenLastParticipantLeaves() {
        roomRuntimeService.createRoom(new V2CreateRoomRequest("temp room", "maker", null));
        roomRuntimeService.joinRoom("session-maker", "temp-room", "maker");

        roomRuntimeService.handleDisconnect("session-maker");

        assertThat(roomRuntimeService.getLobbyRooms())
            .extracting("name")
            .doesNotContain("temp-room");
    }

    @Test
    void storesLobbyChatMessagesBeforeGameStarts() {
        roomRuntimeService.joinRoom("session-host", "demo-room", "host-01");

        var chatEvent = roomRuntimeService.submitAnswer("demo-room", "host-01", "test chat");

        assertThat(chatEvent.type()).isEqualTo("room.chat.message");
        assertThat(chatEvent.snapshot()).isNotNull();
        assertThat(chatEvent.chatMessage()).isNotNull();
        assertThat(chatEvent.chatMessage().content()).isEqualTo("test chat");
        assertThat(chatEvent.chatMessage().visibility()).isEqualTo("public");
    }

    @Test
    void createsRoomFromSelectedMap() {
        var createdMap = mapCatalogService.createMap(
            new V2CreateMapRequest(
                "Boss Battle",
                "host owned map",
                "host-01",
                "hard",
                "public",
                false,
                "author-order",
                "single-lock",
                "advance-on-correct",
                25,
                6,
                List.of(
                    new V2MapSongDefinition(
                        "Hint: CODE GEASS OP",
                        "COLORS",
                        "FLOW",
                        List.of("colors")
                    ),
                    new V2MapSongDefinition(
                        "Hint: Naruto opening",
                        "Haruka Kanata",
                        "ASIAN KUNG-FU GENERATION",
                        List.of("haruka kanata")
                    ),
                    new V2MapSongDefinition(
                        "Hint: SAO OP",
                        "crossing field",
                        "LiSA",
                        List.of("crossing field")
                    )
                )
            )
        );

        var snapshot = roomRuntimeService.createRoom(
            new V2CreateRoomRequest("boss queue", "host-01", createdMap.id())
        );

        assertThat(snapshot.map()).isNotNull();
        assertThat(snapshot.map().name()).isEqualTo("Boss Battle");
        assertThat(snapshot.totalRounds()).isEqualTo(3);
    }

    @Test
    void keepsRoundOpenForMultiScoreMapsUntilEveryoneAnswers() {
        var createdMap = mapCatalogService.createMap(
            new V2CreateMapRequest(
                "Free For All",
                "multi score map",
                "host-01",
                "normal",
                "public",
                false,
                "author-order",
                "multi-score",
                "timer-or-skip",
                18,
                0,
                List.of(
                    new V2MapSongDefinition(
                        "Hint: first song",
                        "File Round",
                        "Codex",
                        List.of("file round")
                    ),
                    new V2MapSongDefinition(
                        "Hint: second song",
                        "Second Round",
                        "Codex",
                        List.of("second round")
                    )
                )
            )
        );

        roomRuntimeService.createRoom(
            new V2CreateRoomRequest("ffa room", "host-01", createdMap.id())
        );
        roomRuntimeService.joinRoom("session-host", "ffa-room", "host-01");
        roomRuntimeService.joinRoom("session-guest", "ffa-room", "guest-01");
        roomRuntimeService.setReady("ffa-room", "host-01", true);
        roomRuntimeService.setReady("ffa-room", "guest-01", true);
        roomRuntimeService.startGame("ffa-room", "host-01");

        var firstCorrect = roomRuntimeService.submitAnswer(
            "ffa-room",
            "host-01",
            "file round"
        );

        assertThat(firstCorrect.snapshot()).isNotNull();
        assertThat(firstCorrect.snapshot().round()).isEqualTo(1);
        assertThat(firstCorrect.snapshot().participants())
            .filteredOn(participant -> participant.nickname().equals("host-01"))
            .singleElement()
            .satisfies(participant -> assertThat(participant.score()).isEqualTo(1));

        var secondCorrect = roomRuntimeService.submitAnswer(
            "ffa-room",
            "guest-01",
            "file round"
        );

        assertThat(secondCorrect.snapshot()).isNotNull();
        assertThat(secondCorrect.snapshot().round()).isEqualTo(2);
        assertThat(secondCorrect.snapshot().participants())
            .filteredOn(participant -> participant.nickname().equals("guest-01"))
            .singleElement()
            .satisfies(participant -> assertThat(participant.score()).isEqualTo(1));
    }

    @Test
    void advancesTimedRoundsAfterEnoughSkipVotes() {
        var createdMap = mapCatalogService.createMap(
            new V2CreateMapRequest(
                "Vote Skip",
                "skip vote threshold map",
                "host-01",
                "normal",
                "public",
                true,
                "author-order",
                "single-lock",
                "timer-or-skip",
                25,
                2,
                0,
                List.of(
                    new V2MapSongDefinition(
                        "Hint: first song",
                        "First Song",
                        "Codex",
                        List.of("first song")
                    ),
                    new V2MapSongDefinition(
                        "Hint: second song",
                        "Second Song",
                        "Codex",
                        List.of("second song")
                    )
                )
            )
        );

        roomRuntimeService.createRoom(
            new V2CreateRoomRequest("vote-room", "host-01", createdMap.id())
        );
        roomRuntimeService.joinRoom("session-host", "vote-room", "host-01");
        roomRuntimeService.joinRoom("session-guest", "vote-room", "guest-01");
        roomRuntimeService.setReady("vote-room", "host-01", true);
        roomRuntimeService.setReady("vote-room", "guest-01", true);
        roomRuntimeService.startGame("vote-room", "host-01");

        var firstVote = roomRuntimeService.requestSkipVote("vote-room", "host-01");

        assertThat(firstVote.snapshot()).isNotNull();
        assertThat(firstVote.snapshot().round()).isEqualTo(1);
        assertThat(firstVote.snapshot().skipVotesRequired()).isEqualTo(2);
        assertThat(firstVote.snapshot().currentSkipVotes()).isEqualTo(1);
        assertThat(firstVote.snapshot().skipVoterNicknames()).containsExactly("host-01");

        var secondVote = roomRuntimeService.requestSkipVote("vote-room", "guest-01");

        assertThat(secondVote.snapshot()).isNotNull();
        assertThat(secondVote.snapshot().round()).isEqualTo(2);
        assertThat(secondVote.snapshot().currentSkipVotes()).isEqualTo(0);
        assertThat(secondVote.snapshot().skipVoterNicknames()).isEmpty();
    }

    @Test
    void letsTheHostOverrideSkipSettingsInTheLobby() {
        var createdMap = mapCatalogService.createMap(
            new V2CreateMapRequest(
                "Room Settings",
                "host override map",
                "host-01",
                "normal",
                "public",
                true,
                "author-order",
                "single-lock",
                "advance-on-correct",
                25,
                3,
                0,
                List.of(
                    new V2MapSongDefinition(
                        "Hint: first song",
                        "First Song",
                        "Codex",
                        List.of("first song")
                    )
                )
            )
        );

        roomRuntimeService.createRoom(
            new V2CreateRoomRequest("settings-room", "host-01", createdMap.id())
        );
        roomRuntimeService.joinRoom("session-host", "settings-room", "host-01");

        var updated = roomRuntimeService.updateRoomSettings(
            "settings-room",
            "host-01",
            "random",
            "timer-or-skip",
            42,
            4,
            7
        );

        assertThat(updated.snapshot()).isNotNull();
        assertThat(updated.snapshot().songOrderMode()).isEqualTo("random");
        assertThat(updated.snapshot().showMediaControls()).isTrue();
        assertThat(updated.snapshot().answerMode()).isEqualTo("single-lock");
        assertThat(updated.snapshot().roundFlowMode()).isEqualTo("timer-or-skip");
        assertThat(updated.snapshot().roundTimeLimitSeconds()).isEqualTo(42);
        assertThat(updated.snapshot().configuredSkipVotesRequired()).isEqualTo(4);
        assertThat(updated.snapshot().hintRevealDelaySeconds()).isEqualTo(7);
        assertThat(updated.snapshot().skipVotesRequired()).isEqualTo(1);
    }

    @Test
    void blocksNonHostsFromUpdatingRoomSettings() {
        roomRuntimeService.createRoom(new V2CreateRoomRequest("settings-room", "host-01", null));
        roomRuntimeService.joinRoom("session-host", "settings-room", "host-01");
        roomRuntimeService.joinRoom("session-guest", "settings-room", "guest-01");

        var rejected = roomRuntimeService.updateRoomSettings(
            "settings-room",
            "guest-01",
            null,
            "timer-or-skip",
            null,
            2,
            null
        );

        assertThat(rejected.type()).isEqualTo("error");
        assertThat(rejected.snapshot()).isNotNull();
    }

    @Test
    void extendsRoundTimeWhenClipLengthExceedsDefault() {
        var createdMap = mapCatalogService.createMap(
            new V2CreateMapRequest(
                "Timed Queue",
                "clip length decides round time",
                "host-01",
                "normal",
                "public",
                true,
                "author-order",
                "single-lock",
                "timer-or-skip",
                5,
                0,
                List.of(
                    new V2MapSongDefinition(
                        "Hint: fast song",
                        "Blue Bird",
                        "Ikimono-gakari",
                        List.of("blue bird"),
                        "youtube",
                        "https://youtu.be/example-blue-bird",
                        "Blue Bird demo",
                        0,
                        9
                    )
                )
            )
        );

        roomRuntimeService.createRoom(
            new V2CreateRoomRequest("timed room", "host-01", createdMap.id())
        );
        roomRuntimeService.joinRoom("session-host", "timed-room", "host-01");
        roomRuntimeService.joinRoom("session-guest", "timed-room", "guest-01");
        roomRuntimeService.setReady("timed-room", "host-01", true);
        roomRuntimeService.setReady("timed-room", "guest-01", true);

        var started = roomRuntimeService.startGame("timed-room", "host-01");

        assertThat(started.snapshot()).isNotNull();
        assertThat(started.snapshot().roundEndsAt()).isNotBlank();
        long secondsUntilEnd = java.time.Duration.between(
            java.time.Instant.now(),
            java.time.Instant.parse(started.snapshot().roundEndsAt())
        ).getSeconds();
        assertThat(secondsUntilEnd).isBetween(7L, 9L);
    }

    @Test
    void randomSongOrderModeShufflesTheStartingRound() {
        var createdMap = mapCatalogService.createMap(
            new V2CreateMapRequest(
                "Shuffle Queue",
                "randomized order map",
                "host-01",
                "normal",
                "public",
                true,
                "random",
                "single-lock",
                "advance-on-correct",
                20,
                0,
                List.of(
                    new V2MapSongDefinition(
                        "Hint: alpha",
                        "Alpha",
                        "Codex",
                        List.of("alpha")
                    ),
                    new V2MapSongDefinition(
                        "Hint: beta",
                        "Beta",
                        "Codex",
                        List.of("beta")
                    ),
                    new V2MapSongDefinition(
                        "Hint: gamma",
                        "Gamma",
                        "Codex",
                        List.of("gamma")
                    )
                )
            )
        );

        roomRuntimeService.createRoom(
            new V2CreateRoomRequest("shuffle-room", "host-01", createdMap.id())
        );
        roomRuntimeService.joinRoom("session-host", "shuffle-room", "host-01");
        roomRuntimeService.joinRoom("session-guest", "shuffle-room", "guest-01");
        roomRuntimeService.setReady("shuffle-room", "host-01", true);
        roomRuntimeService.setReady("shuffle-room", "guest-01", true);

        var started = roomRuntimeService.startGame("shuffle-room", "host-01");

        List<String> expectedHints = new ArrayList<>(List.of(
            "Hint: alpha",
            "Hint: beta",
            "Hint: gamma"
        ));
        Collections.shuffle(expectedHints, new Random(Objects.hash("shuffle-room", 0)));
        if (expectedHints.equals(List.of("Hint: alpha", "Hint: beta", "Hint: gamma"))) {
            Collections.rotate(expectedHints, 1);
        }

        assertThat(started.snapshot()).isNotNull();
        assertThat(started.snapshot().currentHint()).isEqualTo(expectedHints.get(0));
    }

    @Test
    void revealsKoreanInitialHintOnlyAfterHintDelayAndKeepsGeneralHintIndependent() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        V2RoomRuntimeService runtime = new V2RoomRuntimeService(mapCatalogService, clock);
        var createdMap = mapCatalogService.createMap(
            new V2CreateMapRequest(
                "Initial Hint",
                "korean initial hint map",
                "host-01",
                "normal",
                "public",
                true,
                "author-order",
                "single-lock",
                "advance-on-correct",
                30,
                5,
                List.of(
                    new V2MapSongDefinition(
                        "Hint: 2018 J-pop",
                        "Lemon",
                        "Kenshi Yonezu",
                        List.of("Lemon", "레몬")
                    ),
                    new V2MapSongDefinition(
                        "Hint: english only",
                        "Second Song",
                        "Codex",
                        List.of("second song")
                    )
                )
            )
        );
        runtime.createRoom(new V2CreateRoomRequest("hint-room", "host-01", createdMap.id()));
        runtime.joinRoom("session-host", "hint-room", "host-01");
        runtime.joinRoom("session-guest", "hint-room", "guest-01");
        runtime.setReady("hint-room", "guest-01", true);

        assertThat(runtime.getRoomSnapshot("hint-room").currentInitialHint()).isNull();

        var started = runtime.startGame("hint-room", "host-01");
        assertThat(started.snapshot().currentHint()).isEqualTo("Hint: 2018 J-pop");
        assertThat(started.snapshot().hintRevealAt()).isEqualTo("2026-01-01T00:00:05Z");
        assertThat(started.snapshot().currentInitialHint()).isNull();
        assertThat(runtime.collectScheduledEvents()).isEmpty();

        clock.advanceSeconds(4);
        assertThat(runtime.getRoomSnapshot("hint-room").currentInitialHint()).isNull();
        assertThat(runtime.collectScheduledEvents()).isEmpty();

        clock.advanceSeconds(1);
        var revealed = runtime.getRoomSnapshot("hint-room");
        assertThat(revealed.currentInitialHint()).isEqualTo("ㄹㅁ");
        assertThat(revealed.currentHint()).isEqualTo("Hint: 2018 J-pop");
        assertThat(new ObjectMapper().writeValueAsString(revealed))
            .contains("\"currentInitialHint\":\"ㄹㅁ\"")
            .doesNotContain("Lemon", "레몬");

        assertThat(runtime.collectScheduledEvents())
            .singleElement()
            .satisfies(event -> {
                assertThat(event.type()).isEqualTo("room.snapshot");
                assertThat(event.roomName()).isEqualTo("hint-room");
                assertThat(event.snapshot().currentInitialHint()).isEqualTo("ㄹㅁ");
                assertThat(event.snapshot().currentHint()).isEqualTo("Hint: 2018 J-pop");
            });
        assertThat(runtime.collectScheduledEvents()).isEmpty();

        var nextRound = runtime.submitAnswer("hint-room", "guest-01", "레몬");
        assertThat(nextRound.snapshot().round()).isEqualTo(2);
        assertThat(nextRound.snapshot().currentHint()).isEqualTo("Hint: english only");
        assertThat(nextRound.snapshot().currentInitialHint()).isNull();

        clock.advanceSeconds(5);
        assertThat(runtime.getRoomSnapshot("hint-room").currentInitialHint()).isNull();
        assertThat(runtime.collectScheduledEvents()).isEmpty();

        var finished = runtime.submitAnswer("hint-room", "guest-01", "second song");
        assertThat(finished.snapshot().phase()).isEqualTo(V2GamePhase.FINISHED);
        assertThat(finished.snapshot().currentInitialHint()).isNull();
    }

    @Test
    void revealsKoreanInitialHintWithRoundStartWhenHintDelayIsZero() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        V2RoomRuntimeService runtime = new V2RoomRuntimeService(mapCatalogService, clock);
        var createdMap = mapCatalogService.createMap(
            new V2CreateMapRequest(
                "Instant Initial Hint",
                "zero hint delay",
                "host-01",
                "normal",
                "public",
                true,
                "author-order",
                "single-lock",
                "advance-on-correct",
                30,
                0,
                List.of(
                    new V2MapSongDefinition(
                        "Hint: author clue",
                        "Lemon",
                        "Kenshi Yonezu",
                        List.of("Lemon", "레몬")
                    )
                )
            )
        );
        runtime.createRoom(new V2CreateRoomRequest("instant-room", "host-01", createdMap.id()));
        runtime.joinRoom("session-host", "instant-room", "host-01");
        runtime.joinRoom("session-guest", "instant-room", "guest-01");
        runtime.setReady("instant-room", "guest-01", true);

        var started = runtime.startGame("instant-room", "host-01");

        assertThat(started.snapshot().hintRevealAt()).isNull();
        assertThat(started.snapshot().currentHint()).isEqualTo("Hint: author clue");
        assertThat(started.snapshot().currentInitialHint()).isEqualTo("ㄹㅁ");
        assertThat(runtime.collectScheduledEvents()).isEmpty();
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advanceSeconds(long seconds) {
            instant = instant.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
