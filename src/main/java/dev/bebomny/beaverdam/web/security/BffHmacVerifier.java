package dev.bebomny.beaverdam.web.security;

import dev.bebomny.beaverdam.web.config.WebConfigProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Locale;

@Component
public class BffHmacVerifier {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final HexFormat HEX_FORMAT = HexFormat.of();

    private final byte[] secretKeyBytes;
    private final long maxClockSkewSeconds;
    private final Clock clock;

    @Autowired
    public BffHmacVerifier(WebConfigProperties webConfigProperties) {
        this(webConfigProperties, Clock.systemUTC());
    }

    BffHmacVerifier(WebConfigProperties webConfigProperties, Clock clock) {
        this.secretKeyBytes = webConfigProperties.bffSecret().getBytes(StandardCharsets.UTF_8);
        this.maxClockSkewSeconds = webConfigProperties.bffMaxClockSkewSeconds();
        this.clock = clock;
    }

    public boolean verify(
            String method,
            String pathAndQuery,
            String timestampHeader,
            String userEmail,
            String signatureHeader
    ) {
        if (method == null || pathAndQuery == null || timestampHeader == null
                || userEmail == null || signatureHeader == null) {
            return false;
        }

        String normalizedEmail = userEmail.trim().toLowerCase(Locale.ROOT);
        if (normalizedEmail.isEmpty()) {
            return false;
        }

        long timestampSeconds;
        try {
            timestampSeconds = Long.parseLong(timestampHeader.trim());
        } catch (NumberFormatException e) {
            return false;
        }

        long nowSeconds = clock.instant().getEpochSecond();
        if (Math.abs(nowSeconds - timestampSeconds) > maxClockSkewSeconds) {
            return false;
        }

        String canonicalPayload = buildCanonicalPayload(
                method,
                pathAndQuery,
                String.valueOf(timestampSeconds),
                normalizedEmail
        );
        byte[] expectedSignature = computeHmac(canonicalPayload).getBytes(StandardCharsets.UTF_8);
        byte[] providedSignature = signatureHeader.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);

        return MessageDigest.isEqual(expectedSignature, providedSignature);
    }

    public String computeSignature(String method, String pathAndQuery, long timestampSeconds, String userEmail) {
        String normalizedEmail = userEmail.trim().toLowerCase(Locale.ROOT);
        String canonicalPayload = buildCanonicalPayload(
                method,
                pathAndQuery,
                String.valueOf(timestampSeconds),
                normalizedEmail
        );
        return computeHmac(canonicalPayload);
    }

    static String buildCanonicalPayload(
            String method,
            String pathAndQuery,
            String timestampSeconds,
            String normalizedEmail
    ) {
        return method.toUpperCase(Locale.ROOT)
                + "\n" + pathAndQuery
                + "\n" + timestampSeconds
                + "\n" + normalizedEmail;
    }

    private String computeHmac(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secretKeyBytes, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HEX_FORMAT.formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", e);
        }
    }
}
