package dev.bebomny.beaverdam.discord.health;

import dev.bebomny.beaverdam.discord.JdaProvider;
import lombok.RequiredArgsConstructor;
import net.dv8tion.jda.api.JDA;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class DiscordHealthIndicator implements HealthIndicator {

    private final JdaProvider jdaProvider;

    @Override
    public @Nullable Health health() {
        Optional<JDA> jdaOpt = jdaProvider.getJda();
        if (jdaOpt.isEmpty()) {
            return jdaProvider.getLastStartupError()
                    .map(error -> Health.down()
                            .withDetail("status", "Disconnected")
                            .withDetail("error", error)
                            .build())
                    .orElseGet(() -> Health.outOfService()
                            .withDetail("status", "Initializing JDA connection...")
                            .build());
        }

        JDA jda = jdaOpt.get();
        JDA.Status status = jda.getStatus();
        long gatewayPing = jda.getGatewayPing();

        Health.Builder healthBuilder = switch (status) {
            case CONNECTED -> Health.up();

            case INITIALIZING, INITIALIZED, LOGGING_IN,
                 ATTEMPTING_TO_RECONNECT, WAITING_TO_RECONNECT,
                 CONNECTING_TO_WEBSOCKET, IDENTIFYING_SESSION,
                 AWAITING_LOGIN_CONFIRMATION, LOADING_SUBSYSTEMS -> Health.outOfService();

            default -> Health.down();
        };

        return healthBuilder
                .withDetail("jda_status", status.name())
                .withDetail("gateway_ping_ms", gatewayPing)
                .build();
    }
}
