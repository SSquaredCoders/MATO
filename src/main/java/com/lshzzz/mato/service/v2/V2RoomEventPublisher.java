package com.lshzzz.mato.service.v2;

import com.lshzzz.mato.model.v2.V2RoomEventPayload;
import com.lshzzz.mato.model.v2.V2ServerEnvelope;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class V2RoomEventPublisher {
    private final SimpMessagingTemplate messagingTemplate;

    public void publish(V2RoomRuntimeService.EventResult result) {
        V2ServerEnvelope response = new V2ServerEnvelope(
            result.type(), result.roomName(),
            new V2RoomEventPayload(result.snapshot(), result.message(), result.actorNickname(),
                result.accepted(), result.chatMessage()),
            Instant.now().toString());
        messagingTemplate.convertAndSend("/topic/v2/rooms/" + result.roomName(), response);
    }
}
