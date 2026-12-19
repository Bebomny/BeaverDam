package dev.bebomny.beaverdam.downloader.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(QBittorrentProperties.class)
public class QBittorrentConfig {

    @Bean("qbittorrentRestClient")
    public RestClient qbittorrentRestClient(
            ObjectProvider<RestClient.Builder> restClientBuilderProvider,
            QBittorrentProperties properties) {
        return restClientBuilderProvider.getIfAvailable(RestClient::builder)
                .clone()
                .baseUrl(properties.baseUrl())
                .build();
    }
}
