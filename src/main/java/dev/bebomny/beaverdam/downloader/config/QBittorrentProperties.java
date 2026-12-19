package dev.bebomny.beaverdam.downloader.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "qbit.api")
public record QBittorrentProperties(
        @NotBlank String baseUrl,
        @NotBlank String username,
        @NotBlank String password
) {
}
