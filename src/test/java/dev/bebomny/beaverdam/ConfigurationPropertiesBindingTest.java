package dev.bebomny.beaverdam;

import dev.bebomny.beaverdam.analytics.config.AnalyticsDiscordProperties;
import dev.bebomny.beaverdam.common.config.LegacyDatabaseProperties;
import dev.bebomny.beaverdam.discord.config.DiscordProperties;
import dev.bebomny.beaverdam.dockerintegration.config.DockerIntegrationProperties;
import dev.bebomny.beaverdam.downloader.client.QBittorrentClient;
import dev.bebomny.beaverdam.downloader.config.QBittorrentConfig;
import dev.bebomny.beaverdam.downloader.config.QBittorrentProperties;
import dev.bebomny.beaverdam.vpn.config.GluetunProperties;
import dev.bebomny.beaverdam.vpn.config.VpnClientConfig;
import dev.bebomny.beaverdam.vpn.config.VpnProperties;
import dev.bebomny.beaverdam.vpn.health.VpnHealthIndicator;
import dev.bebomny.beaverdam.watchpost.config.WatchpostProperties;
import dev.bebomny.beaverdam.web.config.WebConfigProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationPropertiesBindException;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigurationPropertiesBindingTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(AllPropertiesConfig.class);

    @Test
    void bindsAllModulePropertiesWithExistingPropertyKeys() {
        contextRunner
                .withPropertyValues(
                        "qbit.api.base_url=http://qbit:8080",
                        "qbit.api.username=admin",
                        "qbit.api.password=secret",
                        "watchpost.vpn.enabled=true",
                        "watchpost.vpn.host=gluetun",
                        "watchpost.vpn.port=8888",
                        "watchpost.vpn.routing-check-url=https://1.1.1.1",
                        "gluetun.url=http://gluetun:8000",
                        "gluetun.apikey=gluetun-key",
                        "watchpost.showseries.poll_interval=1800000",
                        "watchpost.showseries.default_share_ratio=2.0",
                        "watchpost.downloader.default_tag=beaverdam",
                        "discord.bot.token=bot-token",
                        "discord.bot.owner_id=12345",
                        "discord.bot.main_guild_id=67890",
                        "discord.alert.anime.control_panel_channel=111",
                        "discord.alert.anime.interesting_anime_channel=222",
                        "discord.alert.anime.silent_channel=333",
                        "discord.alert.log_channel=444",
                        "discord.docker_servers.fallback_server_address=mc.example.com",
                        "docker-integration.host=tcp://localhost:2375",
                        "analytics.discord.monitored_guilds=100,200",
                        "legacy.db.url=jdbc:postgresql://localhost:5432/legacy",
                        "legacy.db.username=legacy_user",
                        "legacy.db.password=legacy_pass",
                        "web.config.admin_email=Admin@Example.com,owner@example.com",
                        "web.config.bff_secret=0123456789abcdef0123456789abcdef"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(QBittorrentProperties.class))
                            .isEqualTo(new QBittorrentProperties("http://qbit:8080", "admin", "secret"));

                    VpnProperties vpn = context.getBean(VpnProperties.class);
                    assertThat(vpn.enabled()).isTrue();
                    assertThat(vpn.host()).isEqualTo("gluetun");
                    assertThat(vpn.port()).isEqualTo(8888);
                    assertThat(vpn.routingCheckUrl()).isEqualTo("https://1.1.1.1");

                    assertThat(context.getBean(GluetunProperties.class))
                            .isEqualTo(new GluetunProperties("http://gluetun:8000", "gluetun-key"));

                    WatchpostProperties watchpost = context.getBean(WatchpostProperties.class);
                    assertThat(watchpost.showseries().pollInterval()).isEqualTo(1800000L);
                    assertThat(watchpost.showseries().defaultShareRatio()).isEqualTo("2.0");
                    assertThat(watchpost.downloader().defaultTag()).isEqualTo("beaverdam");

                    DiscordProperties discord = context.getBean(DiscordProperties.class);
                    assertThat(discord.bot().token()).isEqualTo("bot-token");
                    assertThat(discord.alert().anime().controlPanelChannel()).isEqualTo("111");
                    assertThat(discord.dockerServers().fallbackServerAddress()).isEqualTo("mc.example.com");

                    assertThat(context.getBean(DockerIntegrationProperties.class).host())
                            .isEqualTo("tcp://localhost:2375");
                    assertThat(context.getBean(AnalyticsDiscordProperties.class).monitoredGuilds())
                            .containsExactly(100L, 200L);
                    assertThat(context.getBean(LegacyDatabaseProperties.class).username())
                            .isEqualTo("legacy_user");
                    WebConfigProperties webConfig = context.getBean(WebConfigProperties.class);
                    assertThat(webConfig.adminEmail())
                            .containsExactlyInAnyOrder("admin@example.com", "owner@example.com");
                    assertThat(webConfig.bffSecret()).isEqualTo("0123456789abcdef0123456789abcdef");
                    assertThat(webConfig.bffMaxClockSkewSeconds()).isEqualTo(60L);
                });
    }

    @Test
    void allowsOptionalAndDisabledModePropertiesToBeBlank() {
        contextRunner
                .withPropertyValues(
                        "qbit.api.base_url=http://qbit:8080",
                        "qbit.api.username=admin",
                        "qbit.api.password=secret",
                        "watchpost.vpn.enabled=false",
                        "watchpost.vpn.host=",
                        "watchpost.vpn.routing-check-url=",
                        "gluetun.apikey=",
                        "discord.bot.token=bot-token",
                        "discord.bot.owner_id=12345",
                        "discord.bot.main_guild_id=67890",
                        "discord.alert.anime.control_panel_channel=111",
                        "discord.alert.anime.interesting_anime_channel=222",
                        "discord.alert.anime.silent_channel=333",
                        "discord.alert.log_channel=444",
                        "discord.docker_servers.fallback_server_address=",
                        "analytics.discord.monitored_guilds=",
                        "legacy.db.url=",
                        "legacy.db.username=",
                        "legacy.db.password=",
                        "web.config.admin_email=admin@example.com",
                        "web.config.bff_secret=0123456789abcdef0123456789abcdef"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(VpnProperties.class).enabled()).isFalse();
                    assertThat(context.getBean(GluetunProperties.class).apikey()).isEmpty();
                    assertThat(context.getBean(AnalyticsDiscordProperties.class).monitoredGuilds()).isEmpty();
                    assertThat(context.getBean(LegacyDatabaseProperties.class).url()).isEmpty();
                });
    }

    @Test
    void failsFastWhenQBittorrentBaseUrlIsBlank() {
        new ApplicationContextRunner()
                .withUserConfiguration(QBittorrentPropertiesOnlyConfig.class)
                .withPropertyValues(
                        "qbit.api.base_url=",
                        "qbit.api.username=admin",
                        "qbit.api.password=secret"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(ConfigurationPropertiesBindException.class)
                            .hasRootCauseInstanceOf(BindValidationException.class);
                });
    }

    @Test
    void failsFastWhenVpnPortIsOutOfRangeOrRoutingCheckUrlMissingScheme() {
        new ApplicationContextRunner()
                .withUserConfiguration(VpnPropertiesOnlyConfig.class)
                .withPropertyValues(
                        "watchpost.vpn.enabled=true",
                        "watchpost.vpn.host=localhost",
                        "watchpost.vpn.port=70000"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(ConfigurationPropertiesBindException.class)
                            .hasRootCauseInstanceOf(BindValidationException.class);
                });

        new ApplicationContextRunner()
                .withUserConfiguration(VpnPropertiesOnlyConfig.class)
                .withPropertyValues(
                        "watchpost.vpn.enabled=true",
                        "watchpost.vpn.host=localhost",
                        "watchpost.vpn.port=8888",
                        "watchpost.vpn.routing-check-url=1.1.1.1"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(ConfigurationPropertiesBindException.class)
                            .hasRootCauseInstanceOf(BindValidationException.class);
                });
    }

    @Test
    void failsFastWhenWebAdminEmailIsEmptyOrBffSecretTooShort() {
        new ApplicationContextRunner()
                .withUserConfiguration(WebPropertiesOnlyConfig.class)
                .withPropertyValues(
                        "web.config.admin_email=",
                        "web.config.bff_secret=0123456789abcdef0123456789abcdef"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(ConfigurationPropertiesBindException.class)
                            .hasRootCauseInstanceOf(BindValidationException.class);
                });

        new ApplicationContextRunner()
                .withUserConfiguration(WebPropertiesOnlyConfig.class)
                .withPropertyValues(
                        "web.config.admin_email=admin@example.com",
                        "web.config.bff_secret=too-short"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(ConfigurationPropertiesBindException.class)
                            .hasRootCauseInstanceOf(BindValidationException.class);
                });
    }

    @Test
    void qbittorrentAndVpnRestClientsCoexistWithoutBeanCollision() {
        new ApplicationContextRunner()
                .withUserConfiguration(
                        QBittorrentConfig.class,
                        QBittorrentClient.class,
                        VpnClientConfig.class,
                        VpnHealthIndicator.class
                )
                .withPropertyValues(
                        "qbit.api.base_url=http://qbit:8080",
                        "qbit.api.username=admin",
                        "qbit.api.password=secret",
                        "watchpost.vpn.enabled=true",
                        "watchpost.vpn.host=localhost",
                        "watchpost.vpn.port=8888",
                        "gluetun.url=http://gluetun:8000"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBeansOfType(RestClient.class))
                            .containsOnlyKeys("qbittorrentRestClient", "vpnRestClient", "gluetunRestClient");
                    assertThat(context).hasSingleBean(QBittorrentClient.class);
                    assertThat(context).hasSingleBean(VpnHealthIndicator.class);
                });
    }

    @Configuration
    @EnableConfigurationProperties({
            QBittorrentProperties.class,
            VpnProperties.class,
            GluetunProperties.class,
            WatchpostProperties.class,
            DiscordProperties.class,
            DockerIntegrationProperties.class,
            AnalyticsDiscordProperties.class,
            LegacyDatabaseProperties.class,
            WebConfigProperties.class
    })
    static class AllPropertiesConfig {
    }

    @Configuration
    @EnableConfigurationProperties(QBittorrentProperties.class)
    static class QBittorrentPropertiesOnlyConfig {
    }

    @Configuration
    @EnableConfigurationProperties(VpnProperties.class)
    static class VpnPropertiesOnlyConfig {
    }

    @Configuration
    @EnableConfigurationProperties(WebConfigProperties.class)
    static class WebPropertiesOnlyConfig {
    }
}
