package com.novasys.school.auth.dto;

import java.time.Instant;

/** A freshly signed JWT and the moment it stops being valid. */
public record IssuedToken(String token, Instant expiresAt) {
}
