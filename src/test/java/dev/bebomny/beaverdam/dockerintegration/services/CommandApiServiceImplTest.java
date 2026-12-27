package dev.bebomny.beaverdam.dockerintegration.services;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.ListContainersCmd;
import com.github.dockerjava.api.model.Container;
import dev.bebomny.beaverdam.dockerintegration.entities.DockerContainerConfig;
import dev.bebomny.beaverdam.dockerintegration.repos.DockerContainerConfigRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommandApiServiceImplTest {

    @Mock
    private DockerCommandService commandService;
    @Mock
    private DockerLogMonitorService logMonitorService;
    @Mock
    private DockerContainerConfigRepository configRepository;
    @Mock
    private DockerClient dockerClient;

    private CommandApiServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CommandApiServiceImpl(commandService, logMonitorService, configRepository, dockerClient);
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void dockerLogMonitorStartMonitoringIsAnnotatedAsync() throws NoSuchMethodException {
        Method method = DockerLogMonitorService.class.getMethod("startMonitoring", String.class);

        assertThat(method.isAnnotationPresent(Async.class)).isTrue();
    }

    @Test
    void registerNewContainerDefersStartMonitoringUntilAfterCommitWhenSynchronizationActive() {
        TransactionSynchronizationManager.initSynchronization();

        service.registerNewContainer("mc-survival", "MC_CONSOLE", "1000", true);

        ArgumentCaptor<DockerContainerConfig> captor = ArgumentCaptor.forClass(DockerContainerConfig.class);
        verify(configRepository).save(captor.capture());
        assertThat(captor.getValue().getContainerName()).isEqualTo("mc-survival");
        assertThat(captor.getValue().getCommandStrategyId()).isEqualTo("MC_CONSOLE");
        assertThat(captor.getValue().getRunAsUser()).isEqualTo("1000");
        assertThat(captor.getValue().getAutoAttachOnStart()).isTrue();

        verifyNoInteractions(logMonitorService);

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);

        verify(logMonitorService).startMonitoring("mc-survival");
    }

    @Test
    void registerNewContainerDoesNotStartMonitoringWhenTransactionRollsBack() {
        TransactionSynchronizationManager.initSynchronization();

        service.registerNewContainer("mc-survival", "MC_CONSOLE", "1000", true);

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verifyNoInteractions(logMonitorService);
    }

    @Test
    void registerNewContainerDoesNotScheduleMonitoringWhenAutoAttachIsFalse() {
        TransactionSynchronizationManager.initSynchronization();

        service.registerNewContainer("mc-survival", "MC_CONSOLE", "1000", false);

        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
        verifyNoInteractions(logMonitorService);
    }

    @Test
    void registerNewContainerStartsMonitoringDirectlyWhenNoTransactionSynchronizationActive() {
        service.registerNewContainer("mc-survival", "MC_CONSOLE", "1000", true);

        verify(configRepository).save(any(DockerContainerConfig.class));
        verify(logMonitorService).startMonitoring("mc-survival");
    }

    @Test
    void listContainerNamesStripsLeadingSlashAndSortsCaseInsensitively() {
        ListContainersCmd listCmd = mock(ListContainersCmd.class);
        Container c1 = mock(Container.class);
        Container c2 = mock(Container.class);
        Container c3 = mock(Container.class);
        when(c1.getNames()).thenReturn(new String[]{"/mc-survival"});
        when(c2.getNames()).thenReturn(new String[]{"/beaverdam"});
        when(c3.getNames()).thenReturn(new String[]{});

        when(dockerClient.listContainersCmd()).thenReturn(listCmd);
        when(listCmd.withShowAll(true)).thenReturn(listCmd);
        when(listCmd.exec()).thenReturn(List.of(c1, c2, c3));

        List<String> names = service.listContainerNames(true);

        assertThat(names).containsExactly("beaverdam", "mc-survival");
    }

    @Test
    void whitelistMinecraftPlayerExecutesCommandForPublishedMinecraftContainer() {
        ListContainersCmd listCmd = mock(ListContainersCmd.class);
        Container mcContainer = mock(Container.class);
        when(mcContainer.getNames()).thenReturn(new String[]{"/mc-trails-server"});
        when(mcContainer.getLabels()).thenReturn(Map.of(
                "beaverdam.docker.public-address", "mc.example.com",
                "beaverdam.docker.public-version", "1.21"
        ));
        when(mcContainer.getState()).thenReturn("running");
        when(mcContainer.getStatus()).thenReturn("Up 2 hours");
        when(dockerClient.listContainersCmd()).thenReturn(listCmd);
        when(listCmd.withShowAll(true)).thenReturn(listCmd);
        when(listCmd.exec()).thenReturn(List.of(mcContainer));

        DockerContainerConfig config = DockerContainerConfig.builder()
                .containerName("mc-trails-server")
                .commandStrategyId("MS_SEND_TO_CONSOLE")
                .runAsUser("1000")
                .autoAttachOnStart(true)
                .build();
        when(configRepository.findById("mc-trails-server")).thenReturn(Optional.of(config));

        service.whitelistMinecraftPlayer("mc-trails-server", "Notch_123");

        verify(commandService).executeCommand("mc-trails-server", "MS_SEND_TO_CONSOLE", "whitelist add Notch_123", "1000");
    }

    @Test
    void whitelistMinecraftPlayerRejectsInvalidUsernames() {
        for (String invalidName : List.of("", "ab", "12345678901234567", "steve\nop hacker", "steve; rm -rf /", "bad name")) {
            assertThatThrownBy(() -> service.whitelistMinecraftPlayer("mc-trails-server", invalidName))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        verifyNoInteractions(dockerClient, configRepository, commandService);
    }

    @Test
    void whitelistMinecraftPlayerRejectsUnpublishedOrNonMinecraftContainers() {
        ListContainersCmd listCmd = mock(ListContainersCmd.class);
        Container publishedNonMc = mock(Container.class);
        when(publishedNonMc.getNames()).thenReturn(new String[]{"/valheim-server"});
        when(publishedNonMc.getLabels()).thenReturn(Map.of(
                "beaverdam.docker.public-address", "vh.example.com",
                "beaverdam.docker.public-version", "0.217"
        ));
        when(publishedNonMc.getState()).thenReturn("running");
        when(publishedNonMc.getStatus()).thenReturn("Up");
        when(dockerClient.listContainersCmd()).thenReturn(listCmd);
        when(listCmd.withShowAll(true)).thenReturn(listCmd);
        when(listCmd.exec()).thenReturn(List.of(publishedNonMc));

        assertThatThrownBy(() -> service.whitelistMinecraftPlayer("beaverdam", "Notch"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not a published game server");

        DockerContainerConfig nonMcConfig = DockerContainerConfig.builder()
                .containerName("valheim-server")
                .commandStrategyId("DEFAULT_STRATEGY")
                .runAsUser("1000")
                .build();
        when(configRepository.findById("valheim-server")).thenReturn(Optional.of(nonMcConfig));

        assertThatThrownBy(() -> service.whitelistMinecraftPlayer("valheim-server", "Notch"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not support Minecraft whitelisting");

        verifyNoInteractions(commandService);
    }
}
