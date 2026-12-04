package com.preen.preen_backend.review.client;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.review.config.SpotifyProperties;
import com.preen.preen_backend.review.dto.MusicTrackResponse;
import com.preen.preen_backend.review.exception.ReviewErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Spotify 곡 검색(SpotifyClient) 단위 테스트. 실제 Spotify는 호출하지 않는다. */
class SpotifyClientTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-03T03:00:00Z"), ZoneOffset.UTC);
    private static final String TOKEN_JSON = """
            {"access_token": "token-1", "token_type": "Bearer", "expires_in": 3600}
            """;
    private static final String SEARCH_JSON = """
            {"tracks": {"href": "x", "items": [
              {"id": "track-1", "name": "밤편지", "popularity": 70,
               "artists": [{"name": "아이유"}, {"name": "피처링"}],
               "album": {"name": "팔레트", "images": [{"url": "https://i.scdn.co/640", "width": 640},
                                                    {"url": "https://i.scdn.co/300", "width": 300}]}},
              {"id": "track-2", "name": "이미지 없는 곡", "artists": [], "album": {"images": []}}
            ]}}
            """;

    private MockRestServiceServer server;

    private SpotifyClient client(SpotifyProperties properties) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        SpotifyClient client = new SpotifyClient(properties, CLOCK);
        ReflectionTestUtils.setField(client, "restClient", builder.build());
        return client;
    }

    private SpotifyClient configuredClient() {
        return client(new SpotifyProperties("client-id", "client-secret"));
    }

    private void expectToken() {
        server.expect(requestTo(SpotifyClient.TOKEN_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", startsWith("Basic ")))
                .andExpect(content().string("grant_type=client_credentials"))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    }

    @AfterEach
    void verifyRequests() {
        if (server != null) {
            server.verify();
        }
    }

    @Test
    @DisplayName("토큰을 받아 곡을 검색하고, 가수는 쉼표로 잇고 앨범 이미지는 가장 큰 것을 쓴다")
    void searchTracks() {
        SpotifyClient client = configuredClient();
        expectToken();
        server.expect(requestTo(startsWith(SpotifyClient.SEARCH_URL)))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer token-1"))
                .andExpect(queryParam("type", "track"))
                .andExpect(queryParam("limit", "5"))
                .andRespond(withSuccess(SEARCH_JSON, MediaType.APPLICATION_JSON));

        List<MusicTrackResponse> tracks = client.searchTracks("밤편지", 5);

        assertEquals(2, tracks.size());
        assertEquals(new MusicTrackResponse("track-1", "밤편지", "아이유, 피처링", "https://i.scdn.co/640"),
                tracks.get(0));
        assertEquals("", tracks.get(1).artist());
        assertNull(tracks.get(1).albumImageUrl());
    }

    @Test
    @DisplayName("토큰이 만료되기 전에는 다시 발급받지 않는다")
    void reuseToken() {
        SpotifyClient client = configuredClient();
        expectToken();
        server.expect(requestTo(startsWith(SpotifyClient.SEARCH_URL)))
                .andRespond(withSuccess(SEARCH_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(startsWith(SpotifyClient.SEARCH_URL)))
                .andExpect(header("Authorization", "Bearer token-1"))
                .andRespond(withSuccess(SEARCH_JSON, MediaType.APPLICATION_JSON));

        client.searchTracks("a", 10);
        client.searchTracks("b", 10);
    }

    @Test
    @DisplayName("키가 비어 있으면 Spotify를 호출하지 않고 MUSIC_SEARCH_UNAVAILABLE")
    void rejectWhenNotConfigured() {
        SpotifyClient client = client(new SpotifyProperties("", ""));

        BusinessException error = assertThrows(BusinessException.class, () -> client.searchTracks("a", 10));

        assertEquals(ReviewErrorCode.MUSIC_SEARCH_UNAVAILABLE, error.getErrorCode());
    }

    @Test
    @DisplayName("Spotify 검색이 실패하면 MUSIC_SEARCH_UNAVAILABLE")
    void searchFailure() {
        SpotifyClient client = configuredClient();
        expectToken();
        server.expect(requestTo(startsWith(SpotifyClient.SEARCH_URL)))
                .andRespond(withServerError());

        BusinessException error = assertThrows(BusinessException.class, () -> client.searchTracks("a", 10));

        assertEquals(ReviewErrorCode.MUSIC_SEARCH_UNAVAILABLE, error.getErrorCode());
    }

    @Test
    @DisplayName("검색에서 401이 나면 저장한 토큰을 버리고 다음 검색 때 새로 발급받는다")
    void refreshTokenAfterUnauthorized() {
        SpotifyClient client = configuredClient();
        expectToken();
        server.expect(requestTo(startsWith(SpotifyClient.SEARCH_URL)))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        expectToken();
        server.expect(requestTo(startsWith(SpotifyClient.SEARCH_URL)))
                .andRespond(withSuccess(SEARCH_JSON, MediaType.APPLICATION_JSON));

        assertThrows(BusinessException.class, () -> client.searchTracks("a", 10));
        assertEquals(2, client.searchTracks("a", 10).size());
    }
}
