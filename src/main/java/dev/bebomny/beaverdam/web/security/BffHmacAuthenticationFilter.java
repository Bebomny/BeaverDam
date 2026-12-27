package dev.bebomny.beaverdam.web.security;

import dev.bebomny.beaverdam.web.config.WebConfigProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

@Slf4j
@Component
@RequiredArgsConstructor
public class BffHmacAuthenticationFilter extends OncePerRequestFilter {

    public static final String HEADER_USER_EMAIL = "X-User-Email";
    public static final String HEADER_BFF_TIMESTAMP = "X-BFF-Timestamp";
    public static final String HEADER_BFF_SIGNATURE = "X-BFF-Signature";

    private final BffHmacVerifier bffHmacVerifier;
    private final WebConfigProperties webConfigProperties;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String userEmail = request.getHeader(HEADER_USER_EMAIL);
        String timestamp = request.getHeader(HEADER_BFF_TIMESTAMP);
        String signature = request.getHeader(HEADER_BFF_SIGNATURE);

        boolean hasAnyAuthHeader = userEmail != null || timestamp != null || signature != null;
        if (hasAnyAuthHeader) {
            String pathAndQuery = resolvePathAndQuery(request);
            if (bffHmacVerifier.verify(request.getMethod(), pathAndQuery, timestamp, userEmail, signature)) {
                String normalizedEmail = userEmail.trim().toLowerCase(Locale.ROOT);
                boolean isAdmin = webConfigProperties.adminEmail().contains(normalizedEmail);
                List<GrantedAuthority> authorities = isAdmin
                        ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_USER"))
                        : List.of(new SimpleGrantedAuthority("ROLE_USER"));

                UsernamePasswordAuthenticationToken authentication =
                        UsernamePasswordAuthenticationToken.authenticated(normalizedEmail, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } else {
                log.atWarn().log("Rejected invalid BFF HMAC authentication for {} {}", request.getMethod(), request.getRequestURI());
                SecurityContextHolder.clearContext();
            }
        }

        filterChain.doFilter(request, response);
    }

    private static String resolvePathAndQuery(HttpServletRequest request) {
        String query = request.getQueryString();
        if (query != null && !query.isEmpty()) {
            return request.getRequestURI() + "?" + query;
        }
        return request.getRequestURI();
    }
}
