package dev.bebomny.beaverdam.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "legacy.db")
public record LegacyDatabaseProperties(
        @DefaultValue("") String url,
        @DefaultValue("") String username,
        @DefaultValue("") String password
) {
    public LegacyDatabaseProperties {
        url = url != null ? url : "";
        username = username != null ? username : "";
        password = password != null ? password : "";
    }
}
