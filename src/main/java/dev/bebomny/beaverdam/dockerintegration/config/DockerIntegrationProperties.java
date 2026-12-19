package dev.bebomny.beaverdam.dockerintegration.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "docker-integration")
public record DockerIntegrationProperties(
        @DefaultValue("unix:///var/run/docker.sock") @NotBlank String host
) {
}
