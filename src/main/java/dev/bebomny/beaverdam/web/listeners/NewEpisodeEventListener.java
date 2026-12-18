package dev.bebomny.beaverdam.web.listeners;

import dev.bebomny.beaverdam.watchpost.events.WatchpostNewAnimeItemEvent;
import dev.bebomny.beaverdam.web.services.SseNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class NewEpisodeEventListener {

    private final SseNotificationService sseNotificationService;

    @Async
    @TransactionalEventListener
    public void onNewEpisode(WatchpostNewAnimeItemEvent event) {
        sseNotificationService.broadcastNewEpisodeEvent(event.isInteresting());
    }
}
