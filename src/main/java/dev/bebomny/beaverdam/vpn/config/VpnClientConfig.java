package dev.bebomny.beaverdam.vpn.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
@EnableConfigurationProperties({VpnProperties.class, GluetunProperties.class})
@Slf4j
public class VpnClientConfig {

    @Bean(name = "vpnHttpClient")
    public HttpClient vpnHttpClient(VpnProperties vpnProperties) {
        HttpClient.Builder clientBuilder = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15));

        if (vpnProperties.enabled()) {
            log.atInfo().log("Configuring VPN HttpClient to route through proxy: {}:{}",
                    vpnProperties.host(), vpnProperties.port());
            clientBuilder.proxy(ProxySelector.of(
                    new InetSocketAddress(vpnProperties.host(), vpnProperties.port())));
        } else {
            log.atWarn().log("VPN routing is DISABLED. Outbound clients will use a direct connection.");
        }

        return clientBuilder.build();
    }

    @Bean(name = "vpnRestClient")
    public RestClient vpnRestClient(
            ObjectProvider<RestClient.Builder> restClientBuilderProvider,
            @Qualifier("vpnHttpClient") HttpClient vpnHttpClient) {
        return restClientBuilderProvider.getIfAvailable(RestClient::builder)
                .clone()
                .requestFactory(new JdkClientHttpRequestFactory(vpnHttpClient))
                .build();
    }

    @Bean(name = "gluetunRestClient")
    public RestClient gluetunRestClient(
            ObjectProvider<RestClient.Builder> restClientBuilderProvider,
            GluetunProperties gluetunProperties) {
        HttpClient localHttpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        return restClientBuilderProvider.getIfAvailable(RestClient::builder)
                .clone()
                .baseUrl(gluetunProperties.url())
                .requestFactory(new JdkClientHttpRequestFactory(localHttpClient))
                .build();
    }
}
