package com.preen.preen_backend.review.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 음악 검색에 쓰는 Spotify 앱 키 (서버 전용, .env의 SPOTIFY_CLIENT_ID·SPOTIFY_CLIENT_SECRET) */
@ConfigurationProperties("app.review.spotify")
public record SpotifyProperties(String clientId, String clientSecret) {

    /** 두 키가 모두 채워져 있는지 */
    public boolean isConfigured() {
        return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
    }
}
