package com.novasys.school.auth.dto;

import java.time.Instant;

/** A new access token (JWT) or refresh token, and the moment it stops being valid. */
public record IssuedToken(String token, Instant expiresAt) {
}
