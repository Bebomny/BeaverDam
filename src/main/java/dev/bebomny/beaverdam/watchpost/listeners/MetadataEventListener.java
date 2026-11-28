package dev.bebomny.beaverdam.watchpost.listeners;

import dev.bebomny.beaverdam.watchpost.events.WatchpostNewShowSeriesEvent;
import dev.bebomny.beaverdam.watchpost.dto.AniListDto;
import dev.bebomny.beaverdam.watchpost.entities.ShowMetadata;
import dev.bebomny.beaverdam.watchpost.entities.ShowSeries;
import dev.bebomny.beaverdam.watchpost.repos.ShowMetadataRepository;
import dev.bebomny.beaverdam.watchpost.repos.ShowSeriesRepository;
import dev.bebomny.beaverdam.watchpost.services.AniListApiService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionOperations;

import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class MetadataEventListener {

    private final AniListApiService aniListService;
    private final ShowMetadataRepository metadataRepository;
    private final ShowSeriesRepository showSeriesRepository;
    private final TransactionOperations transactionOperations;

    @Async
    @TransactionalEventListener
    public void onNewShowSeries(WatchpostNewShowSeriesEvent event) {
        String title = event.showSeriesName();
        if (title == null || title.isBlank()) {
            title = showSeriesRepository.findById(event.showSeriesId())
                    .map(ShowSeries::getSeriesName)
                    .orElseThrow();
        }

        log.atInfo().log("Fetching AniList metadata for new series[{}]: {}", event.showSeriesId(), title);

        Optional<AniListDto.Media> mediaOpt = aniListService.fetchAnimeMetadata(title, event.showSeriesId());
        if (mediaOpt.isEmpty()) {
            return;
        }

        AniListDto.Media media = mediaOpt.get();
        String resolvedTitle = title;
        transactionOperations.executeWithoutResult(status -> {
            Optional<ShowSeries> seriesOpt = showSeriesRepository.findById(event.showSeriesId());
            if (seriesOpt.isEmpty()) {
                log.atWarn().log("ShowSeries[{}] no longer exists; skipping AniList metadata save", event.showSeriesId());
                return;
            }

            ShowMetadata metadata = metadataRepository.findByShowSeriesId(event.showSeriesId())
                    .orElseGet(() -> ShowMetadata.builder().showSeries(seriesOpt.get()).build());

            metadata.setAnilistId(media.id());
            metadata.setMalId(media.idMal());
            metadata.setLocalizedName(media.getBestTitle());
            metadata.setCoverImageUrl(media.coverImage() != null ? media.coverImage().large() : null);
            metadata.setSynopsis(media.description());
            metadata.setGenres(media.getGenresAsString());
            metadata.setStatus(media.status());

            metadataRepository.save(metadata);
            log.atInfo().log("Successfully saved metadata for: {}", resolvedTitle);
        });
    }
}
