package dev.bebomny.beaverdam.watchpost.services;

import dev.bebomny.beaverdam.watchpost.dto.AniListDto;
import dev.bebomny.beaverdam.watchpost.events.WatchpostMetadataNotFoundEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@ExtendWith(MockitoExtension.class)
class AniListApiServiceTest {

    private static final String ANILIST_URL = "https://graphql.anilist.co";

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private MockRestServiceServer mockServer;
    private AtomicInteger sleepCalls;
    private AniListApiService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(ANILIST_URL)
                .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE);
        mockServer = MockRestServiceServer.bindTo(builder).build();
        sleepCalls = new AtomicInteger();
        service = new AniListApiService(builder.build(), eventPublisher, millis -> sleepCalls.incrementAndGet());
    }

    @Test
    void fetchAnimeMetadataReturnsEmptyAndPublishesNotFoundEventOn404() {
        mockServer.expect(requestTo(ANILIST_URL))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        Optional<AniListDto.Media> result = service.fetchAnimeMetadata("Missing Show", 12L);

        assertThat(result).isEmpty();
        verify(eventPublisher).publishEvent(new WatchpostMetadataNotFoundEvent("Missing Show", 12L));
        assertThat(sleepCalls.get()).isZero();
        mockServer.verify();
    }

    @Test
    void fetchAnimeMetadataRetriesOn429AndSucceedsOnSubsequentAttempt() {
        mockServer.expect(requestTo(ANILIST_URL))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        mockServer.expect(requestTo(ANILIST_URL))
                .andRespond(withSuccess("""
                        {
                          "data": {
                            "Media": {
                              "id": 154587,
                              "idMal": 52991,
                              "title": { "english": "Frieren", "romaji": "Sousou no Frieren" },
                              "coverImage": { "large": "https://img.example/frieren.jpg" },
                              "description": "Journey",
                              "genres": ["Fantasy"],
                              "status": "FINISHED"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        Optional<AniListDto.Media> result = service.fetchAnimeMetadata("Frieren", 10L);

        assertThat(result).isPresent();
        assertThat(result.get().id()).isEqualTo(154587L);
        assertThat(sleepCalls.get()).isEqualTo(1);
        verifyNoInteractions(eventPublisher);
        mockServer.verify();
    }

    @Test
    void fetchAnimeMetadataThrowsAniListApiExceptionWhen429RetriesExhausted() {
        mockServer.expect(times(3), requestTo(ANILIST_URL))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> service.fetchAnimeMetadata("Frieren", 10L))
                .isInstanceOf(AniListApiException.class)
                .hasMessageContaining("rate limit exhausted");

        assertThat(sleepCalls.get()).isEqualTo(2);
        verifyNoInteractions(eventPublisher);
        mockServer.verify();
    }

    @Test
    void fetchAnimeMetadataThrowsAniListApiExceptionOnServerError() {
        mockServer.expect(requestTo(ANILIST_URL))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> service.fetchAnimeMetadata("Frieren", 10L))
                .isInstanceOf(AniListApiException.class);

        verifyNoInteractions(eventPublisher);
        mockServer.verify();
    }

    @Test
    void fetchAnimeMetadataByIdReturnsEmptyOn404() {
        mockServer.expect(requestTo(ANILIST_URL))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        Optional<AniListDto.Media> result = service.fetchAnimeMetadataById(10L, 999999L);

        assertThat(result).isEmpty();
        mockServer.verify();
    }

    @Test
    void fetchAnimeMetadataByIdThrowsAniListApiExceptionOnServerError() {
        mockServer.expect(requestTo(ANILIST_URL))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> service.fetchAnimeMetadataById(10L, 154587L))
                .isInstanceOf(AniListApiException.class);

        mockServer.verify();
    }
}
