package dev.bebomny.beaverdam.discord.listeners;

import dev.bebomny.beaverdam.discord.TargetChannel;
import dev.bebomny.beaverdam.discord.entities.DiscordUiMessage;
import dev.bebomny.beaverdam.discord.services.DiscordMessagingService;
import dev.bebomny.beaverdam.watchpost.events.WatchpostNewAnimeItemEvent;
import dev.bebomny.beaverdam.watchpost.events.WatchpostNewShowSeriesEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class WatchpostEventListenerTest {

    @Mock
    private DiscordMessagingService messagingService;

    private WatchpostEventListener listener;

    @BeforeEach
    void setUp() {
        listener = new WatchpostEventListener(messagingService);
    }

    @Test
    void listenersUseAsyncTransactionalEventListenerWithoutOuterTransaction() throws NoSuchMethodException {
        Method newItemMethod = WatchpostEventListener.class.getMethod("onNewAnimeItem", WatchpostNewAnimeItemEvent.class);
        Method newSeriesMethod = WatchpostEventListener.class.getMethod("onNewShowSeriesEvent", WatchpostNewShowSeriesEvent.class);

        for (Method method : new Method[]{newItemMethod, newSeriesMethod}) {
            assertThat(method.isAnnotationPresent(Async.class)).isTrue();
            assertThat(method.isAnnotationPresent(TransactionalEventListener.class)).isTrue();
            assertThat(method.isAnnotationPresent(Transactional.class)).isFalse();
            assertThat(method.isAnnotationPresent(ApplicationModuleListener.class)).isFalse();
        }
    }

    @Test
    void onNewAnimeItemDelegatesToMessagingServiceWithAnimeMapping() {
        WatchpostNewAnimeItemEvent event = WatchpostNewAnimeItemEvent.builder()
                .animeItemId(42L)
                .rawItemName("[Erai-raws] Frieren - 01")
                .seriesName("Frieren")
                .episode("01")
                .fileLink("https://example.com/ep1.torrent")
                .isInteresting(true)
                .build();

        listener.onNewAnimeItem(event);

        ArgumentCaptor<DiscordUiMessage> mappingCaptor = ArgumentCaptor.forClass(DiscordUiMessage.class);
        verify(messagingService).sendEmbedWithActions(
                eq(TargetChannel.ANIME_INTERESTING_FEED), any(), any(), mappingCaptor.capture());

        assertThat(mappingCaptor.getValue().getTargetModule()).isEqualTo("watchpost");
        assertThat(mappingCaptor.getValue().getTargetItemType()).isEqualTo("anime_rss_item");
        assertThat(mappingCaptor.getValue().getTargetItemId()).isEqualTo(42L);
    }

    @Test
    void onNewShowSeriesEventDelegatesToMessagingServiceWithSeriesMapping() {
        WatchpostNewShowSeriesEvent event = new WatchpostNewShowSeriesEvent(10L, "Frieren", false, false, false);

        listener.onNewShowSeriesEvent(event);

        ArgumentCaptor<DiscordUiMessage> mappingCaptor = ArgumentCaptor.forClass(DiscordUiMessage.class);
        verify(messagingService).sendEmbedWithActions(
                eq(TargetChannel.CONTROL_PANEL), any(), any(), mappingCaptor.capture());

        assertThat(mappingCaptor.getValue().getTargetModule()).isEqualTo("watchpost");
        assertThat(mappingCaptor.getValue().getTargetItemType()).isEqualTo("show_series");
        assertThat(mappingCaptor.getValue().getTargetItemId()).isEqualTo(10L);
    }
}
