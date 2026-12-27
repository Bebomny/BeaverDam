package dev.bebomny.beaverdam.web.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Validated
@ConfigurationProperties(prefix = "web.config")
public record WebConfigProperties(
        @NotEmpty Set<String> adminEmail,
        @NotBlank @Size(min = 32) String bffSecret,
        @Positive Long bffMaxClockSkewSeconds
) {
    private static final long DEFAULT_MAX_CLOCK_SKEW_SECONDS = 60L;

    public WebConfigProperties {
        adminEmail = adminEmail == null
                ? Set.of()
                : adminEmail.stream()
                        .filter(Objects::nonNull)
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .map(s -> s.toLowerCase(Locale.ROOT))
                        .collect(Collectors.toUnmodifiableSet());
        bffMaxClockSkewSeconds = bffMaxClockSkewSeconds != null
                ? bffMaxClockSkewSeconds
                : DEFAULT_MAX_CLOCK_SKEW_SECONDS;
    }
}
