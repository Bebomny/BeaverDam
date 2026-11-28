package dev.bebomny.beaverdam.downloader.listeners;

import dev.bebomny.beaverdam.downloader.events.TorrentDownloadFinishedEvent;
import dev.bebomny.beaverdam.downloader.events.TorrentDownloadRequestEvent;
import dev.bebomny.beaverdam.downloader.services.TorrentManagerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DownloadEventListenerTest {

    @Mock
    private TorrentManagerService torrentManagerService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private TransactionOperations transactionOperations;
    private DownloadEventListener listener;

    @BeforeEach
    void setUp() {
        transactionOperations = spy(new TransactionOperations() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(new SimpleTransactionStatus());
            }
        });
        listener = new DownloadEventListener(torrentManagerService, eventPublisher, transactionOperations);
    }

    @Test
    void onDownloadRequestedUsesAsyncTransactionalEventListenerWithoutOuterTransaction() throws NoSuchMethodException {
        Method method = DownloadEventListener.class.getMethod("onDownloadRequested", TorrentDownloadRequestEvent.class);

        assertThat(method.isAnnotationPresent(Async.class)).isTrue();
        assertThat(method.isAnnotationPresent(TransactionalEventListener.class)).isTrue();
        assertThat(method.isAnnotationPresent(Transactional.class)).isFalse();
        assertThat(method.isAnnotationPresent(ApplicationModuleListener.class)).isFalse();
    }

    @Test
    void onDownloadRequestedProcessesDownloadOutsideTransactionThenPublishesFinishedEventInsideTransaction() {
        TorrentDownloadRequestEvent request = new TorrentDownloadRequestEvent(
                42L,
                "https://example.com/ep1.torrent",
                "Lycoris Recoil - 01",
                "anime",
                "beaverdam",
                "2.0"
        );

        listener.onDownloadRequested(request);

        InOrder inOrder = inOrder(torrentManagerService, transactionOperations, eventPublisher);
        inOrder.verify(torrentManagerService).processDownload(
                "https://example.com/ep1.torrent",
                "Lycoris Recoil - 01",
                "anime",
                "beaverdam",
                "2.0"
        );
        inOrder.verify(transactionOperations).executeWithoutResult(any());
        inOrder.verify(eventPublisher).publishEvent(new TorrentDownloadFinishedEvent(42L));
    }

    @Test
    void onDownloadRequestedDoesNotOpenTransactionOrPublishFinishedEventWhenTorrentProcessingFails() {
        TorrentDownloadRequestEvent request = new TorrentDownloadRequestEvent(
                42L,
                "https://example.com/ep1.torrent",
                "Lycoris Recoil - 01",
                null,
                "beaverdam",
                "2.0"
        );
        doThrow(new RuntimeException("qBittorrent offline"))
                .when(torrentManagerService)
                .processDownload(anyString(), anyString(), any(), any(), any());

        assertThatThrownBy(() -> listener.onDownloadRequested(request))
                .isInstanceOf(RuntimeException.class);

        verifyNoInteractions(transactionOperations, eventPublisher);
    }
}
