package dev.bebomny.beaverdam.analytics.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

@Validated
@ConfigurationProperties(prefix = "analytics.discord")
public record AnalyticsDiscordProperties(Set<Long> monitoredGuilds) {
    public AnalyticsDiscordProperties {
        monitoredGuilds = monitoredGuilds == null
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(monitoredGuilds));
    }
}
