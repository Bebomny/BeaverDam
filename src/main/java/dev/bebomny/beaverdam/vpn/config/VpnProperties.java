package dev.bebomny.beaverdam.vpn.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

@Validated
@ConfigurationProperties(prefix = "watchpost.vpn")
public record VpnProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("localhost") String host,
        @DefaultValue("8888") @Min(1) @Max(65535) int port,
        @DefaultValue("https://1.1.1.1") String routingCheckUrl
) {

    @AssertTrue(message = "watchpost.vpn.host must not be blank when VPN is enabled")
    public boolean isHostValidWhenEnabled() {
        return !enabled || (host != null && !host.isBlank());
    }

    @AssertTrue(message = "watchpost.vpn.routing-check-url must be a valid http(s) URI when VPN is enabled")
    public boolean isRoutingCheckUrlValidWhenEnabled() {
        if (!enabled) {
            return true;
        }
        if (routingCheckUrl == null || routingCheckUrl.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(routingCheckUrl);
            String scheme = uri.getScheme();
            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && uri.getHost() != null
                    && !uri.getHost().isBlank();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
