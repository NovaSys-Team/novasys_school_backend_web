package com.novasys.school.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Answer of POST /api/auth/refresh: a new access token and the new refresh token that replaces
 * the one just used. The old refresh token stops working the moment this is returned, so the app
 * must save both values together.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TokenPair {

    private String token;
    /** Always "Bearer": the app sends the token as "Authorization: Bearer &lt;token&gt;". */
    private String tokenType;
    /** When the access token stops working, in UTC. */
    private Instant expiresAt;
    private String refreshToken;
    /** When the refresh token stops working, in UTC. After this the parent must sign in again. */
    private Instant refreshExpiresAt;

    public static TokenPair of(IssuedToken access, IssuedToken refresh) {
        return TokenPair.builder()
                .token(access.token())
                .tokenType("Bearer")
                .expiresAt(access.expiresAt())
                .refreshToken(refresh.token())
                .refreshExpiresAt(refresh.expiresAt())
                .build();
    }
}
