package dev.bebomny.beaverdam.vpn.health;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.bebomny.beaverdam.vpn.config.GluetunProperties;
import dev.bebomny.beaverdam.vpn.config.VpnProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class VpnHealthIndicatorTest {

    private static final String GLUETUN_URL = "http://gluetun:8000";
    private static final String ROUTING_CHECK_URL = "https://1.1.1.1";

    private MockRestServiceServer gluetunServer;
    private MockRestServiceServer vpnServer;
    private ObjectProvider<ObjectMapper> objectMapperProvider;
    private RestClient gluetunRestClient;
    private RestClient vpnRestClient;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        RestClient.Builder gluetunBuilder = RestClient.builder().baseUrl(GLUETUN_URL);
        gluetunServer = MockRestServiceServer.bindTo(gluetunBuilder).build();
        gluetunRestClient = gluetunBuilder.build();

        RestClient.Builder vpnBuilder = RestClient.builder();
        vpnServer = MockRestServiceServer.bindTo(vpnBuilder).build();
        vpnRestClient = vpnBuilder.build();

        objectMapperProvider = mock(ObjectProvider.class);
        when(objectMapperProvider.getIfAvailable(any())).thenReturn(new ObjectMapper());
    }

    @Test
    void pollVpnStatusReportsUpWhenGluetunRunningAndSchemedRoutingCheckSucceeds() {
        VpnProperties vpnProperties = new VpnProperties(true, "localhost", 8888, ROUTING_CHECK_URL);
        GluetunProperties gluetunProperties = new GluetunProperties(GLUETUN_URL, "secret-key");
        VpnHealthIndicator indicator = new VpnHealthIndicator(
                vpnRestClient, gluetunRestClient, vpnProperties, gluetunProperties, objectMapperProvider);

        gluetunServer.expect(requestTo(GLUETUN_URL + "/v1/vpn/status"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-API-Key", "secret-key"))
                .andRespond(withSuccess("{\"status\":\"running\"}", MediaType.APPLICATION_JSON));
        gluetunServer.expect(requestTo(GLUETUN_URL + "/v1/portforward"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-API-Key", "secret-key"))
                .andRespond(withSuccess("{\"port\":61127,\"ports\":[61127]}", MediaType.APPLICATION_JSON));
        vpnServer.expect(requestTo(ROUTING_CHECK_URL))
                .andExpect(method(HttpMethod.HEAD))
                .andRespond(withStatus(HttpStatus.MOVED_PERMANENTLY));

        indicator.pollVpnStatus();

        Health health = indicator.health();
        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails())
                .containsEntry("gluetun_status", "running")
                .containsEntry("gluetun_pf_port", 61127)
                .containsEntry("gluetun_routing", "functional");
        gluetunServer.verify();
        vpnServer.verify();
    }

    @Test
    void pollVpnStatusReportsDownWhenRoutingCheckFails() {
        VpnProperties vpnProperties = new VpnProperties(true, "localhost", 8888, ROUTING_CHECK_URL);
        GluetunProperties gluetunProperties = new GluetunProperties(GLUETUN_URL, "");
        VpnHealthIndicator indicator = new VpnHealthIndicator(
                vpnRestClient, gluetunRestClient, vpnProperties, gluetunProperties, objectMapperProvider);

        gluetunServer.expect(requestTo(GLUETUN_URL + "/v1/vpn/status"))
                .andRespond(withSuccess("{\"status\":\"running\"}", MediaType.APPLICATION_JSON));
        gluetunServer.expect(requestTo(GLUETUN_URL + "/v1/portforward"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        vpnServer.expect(requestTo(ROUTING_CHECK_URL))
                .andExpect(method(HttpMethod.HEAD))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        indicator.pollVpnStatus();

        Health health = indicator.health();
        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsKey("gluetun_routing_exception");
        gluetunServer.verify();
        vpnServer.verify();
    }

    @Test
    void healthReportsOutOfServiceWhenVpnDisabled() {
        VpnProperties vpnProperties = new VpnProperties(false, "localhost", 8888, ROUTING_CHECK_URL);
        GluetunProperties gluetunProperties = new GluetunProperties(GLUETUN_URL, "");
        VpnHealthIndicator indicator = new VpnHealthIndicator(
                vpnRestClient, gluetunRestClient, vpnProperties, gluetunProperties, objectMapperProvider);

        indicator.pollVpnStatus();

        Health health = indicator.health();
        assertThat(health.getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
        assertThat(health.getDetails()).containsEntry("status", "VPN Disabled by configuration");
    }
}
