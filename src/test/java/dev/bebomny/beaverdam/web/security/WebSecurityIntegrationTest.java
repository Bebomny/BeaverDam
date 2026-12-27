package dev.bebomny.beaverdam.web.security;

import dev.bebomny.beaverdam.analytics.AnalyticsQueryApi;
import dev.bebomny.beaverdam.analytics.api.DiscordMonitoredGuildResult;
import dev.bebomny.beaverdam.watchpost.WatchpostCommandApi;
import dev.bebomny.beaverdam.watchpost.WatchpostQueryApi;
import dev.bebomny.beaverdam.watchpost.api.ShowSeriesUpdateRequest;
import dev.bebomny.beaverdam.watchpost.api.WatchpostStatsResult;
import dev.bebomny.beaverdam.web.config.WebConfigProperties;
import dev.bebomny.beaverdam.web.controllers.AnalyticsController;
import dev.bebomny.beaverdam.web.controllers.WatchpostController;
import dev.bebomny.beaverdam.web.error.GlobalExceptionHandler;
import dev.bebomny.beaverdam.web.services.SseNotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {WatchpostController.class, AnalyticsController.class})
@Import({
        WebSecurityConfig.class,
        BffHmacAuthenticationFilter.class,
        BffHmacVerifier.class,
        ProblemDetailSecurityHandlers.class,
        GlobalExceptionHandler.class,
        WebSecurityIntegrationTest.PropertiesTestConfig.class
})
@TestPropertySource(properties = {
        "spring.mvc.problemdetails.enabled=true",
        "web.config.admin_email=Admin@Example.COM",
        "web.config.bff_secret=0123456789abcdef0123456789abcdef",
        "web.config.bff_max_clock_skew_seconds=60"
})
class WebSecurityIntegrationTest {

    @TestConfiguration
    @EnableConfigurationProperties(WebConfigProperties.class)
    static class PropertiesTestConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BffHmacVerifier bffHmacVerifier;

    @MockitoBean
    private WatchpostQueryApi watchpostQueryApi;

    @MockitoBean
    private WatchpostCommandApi watchpostCommandApi;

    @MockitoBean
    private SseNotificationService sseNotificationService;

    @MockitoBean
    private AnalyticsQueryApi analyticsQueryApi;

    @Test
    void publicAnalyticsEndpointPermitsUnauthenticatedRequests() throws Exception {
        when(analyticsQueryApi.getMonitoredGuilds())
                .thenReturn(List.of(new DiscordMonitoredGuildResult("123", "Guild", null)));

        mockMvc.perform(get("/api/analytics/monitoredguilds"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].guildName").value("Guild"));
    }

    @Test
    void adminEndpointRejectsMissingHeadersWithUnauthorizedProblemDetail() throws Exception {
        mockMvc.perform(get("/api/watchpost/stats"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Unauthorized"));
    }

    @Test
    void adminEndpointRejectsForgedPlainEmailHeaderWithoutHmac() throws Exception {
        mockMvc.perform(get("/api/watchpost/stats")
                        .header(BffHmacAuthenticationFilter.HEADER_USER_EMAIL, "admin@example.com"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void adminEndpointRejectsValidHmacForNonAdminUserWithForbiddenProblemDetail() throws Exception {
        long now = Instant.now().getEpochSecond();
        String sig = bffHmacVerifier.computeSignature("GET", "/api/watchpost/stats", now, "user@example.com");

        mockMvc.perform(get("/api/watchpost/stats")
                        .header(BffHmacAuthenticationFilter.HEADER_USER_EMAIL, "user@example.com")
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_TIMESTAMP, String.valueOf(now))
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_SIGNATURE, sig))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Forbidden"));
    }

    @Test
    void adminEndpointAllowsValidHmacWithCaseInsensitiveAdminEmailMatch() throws Exception {
        when(watchpostQueryApi.getStatistics())
                .thenReturn(new WatchpostStatsResult(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L));

        long now = Instant.now().getEpochSecond();
        String sig = bffHmacVerifier.computeSignature("GET", "/api/watchpost/stats", now, "admin@example.com");

        mockMvc.perform(get("/api/watchpost/stats")
                        .header(BffHmacAuthenticationFilter.HEADER_USER_EMAIL, "admin@example.com")
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_TIMESTAMP, String.valueOf(now))
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_SIGNATURE, sig))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEpisodes").value(5));
    }

    @Test
    void adminEndpointIncludesQueryStringInHmacVerification() throws Exception {
        when(watchpostQueryApi.getLatestAnimeItems(eq(true), any()))
                .thenReturn(new PageImpl<>(List.of()));

        long now = Instant.now().getEpochSecond();
        String validSig = bffHmacVerifier.computeSignature(
                "GET", "/api/watchpost/latest?interesting=true&page=0&size=50", now, "admin@example.com");

        mockMvc.perform(get("/api/watchpost/latest?interesting=true&page=0&size=50")
                        .header(BffHmacAuthenticationFilter.HEADER_USER_EMAIL, "admin@example.com")
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_TIMESTAMP, String.valueOf(now))
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_SIGNATURE, validSig))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/watchpost/latest?interesting=false&page=0&size=50")
                        .header(BffHmacAuthenticationFilter.HEADER_USER_EMAIL, "admin@example.com")
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_TIMESTAMP, String.valueOf(now))
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_SIGNATURE, validSig))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void globalExceptionHandlerReturnsProblemDetailForNotFoundBadRequestAndInternalError() throws Exception {
        long now = Instant.now().getEpochSecond();

        doThrow(new NoSuchElementException("Series id: 999 not found"))
                .when(watchpostCommandApi).updateShowSeriesState(eq(999L), any(ShowSeriesUpdateRequest.class));
        String notFoundSig = bffHmacVerifier.computeSignature("PATCH", "/api/watchpost/series/999", now, "admin@example.com");
        mockMvc.perform(patch("/api/watchpost/series/999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"interesting\":true,\"ignored\":false,\"autoDownload\":false}")
                        .header(BffHmacAuthenticationFilter.HEADER_USER_EMAIL, "admin@example.com")
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_TIMESTAMP, String.valueOf(now))
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_SIGNATURE, notFoundSig))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Series id: 999 not found"));

        doThrow(new IllegalArgumentException("Series cannot be both ignored and interesting"))
                .when(watchpostCommandApi).updateShowSeriesState(eq(10L), any(ShowSeriesUpdateRequest.class));
        String badReqSig = bffHmacVerifier.computeSignature("PATCH", "/api/watchpost/series/10", now, "admin@example.com");
        mockMvc.perform(patch("/api/watchpost/series/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"interesting\":true,\"ignored\":true,\"autoDownload\":false}")
                        .header(BffHmacAuthenticationFilter.HEADER_USER_EMAIL, "admin@example.com")
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_TIMESTAMP, String.valueOf(now))
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_SIGNATURE, badReqSig))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Series cannot be both ignored and interesting"));

        doThrow(new RuntimeException("sensitive internal SQL detail"))
                .when(watchpostCommandApi).manuallyAssignAniListIdAndFetchMetadata(10L, 42L);
        String errSig = bffHmacVerifier.computeSignature("POST", "/api/watchpost/series/10/metadata/anilist/42", now, "admin@example.com");
        mockMvc.perform(post("/api/watchpost/series/10/metadata/anilist/42")
                        .header(BffHmacAuthenticationFilter.HEADER_USER_EMAIL, "admin@example.com")
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_TIMESTAMP, String.valueOf(now))
                        .header(BffHmacAuthenticationFilter.HEADER_BFF_SIGNATURE, errSig))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.detail", not(containsString("sensitive internal SQL detail"))));
    }
}
