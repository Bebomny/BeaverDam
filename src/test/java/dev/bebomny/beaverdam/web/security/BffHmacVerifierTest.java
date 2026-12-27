package dev.bebomny.beaverdam.web.security;

import dev.bebomny.beaverdam.web.config.WebConfigProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class BffHmacVerifierTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";
    private static final long FIXED_EPOCH = 1_700_000_000L;

    private final Clock fixedClock = Clock.fixed(Instant.ofEpochSecond(FIXED_EPOCH), ZoneOffset.UTC);
    private final BffHmacVerifier verifier = new BffHmacVerifier(
            new WebConfigProperties(Set.of("Admin@Example.com"), SECRET, 60L),
            fixedClock
    );

    @Test
    void verifiesValidSignatureIgnoringEmailAndHexCase() {
        String signature = verifier.computeSignature(
                "GET",
                "/api/watchpost/latest?interesting=true&page=0&size=50",
                FIXED_EPOCH,
                "Admin@Example.com"
        );

        assertThat(verifier.verify(
                "get",
                "/api/watchpost/latest?interesting=true&page=0&size=50",
                String.valueOf(FIXED_EPOCH),
                "  ADMIN@example.com  ",
                signature.toUpperCase()
        )).isTrue();
    }

    @Test
    void matchesSharedCrossLanguageHmacTestVector() {
        // Canonical payload: "GET\n/api/watchpost/stats?foo=bar\n1700000000\nadmin@example.com"
        String signature = verifier.computeSignature(
                "GET",
                "/api/watchpost/stats?foo=bar",
                FIXED_EPOCH,
                "admin@example.com"
        );

        assertThat(signature).isEqualTo("2172df57b79af4b653d45661108ce20bb8acd5cfb3d4be18b6eabfc2a29b310a");
        assertThat(verifier.verify(
                "GET",
                "/api/watchpost/stats?foo=bar",
                String.valueOf(FIXED_EPOCH),
                "admin@example.com",
                signature
        )).isTrue();
    }

    @Test
    void rejectsTamperedPathQueryMethodOrEmail() {
        String signature = verifier.computeSignature(
                "GET",
                "/api/watchpost/latest?interesting=true",
                FIXED_EPOCH,
                "admin@example.com"
        );

        assertThat(verifier.verify("POST", "/api/watchpost/latest?interesting=true", String.valueOf(FIXED_EPOCH), "admin@example.com", signature)).isFalse();
        assertThat(verifier.verify("GET", "/api/watchpost/latest?interesting=false", String.valueOf(FIXED_EPOCH), "admin@example.com", signature)).isFalse();
        assertThat(verifier.verify("GET", "/api/watchpost/stats", String.valueOf(FIXED_EPOCH), "admin@example.com", signature)).isFalse();
        assertThat(verifier.verify("GET", "/api/watchpost/latest?interesting=true", String.valueOf(FIXED_EPOCH), "other@example.com", signature)).isFalse();
    }

    @Test
    void enforcesClockSkewReplayWindow() {
        long boundaryPast = FIXED_EPOCH - 60;
        long boundaryFuture = FIXED_EPOCH + 60;
        long expired = FIXED_EPOCH - 61;
        long tooFarFuture = FIXED_EPOCH + 61;

        assertThat(verifier.verify("GET", "/api/watchpost/stats", String.valueOf(boundaryPast), "admin@example.com",
                verifier.computeSignature("GET", "/api/watchpost/stats", boundaryPast, "admin@example.com"))).isTrue();
        assertThat(verifier.verify("GET", "/api/watchpost/stats", String.valueOf(boundaryFuture), "admin@example.com",
                verifier.computeSignature("GET", "/api/watchpost/stats", boundaryFuture, "admin@example.com"))).isTrue();
        assertThat(verifier.verify("GET", "/api/watchpost/stats", String.valueOf(expired), "admin@example.com",
                verifier.computeSignature("GET", "/api/watchpost/stats", expired, "admin@example.com"))).isFalse();
        assertThat(verifier.verify("GET", "/api/watchpost/stats", String.valueOf(tooFarFuture), "admin@example.com",
                verifier.computeSignature("GET", "/api/watchpost/stats", tooFarFuture, "admin@example.com"))).isFalse();
    }

    @Test
    void rejectsMissingOrMalformedHeaders() {
        assertThat(verifier.verify("GET", "/api/watchpost/stats", "not-a-number", "admin@example.com", "deadbeef")).isFalse();
        assertThat(verifier.verify("GET", "/api/watchpost/stats", String.valueOf(FIXED_EPOCH), "   ", "deadbeef")).isFalse();
        assertThat(verifier.verify("GET", "/api/watchpost/stats", null, "admin@example.com", "deadbeef")).isFalse();
        assertThat(verifier.verify("GET", "/api/watchpost/stats", String.valueOf(FIXED_EPOCH), "admin@example.com", null)).isFalse();
    }
}
