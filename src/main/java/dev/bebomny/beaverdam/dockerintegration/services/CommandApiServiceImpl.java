package dev.bebomny.beaverdam.dockerintegration.services;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.model.Container;
import dev.bebomny.beaverdam.dockerintegration.api.DockerPublishedServer;
import dev.bebomny.beaverdam.dockerintegration.DockerCommandApi;
import dev.bebomny.beaverdam.dockerintegration.entities.DockerContainerConfig;
import dev.bebomny.beaverdam.dockerintegration.repos.DockerContainerConfigRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class CommandApiServiceImpl implements DockerCommandApi {

    private static final Pattern MINECRAFT_USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9_]{3,16}$");
    private static final String MINECRAFT_CONSOLE_STRATEGY_ID = "MS_SEND_TO_CONSOLE";

    private final DockerCommandService commandService;
    private final DockerLogMonitorService logMonitorService;
    private final DockerContainerConfigRepository configRepository;
    private final DockerClient dockerClient;

    @Override
    public void sendCommandToContainer(String containerName, String command) {
        DockerContainerConfig config = configRepository.findById(containerName)
                .orElseThrow(() -> new IllegalArgumentException("No container with name " + containerName));

        commandService.executeCommand(
                containerName,
                config.getCommandStrategyId(),
                command,
                config.getRunAsUser()
        );
    }

    @Override
    public void whitelistMinecraftPlayer(String containerName, String playerName) {
        if (playerName == null || !MINECRAFT_USERNAME_PATTERN.matcher(playerName).matches()) {
            throw new IllegalArgumentException(
                    "Invalid Minecraft username. Usernames must be 3-16 characters (letters, numbers, underscores).");
        }

        if (containerName == null || containerName.isBlank()) {
            throw new IllegalArgumentException("Target Minecraft server name is required.");
        }

        String trimmedContainer = containerName.trim();
        boolean isPublishedServer = getPublishedServers(false).stream()
                .anyMatch(server -> trimmedContainer.equals(server.containerName()));
        if (!isPublishedServer) {
            throw new IllegalArgumentException("Server '" + trimmedContainer + "' is not a published game server.");
        }

        DockerContainerConfig config = configRepository.findById(trimmedContainer)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Server '" + trimmedContainer + "' is not configured for commands."));

        if (!MINECRAFT_CONSOLE_STRATEGY_ID.equals(config.getCommandStrategyId())) {
            throw new IllegalArgumentException(
                    "Server '" + trimmedContainer + "' does not support Minecraft whitelisting.");
        }

        commandService.executeCommand(
                trimmedContainer,
                config.getCommandStrategyId(),
                "whitelist add " + playerName,
                config.getRunAsUser()
        );
    }

    @Override
    @Transactional
    public void registerNewContainer(String containerName, String commandStrategyId, String runAsUser, boolean autoAttach) {
        DockerContainerConfig config = DockerContainerConfig.builder()
                .containerName(containerName)
                .commandStrategyId(commandStrategyId)
                .runAsUser(runAsUser)
                .autoAttachOnStart(autoAttach)
                .build();

        configRepository.save(config);
        log.atInfo().log("Saved new Docker container config for '{}'", containerName);

        if (autoAttach) {
            Runnable startMonitoring = () -> logMonitorService.startMonitoring(containerName);
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        startMonitoring.run();
                    }
                });
            } else {
                startMonitoring.run();
            }
        }
    }

    @Override
    public void unregisterContainer(String containerName) {

    }

    @Override
    public List<DockerPublishedServer> getPublishedServers(boolean showAll) {
        final String ADDRESS_LABEL = "beaverdam.docker.public-address";
        final String VERSION_LABEL = "beaverdam.docker.public-version";
        final String ADDITIONAL_MESSAGE = "beaverdam.docker.message";
        final String EXCLUDE_LABEL = "beaverdam.docker.public-exclude"; //This allows for some server to be hidden from the public only visible to me for status updates

        List<Container> containers = dockerClient.listContainersCmd()
                .withShowAll(true)
                .exec();

        return containers.stream()
                .filter(c -> showAll || !c.getLabels().containsKey(EXCLUDE_LABEL))
                .filter(c -> c.getLabels() != null && c.getLabels().containsKey(ADDRESS_LABEL) && c.getLabels().containsKey(VERSION_LABEL))
                .map(c -> {
                    String name = c.getNames()[0].substring(1);
                    String address = c.getLabels().get(ADDRESS_LABEL);
                    String versionLabel = c.getLabels().get(VERSION_LABEL);
                    boolean isOnline = "running".equalsIgnoreCase(c.getState());

                    String message = null;
                    if (c.getLabels().containsKey(ADDITIONAL_MESSAGE)) {
                        message = c.getLabels().get(ADDITIONAL_MESSAGE);
                    }


                    String statusText = c.getStatus();
                    return new DockerPublishedServer(name, address, isOnline, statusText, versionLabel, message);
                })
                .toList();
    }

    @Override
    public List<String> listContainerNames(boolean showAll) {
        List<Container> containers = dockerClient.listContainersCmd()
                .withShowAll(showAll)
                .exec();

        return containers.stream()
                .map(Container::getNames)
                .filter(names -> names != null && names.length > 0 && names[0] != null)
                .map(names -> names[0].startsWith("/") ? names[0].substring(1) : names[0])
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }
}
