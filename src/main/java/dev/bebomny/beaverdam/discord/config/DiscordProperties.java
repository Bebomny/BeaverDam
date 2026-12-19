package dev.bebomny.beaverdam.discord.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "discord")
public record DiscordProperties(
        @Valid @NotNull Bot bot,
        @Valid @NotNull Alert alert,
        @Valid DockerServers dockerServers
) {
    public DiscordProperties {
        if (dockerServers == null) {
            dockerServers = new DockerServers("");
        }
    }

    public record Bot(
            @NotBlank String token,
            @NotBlank String ownerId,
            @NotBlank String mainGuildId
    ) {
    }

    public record Alert(
            @Valid @NotNull Anime anime,
            @NotBlank String logChannel
    ) {
        public record Anime(
                @NotBlank String controlPanelChannel,
                @NotBlank String interestingAnimeChannel,
                @NotBlank String silentChannel
        ) {
        }
    }

    public record DockerServers(
            @DefaultValue("") String fallbackServerAddress
    ) {
        public DockerServers {
            fallbackServerAddress = fallbackServerAddress != null ? fallbackServerAddress : "";
        }
    }
}
