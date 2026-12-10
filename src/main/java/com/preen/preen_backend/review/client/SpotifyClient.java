package com.preen.preen_backend.review.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.review.config.SpotifyProperties;
import com.preen.preen_backend.review.dto.MusicTrackResponse;
import com.preen.preen_backend.review.exception.ReviewErrorCode;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Spotify Web API로 곡을 검색한다. 회원 로그인이 필요 없는 Client Credentials 방식을 쓴다.
 * 발급받은 토큰(약 1시간 유효)은 만료 1분 전까지 메모리에 두고 다시 쓴다.
 */
@Component
@EnableConfigurationProperties(SpotifyProperties.class)
public class SpotifyClient {

    static final String TOKEN_URL = "https://accounts.spotify.com/api/token";
    static final String SEARCH_URL = "https://api.spotify.com/v1/search";
    private static final long TOKEN_REFRESH_MARGIN_SECONDS = 60;

    private final RestClient restClient;
    private final SpotifyProperties properties;
    private final Clock clock;

    private String accessToken;
    private Instant tokenExpiresAt = Instant.EPOCH;

    public SpotifyClient(SpotifyProperties properties, Clock clock) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
        this.properties = properties;
        this.clock = clock;
    }

    /** 곡 이름·가수 이름으로 곡을 검색한다. 실패하면 MUSIC_SEARCH_UNAVAILABLE(502)를 던진다. */
    public List<MusicTrackResponse> searchTracks(String query, int limit) {
        String token = accessToken();
        SearchResult result;
        try {
            result = restClient.get()
                    .uri(SEARCH_URL + "?q={query}&type=track&limit={limit}&market=KR", query, limit)
                    .headers(headers -> headers.setBearerAuth(token))
                    .retrieve()
                    .body(SearchResult.class);
        } catch (HttpClientErrorException.Unauthorized expiredToken) {
            clearAccessToken();
            throw new BusinessException(ReviewErrorCode.MUSIC_SEARCH_UNAVAILABLE);
        } catch (RestClientException error) {
            throw new BusinessException(ReviewErrorCode.MUSIC_SEARCH_UNAVAILABLE);
        }

        boolean hasNoTracks = result == null || result.tracks() == null || result.tracks().items() == null;
        if (hasNoTracks) {
            return List.of();
        }
        return result.tracks().items().stream()
                .filter(Objects::nonNull)
                .map(SpotifyClient::toTrack)
                .toList();
    }

    // 저장해 둔 토큰이 아직 쓸 만하면 그대로 쓰고, 아니면 새로 발급받는다
    private synchronized String accessToken() {
        Instant now = clock.instant();
        boolean hasValidToken = accessToken != null && now.isBefore(tokenExpiresAt);
        if (hasValidToken) {
            return accessToken;
        }
        if (!properties.isConfigured()) {
            throw new BusinessException(ReviewErrorCode.MUSIC_SEARCH_UNAVAILABLE);
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        TokenResponse token;
        try {
            token = restClient.post()
                    .uri(TOKEN_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .headers(headers -> headers.setBasicAuth(properties.clientId(), properties.clientSecret()))
                    .body(form)
                    .retrieve()
                    .body(TokenResponse.class);
        } catch (RestClientException error) {
            throw new BusinessException(ReviewErrorCode.MUSIC_SEARCH_UNAVAILABLE);
        }
        if (token == null || token.accessToken() == null || token.accessToken().isBlank()) {
            throw new BusinessException(ReviewErrorCode.MUSIC_SEARCH_UNAVAILABLE);
        }

        accessToken = token.accessToken();
        tokenExpiresAt = now.plusSeconds(Math.max(token.expiresIn() - TOKEN_REFRESH_MARGIN_SECONDS, 0));
        return accessToken;
    }

    private synchronized void clearAccessToken() {
        accessToken = null;
        tokenExpiresAt = Instant.EPOCH;
    }

    private static MusicTrackResponse toTrack(Item item) {
        String artist = item.artists() == null ? "" : item.artists().stream()
                .filter(Objects::nonNull)
                .map(Artist::name)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(", "));
        // Spotify는 앨범 이미지를 큰 것부터 준다 (보통 640, 300, 64px)
        boolean hasImage = item.album() != null && item.album().images() != null
                && !item.album().images().isEmpty() && item.album().images().get(0) != null;
        String albumImageUrl = hasImage ? item.album().images().get(0).url() : null;
        return new MusicTrackResponse(item.id(), item.name(), artist, albumImageUrl);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("expires_in") long expiresIn
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SearchResult(Tracks tracks) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Tracks(List<Item> items) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Item(String id, String name, List<Artist> artists, Album album) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Artist(String name) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Album(List<Image> images) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Image(String url) {}
}
