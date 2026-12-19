package dev.bebomny.beaverdam.vpn.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "gluetun")
public record GluetunProperties(
        @DefaultValue("http://gluetun:8000") @NotBlank String url,
        @DefaultValue("") String apikey
) {
    public GluetunProperties {
        apikey = apikey != null ? apikey : "";
    }
}
