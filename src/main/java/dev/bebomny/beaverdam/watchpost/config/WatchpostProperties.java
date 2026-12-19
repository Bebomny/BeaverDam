package dev.bebomny.beaverdam.watchpost.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "watchpost")
public record WatchpostProperties(
        @Valid ShowSeries showseries,
        @Valid Downloader downloader
) {
    public WatchpostProperties {
        if (showseries == null) {
            showseries = new ShowSeries(1800000L, "2.0");
        }
        if (downloader == null) {
            downloader = new Downloader("beaverdam");
        }
    }

    public record ShowSeries(
            @DefaultValue("1800000") @Min(1000) long pollInterval,
            @DefaultValue("2.0") @NotBlank String defaultShareRatio
    ) {
    }

    public record Downloader(
            @DefaultValue("beaverdam") @NotBlank String defaultTag
    ) {
    }
}
