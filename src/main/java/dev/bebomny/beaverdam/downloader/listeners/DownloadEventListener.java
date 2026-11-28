package dev.bebomny.beaverdam.downloader.listeners;

import dev.bebomny.beaverdam.downloader.events.TorrentDownloadFinishedEvent;
import dev.bebomny.beaverdam.downloader.events.TorrentDownloadRequestEvent;
import dev.bebomny.beaverdam.downloader.services.TorrentManagerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionOperations;

@Slf4j
@Component
@RequiredArgsConstructor
public class DownloadEventListener {

    private final TorrentManagerService torrentManagerService;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionOperations transactionOperations;

    @Async
    @TransactionalEventListener
    public void onDownloadRequested(TorrentDownloadRequestEvent event) {
        log.atInfo().log("Received TorrentDownloadRequestEvent for reference Id: {}", event.referenceId());

        torrentManagerService.processDownload(
                event.torrentUrl(),
                event.torrentName(),
                event.category(),
                event.tags(),
                event.customShareRatio()
        );

        transactionOperations.executeWithoutResult(status ->
                eventPublisher.publishEvent(new TorrentDownloadFinishedEvent(event.referenceId()))
        );
    }
}
