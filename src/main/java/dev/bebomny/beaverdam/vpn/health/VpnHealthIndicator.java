package dev.bebomny.beaverdam.vpn.health;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.bebomny.beaverdam.vpn.config.GluetunProperties;
import dev.bebomny.beaverdam.vpn.config.VpnProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Component
public class VpnHealthIndicator implements HealthIndicator {

    private static final String ENDPOINT_GLUETUN_VPN_PORTFORWARD = "/v1/portforward";
    private static final String ENDPOINT_GLUETUN_VPN_STATUS = "/v1/vpn/status";

    private final RestClient vpnRestClient;
    private final RestClient gluetunRestClient;
    private final VpnProperties vpnProperties;
    private final GluetunProperties gluetunProperties;
    private final ObjectMapper objectMapper;

    private final AtomicReference<Health> cachedHealth = new AtomicReference<>(
            Health.unknown().withDetail("status", "Initializing health check...").build()
    );

    public VpnHealthIndicator(
            @Qualifier("vpnRestClient") RestClient vpnRestClient,
            @Qualifier("gluetunRestClient") RestClient gluetunRestClient,
            VpnProperties vpnProperties,
            GluetunProperties gluetunProperties,
            ObjectProvider<ObjectMapper> objectMapperProvider) {
        this.vpnRestClient = vpnRestClient;
        this.gluetunRestClient = gluetunRestClient;
        this.vpnProperties = vpnProperties;
        this.gluetunProperties = gluetunProperties;
        this.objectMapper = objectMapperProvider.getIfAvailable(ObjectMapper::new);
    }

    @Override
    public Health health() {
        if (!vpnProperties.enabled()) {
            return Health.outOfService().withDetail("status", "VPN Disabled by configuration").build();
        }

        return cachedHealth.get();
    }

    @Scheduled(fixedRate = 180000, initialDelay = 10000)
    public void pollVpnStatus() {
        if (!vpnProperties.enabled()) {
            return;
        }

        Health.Builder healthBuilder = Health.up();
        boolean overallHealthy = true;

        // Gluetun API general check
        try {
            ResponseEntity<String> statusRsp = gluetunGet(ENDPOINT_GLUETUN_VPN_STATUS)
                    .retrieve()
                    .toEntity(String.class);

            if (statusRsp.getStatusCode().is2xxSuccessful()) {
                JsonNode root = objectMapper.readTree(statusRsp.getBody());
                String gluetunStatus = root.path("status").asText("unknown");
                healthBuilder.withDetail("gluetun_status", gluetunStatus);

                if (!"running".equalsIgnoreCase(gluetunStatus)) {
                    overallHealthy = false;
                }
            } else {
                healthBuilder.withDetail("gluetun_api_error", "http " + statusRsp.getStatusCode());
                overallHealthy = false;
            }
        } catch (Exception e) {
            healthBuilder.withDetail("gluetun_api_exception", e.getMessage());
            overallHealthy = false;
        }

        // Gluetun portforward check
        try {
            ResponseEntity<String> portforwardRsp = gluetunGet(ENDPOINT_GLUETUN_VPN_PORTFORWARD)
                    .retrieve()
                    .toEntity(String.class);

            if (portforwardRsp.getStatusCode().is2xxSuccessful()) {
                JsonNode root = objectMapper.readTree(portforwardRsp.getBody());

                // If successful comes in format {"port":61127,"ports":[61127]}
                int portforwardPort = root.path("port").asInt(-1);
                healthBuilder.withDetail("gluetun_pf_port", portforwardPort > 0 ? portforwardPort : "none");
            }
        } catch (Exception e) {
            log.atDebug().log("Gluetun portforward check failed: {}", e.getMessage());
        }

        // Routing check through VPN proxy
        try {
            ResponseEntity<Void> routeRsp = vpnRestClient.head()
                    .uri(vpnProperties.routingCheckUrl())
                    .retrieve()
                    .toBodilessEntity();

            if (routeRsp.getStatusCode().value() >= 200
                    && routeRsp.getStatusCode().value() < 400) {
                healthBuilder.withDetail("gluetun_routing", "functional");
            } else {
                healthBuilder.withDetail("gluetun_routing", "failed with http " + routeRsp.getStatusCode().value());
                overallHealthy = false;
            }
        } catch (Exception e) {
            healthBuilder.withDetail("gluetun_routing_exception", e.getMessage());
            overallHealthy = false;
        }

        if (overallHealthy) {
            cachedHealth.set(healthBuilder.build());
        } else {
            cachedHealth.set(healthBuilder.down().build());
        }
    }

    private RestClient.RequestHeadersSpec<?> gluetunGet(String endpoint) {
        RestClient.RequestHeadersSpec<?> spec = gluetunRestClient.get().uri(endpoint);
        if (!gluetunProperties.apikey().isBlank()) {
            return spec.header("X-API-Key", gluetunProperties.apikey());
        }
        return spec;
    }
}
