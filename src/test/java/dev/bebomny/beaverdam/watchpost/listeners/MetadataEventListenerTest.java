package dev.bebomny.beaverdam.watchpost.listeners;

import dev.bebomny.beaverdam.watchpost.dto.AniListDto;
import dev.bebomny.beaverdam.watchpost.entities.ShowMetadata;
import dev.bebomny.beaverdam.watchpost.entities.ShowSeries;
import dev.bebomny.beaverdam.watchpost.events.WatchpostNewShowSeriesEvent;
import dev.bebomny.beaverdam.watchpost.repos.ShowMetadataRepository;
import dev.bebomny.beaverdam.watchpost.repos.ShowSeriesRepository;
import dev.bebomny.beaverdam.watchpost.services.AniListApiException;
import dev.bebomny.beaverdam.watchpost.services.AniListApiService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MetadataEventListenerTest {

    @Mock
    private AniListApiService aniListService;
    @Mock
    private ShowMetadataRepository metadataRepository;
    @Mock
    private ShowSeriesRepository showSeriesRepository;

    private TransactionOperations transactionOperations;
    private MetadataEventListener listener;

    @BeforeEach
    void setUp() {
        transactionOperations = spy(new TransactionOperations() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(new SimpleTransactionStatus());
            }
        });
        listener = new MetadataEventListener(aniListService, metadataRepository, showSeriesRepository, transactionOperations);
    }

    @Test
    void onNewShowSeriesUsesAsyncTransactionalEventListenerWithoutOuterTransaction() throws NoSuchMethodException {
        Method method = MetadataEventListener.class.getMethod("onNewShowSeries", WatchpostNewShowSeriesEvent.class);

        assertThat(method.isAnnotationPresent(Async.class)).isTrue();
        assertThat(method.isAnnotationPresent(TransactionalEventListener.class)).isTrue();
        assertThat(method.isAnnotationPresent(Transactional.class)).isFalse();
        assertThat(method.isAnnotationPresent(ApplicationModuleListener.class)).isFalse();
    }

    @Test
    void onNewShowSeriesFetchesFromAniListOutsideTransactionThenPersistsInsideTransaction() {
        WatchpostNewShowSeriesEvent event = new WatchpostNewShowSeriesEvent(10L, "Frieren", false, false, false);
        ShowSeries series = ShowSeries.builder().id(10L).seriesName("Frieren").build();
        AniListDto.Media media = new AniListDto.Media(
                154587L,
                52991L,
                new AniListDto.Title("Frieren: Beyond Journey's End", "Sousou no Frieren"),
                new AniListDto.CoverImage("https://img.example/frieren.jpg"),
                "Fantasy adventure",
                List.of("Adventure", "Fantasy"),
                "FINISHED"
        );
        when(aniListService.fetchAnimeMetadata("Frieren", 10L)).thenReturn(Optional.of(media));
        when(showSeriesRepository.findById(10L)).thenReturn(Optional.of(series));
        when(metadataRepository.findByShowSeriesId(10L)).thenReturn(Optional.empty());

        listener.onNewShowSeries(event);

        InOrder inOrder = inOrder(aniListService, transactionOperations, showSeriesRepository, metadataRepository);
        inOrder.verify(aniListService).fetchAnimeMetadata("Frieren", 10L);
        inOrder.verify(transactionOperations).executeWithoutResult(any());
        inOrder.verify(showSeriesRepository).findById(10L);
        inOrder.verify(metadataRepository).findByShowSeriesId(10L);

        ArgumentCaptor<ShowMetadata> captor = ArgumentCaptor.forClass(ShowMetadata.class);
        inOrder.verify(metadataRepository).save(captor.capture());
        assertThat(captor.getValue().getShowSeries()).isSameAs(series);
        assertThat(captor.getValue().getAnilistId()).isEqualTo(154587L);
        assertThat(captor.getValue().getLocalizedName()).isEqualTo("Frieren: Beyond Journey's End");
    }

    @Test
    void onNewShowSeriesUpsertsExistingMetadataIdempotentlyOnRetry() {
        WatchpostNewShowSeriesEvent event = new WatchpostNewShowSeriesEvent(10L, "Frieren", false, false, false);
        ShowSeries series = ShowSeries.builder().id(10L).seriesName("Frieren").build();
        ShowMetadata existing = ShowMetadata.builder().id(5L).showSeries(series).anilistId(1L).build();
        AniListDto.Media media = new AniListDto.Media(
                154587L,
                52991L,
                new AniListDto.Title("Frieren: Beyond Journey's End", "Sousou no Frieren"),
                new AniListDto.CoverImage("https://img.example/frieren.jpg"),
                "Updated synopsis",
                List.of("Adventure"),
                "FINISHED"
        );
        when(aniListService.fetchAnimeMetadata("Frieren", 10L)).thenReturn(Optional.of(media));
        when(showSeriesRepository.findById(10L)).thenReturn(Optional.of(series));
        when(metadataRepository.findByShowSeriesId(10L)).thenReturn(Optional.of(existing));

        listener.onNewShowSeries(event);

        verify(metadataRepository).save(existing);
        assertThat(existing.getId()).isEqualTo(5L);
        assertThat(existing.getAnilistId()).isEqualTo(154587L);
        assertThat(existing.getSynopsis()).isEqualTo("Updated synopsis");
    }

    @Test
    void onNewShowSeriesCompletesCleanlyWithoutTransactionWhenAniListReturnsEmpty() {
        WatchpostNewShowSeriesEvent event = new WatchpostNewShowSeriesEvent(10L, "Unknown Show", false, false, false);
        when(aniListService.fetchAnimeMetadata("Unknown Show", 10L)).thenReturn(Optional.empty());

        listener.onNewShowSeries(event);

        verifyNoInteractions(transactionOperations, showSeriesRepository, metadataRepository);
    }

    @Test
    void onNewShowSeriesPropagatesTransientAniListExceptionForModulithRetry() {
        WatchpostNewShowSeriesEvent event = new WatchpostNewShowSeriesEvent(10L, "Frieren", false, false, false);
        when(aniListService.fetchAnimeMetadata("Frieren", 10L))
                .thenThrow(new AniListApiException("Rate limit exhausted"));

        assertThatThrownBy(() -> listener.onNewShowSeries(event))
                .isInstanceOf(AniListApiException.class);

        verifyNoInteractions(transactionOperations, showSeriesRepository, metadataRepository);
    }
}
