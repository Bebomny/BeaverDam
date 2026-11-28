package dev.bebomny.beaverdam.watchpost.services;

import dev.bebomny.beaverdam.watchpost.events.WatchpostMetadataNotFoundEvent;
import dev.bebomny.beaverdam.watchpost.dto.AniListDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.util.Optional;

@Slf4j
@Service
public class AniListApiService {

    private static final int MAX_RATE_LIMIT_RETRIES = 3;
    private static final long RATE_LIMIT_BACKOFF_MS = 60_000L;

    @FunctionalInterface
    interface SleepStrategy {
        void sleep(long millis) throws InterruptedException;
    }

    private final ApplicationEventPublisher eventPublisher;
    private final RestClient restClient;
    private final SleepStrategy sleepStrategy;

    private static final String TITLE_SEARCH_QUERY = """
            query ($search: String) {
              Media (search: $search, type: ANIME) {
                id
                idMal
                title {
                  english
                  romaji
                }
                coverImage {
                  large
                }
                description(asHtml: false)
                genres
                status
              }
            }
            """;

    private static final String ID_SEARCH_QUERY = """
            query ($id: Int) {
              Media (id: $id, type: ANIME) {
                id
                idMal
                title {
                  english
                  romaji
                }
                coverImage {
                  large
                }
                description(asHtml: false)
                genres
                status
              }
            }
            """;

    @Autowired
    public AniListApiService(@Qualifier("vpnHttpClient") HttpClient vpnHttpClient, ApplicationEventPublisher applicationEventPublisher) {
        this(buildRestClient(vpnHttpClient), applicationEventPublisher, Thread::sleep);
    }

    AniListApiService(RestClient restClient, ApplicationEventPublisher applicationEventPublisher, SleepStrategy sleepStrategy) {
        this.restClient = restClient;
        this.eventPublisher = applicationEventPublisher;
        this.sleepStrategy = sleepStrategy;
    }

    private static RestClient buildRestClient(HttpClient vpnHttpClient) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(vpnHttpClient);

        return RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl("https://graphql.anilist.co")
                .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    public Optional<AniListDto.Media> fetchAnimeMetadata(String cleanTitle, Long seriesId) {
        AniListDto.GraphQLRequest requestPayload = new AniListDto.GraphQLRequest(TITLE_SEARCH_QUERY, new AniListDto.SearchVariables(cleanTitle));

        for (int attempt = 1; attempt <= MAX_RATE_LIMIT_RETRIES; attempt++) {
            try {
                AniListDto.Response response = restClient.post()
                        .body(requestPayload)
                        .retrieve()
                        .body(AniListDto.Response.class);

                if (response != null && response.data() != null && response.data().media() != null) {
                    return Optional.of(response.data().media());
                }
                return Optional.empty();
            } catch (HttpClientErrorException.NotFound e) {
                log.atWarn().log("AniList found no results for: {}", cleanTitle);
                //TODO: make this an alert, and make the user assign this manually
                eventPublisher.publishEvent(new WatchpostMetadataNotFoundEvent(cleanTitle, seriesId));
                return Optional.empty();
            } catch (HttpClientErrorException.TooManyRequests e) {
                log.atWarn().log("AniList Rate Limit hit on attempt {}/{} for {}", attempt, MAX_RATE_LIMIT_RETRIES, cleanTitle);
                if (attempt == MAX_RATE_LIMIT_RETRIES) {
                    throw new AniListApiException(
                            "AniList rate limit exhausted after " + MAX_RATE_LIMIT_RETRIES + " attempts for: " + cleanTitle, e);
                }
                try {
                    sleepStrategy.sleep(RATE_LIMIT_BACKOFF_MS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new AniListApiException("Interrupted while waiting to retry AniList request for: " + cleanTitle, ie);
                }
            } catch (AniListApiException e) {
                throw e;
            } catch (Exception e) {
                log.atError().log("Failed to fetch data from AniList for {}", cleanTitle, e);
                throw new AniListApiException("Failed to fetch data from AniList for: " + cleanTitle, e);
            }
        }

        return Optional.empty();
    }

    public Optional<AniListDto.Media> fetchAnimeMetadataById(Long seriesId, Long aniListId) {
        AniListDto.GraphQLRequest requestPayload = new AniListDto.GraphQLRequest(ID_SEARCH_QUERY, new AniListDto.IdVariables(Math.toIntExact(aniListId)));

        try {
            AniListDto.Response response = restClient.post()
                    .body(requestPayload)
                    .retrieve()
                    .body(AniListDto.Response.class);

            if (response != null && response.data() != null && response.data().media() != null) {
                return Optional.of(response.data().media());
            }
            return Optional.empty();
        } catch (HttpClientErrorException.NotFound e) {
            log.atWarn().log("AniList found no results for AniList ID: {} (series ID: {}). Are you sure you got the ID correctly?", aniListId, seriesId);
            return Optional.empty();
        } catch (Exception e) {
            log.atError().log("Failed to fetch data from AniList for AniList ID {} (series ID: {})", aniListId, seriesId, e);
            throw new AniListApiException("Failed to fetch data from AniList for AniList ID: " + aniListId, e);
        }
    }
}
