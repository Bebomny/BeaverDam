package dev.bebomny.beaverdam.web.config;

import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Validated
@ConfigurationProperties(prefix = "web.config")
public record WebConfigProperties(
        @NotEmpty Set<String> adminEmail
) {
    public WebConfigProperties {
        adminEmail = adminEmail == null
                ? Set.of()
                : adminEmail.stream()
                        .filter(Objects::nonNull)
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .collect(Collectors.toUnmodifiableSet());
    }
}
