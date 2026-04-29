package com.mouse.insighta.hng.cli.model;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import com.fasterxml.jackson.annotation.JsonProperty;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Credentials {
    @JsonProperty("access_token")
    private String accessToken;

    @JsonProperty("refresh_token")
    private String refreshToken;

    private String username;

    @JsonProperty("avatar_url")
    private String avatarUrl;

    @JsonProperty("expires_at")
    private long expiresAt;

    private String role;

    public boolean isExpired() {
        return System.currentTimeMillis() >= expiresAt;
    }

    public boolean needsRefresh() {
        // Refresh if expires in less than 1 minute
        return System.currentTimeMillis() + 60000 >= expiresAt;
    }
}
