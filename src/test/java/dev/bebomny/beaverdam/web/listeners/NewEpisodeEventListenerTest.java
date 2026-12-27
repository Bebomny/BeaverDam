package dev.bebomny.beaverdam.web.listeners;

import dev.bebomny.beaverdam.watchpost.events.WatchpostNewAnimeItemEvent;
import dev.bebomny.beaverdam.web.services.SseNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class NewEpisodeEventListenerTest {

    @Mock
    private SseNotificationService sseNotificationService;

    private NewEpisodeEventListener listener;

    @BeforeEach
    void setUp() {
        listener = new NewEpisodeEventListener(sseNotificationService);
    }

    @Test
    void onNewEpisodeUsesAsyncTransactionalEventListenerWithoutOuterTransaction() throws NoSuchMethodException {
        Method method = NewEpisodeEventListener.class.getMethod("onNewEpisode", WatchpostNewAnimeItemEvent.class);

        assertThat(method.isAnnotationPresent(Async.class)).isTrue();
        assertThat(method.isAnnotationPresent(TransactionalEventListener.class)).isTrue();
        assertThat(method.isAnnotationPresent(Transactional.class)).isFalse();
        assertThat(method.isAnnotationPresent(ApplicationModuleListener.class)).isFalse();
    }

    @Test
    void onNewEpisodeDelegatesInterestingFlagToSseNotificationService() {
        WatchpostNewAnimeItemEvent interestingEvent = WatchpostNewAnimeItemEvent.builder()
                .animeItemId(42L)
                .rawItemName("[Erai-raws] Frieren - 01")
                .seriesName("Frieren")
                .isInteresting(true)
                .build();

        listener.onNewEpisode(interestingEvent);

        verify(sseNotificationService).broadcastNewEpisodeEvent(true);
    }

    @Test
    void onNewEpisodeDelegatesNormalFlagToSseNotificationService() {
        WatchpostNewAnimeItemEvent normalEvent = WatchpostNewAnimeItemEvent.builder()
                .animeItemId(43L)
                .rawItemName("[Erai-raws] Normal Show - 01")
                .seriesName("Normal Show")
                .isInteresting(false)
                .build();

        listener.onNewEpisode(normalEvent);

        verify(sseNotificationService).broadcastNewEpisodeEvent(false);
    }
}
