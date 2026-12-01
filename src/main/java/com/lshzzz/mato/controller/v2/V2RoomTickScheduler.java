package com.lshzzz.mato.controller.v2;

import com.lshzzz.mato.service.v2.V2RoomEventPublisher;
import com.lshzzz.mato.service.v2.V2RoomRuntimeService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class V2RoomTickScheduler {

    private final V2RoomEventPublisher roomEventPublisher;
    private final V2RoomRuntimeService roomRuntimeService;

    @Scheduled(fixedDelay = 1000)
    public void publishScheduledRoomUpdates() {
        for (V2RoomRuntimeService.EventResult result : roomRuntimeService.collectScheduledEvents()) {
            roomEventPublisher.publish(result);
        }
    }
}
