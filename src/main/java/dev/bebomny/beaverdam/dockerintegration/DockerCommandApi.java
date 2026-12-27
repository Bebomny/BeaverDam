package dev.bebomny.beaverdam.dockerintegration;

import dev.bebomny.beaverdam.dockerintegration.api.DockerPublishedServer;

import java.util.List;

public interface DockerCommandApi {
    void sendCommandToContainer(String containerName, String command);
    void whitelistMinecraftPlayer(String containerName, String playerName);
    void registerNewContainer(String containerName, String commandStrategyId, String runAsUser, boolean autoAttach);
    void unregisterContainer(String containerName);
    List<DockerPublishedServer> getPublishedServers(boolean showAll);
    List<String> listContainerNames(boolean showAll);
}
