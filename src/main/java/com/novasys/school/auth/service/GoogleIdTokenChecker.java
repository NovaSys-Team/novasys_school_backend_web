package com.novasys.school.auth.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.googleapis.auth.oauth2.GooglePublicKeysManager;
import com.google.api.client.json.gson.GsonFactory;
import com.novasys.school.auth.exception.AuthException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.Locale;

/**
 * Checks a Google ID token sent by the app, using Google's own library. A token is accepted only
 * when ALL of these are true:
 * <ul>
 *   <li>its signature was made by one of Google's current keys;</li>
 *   <li>it has not expired (a few minutes of clock difference are allowed);</li>
 *   <li>its issuer is accounts.google.com or https://accounts.google.com;</li>
 *   <li>its audience is our Google Web Client ID (NOVASYS_GOOGLE_CLIENT_ID), so a token made
 *       for another app is refused;</li>
 *   <li>Google says the email address is verified.</li>
 * </ul>
 *
 * The client ID comes only from the environment variable NOVASYS_GOOGLE_CLIENT_ID and is never
 * logged. When it is not set, the server still starts, a warning is logged, and Google sign-in
 * answers with a clean 503 error.
 */
@Component
@Slf4j
public class GoogleIdTokenChecker {

    static final String NOT_CONFIGURED =
            "Google sign-in is not available on this server yet. Please sign in with email and password.";
    static final String INVALID_TOKEN = "Google sign-in failed: the Google token is not valid. Please try again.";
    static final String EMAIL_NOT_VERIFIED =
            "Your Google email address is not verified. Verify it with Google, or sign up with email and password.";
    static final String GOOGLE_UNREACHABLE = "Could not check the Google sign-in right now. Please try again.";

    /** Null when NOVASYS_GOOGLE_CLIENT_ID is not set. */
    private final GoogleIdTokenVerifier verifier;

    public GoogleIdTokenChecker(@Value("${novasys.google.client-id:}") String clientId,
                                GooglePublicKeysManager googleKeys) {
        if (clientId == null || clientId.isBlank()) {
            this.verifier = null;
            log.warn("Google sign-in is NOT configured: NOVASYS_GOOGLE_CLIENT_ID is not set. "
                    + "POST /api/auth/google will answer 503 until it is set.");
        } else {
            this.verifier = new GoogleIdTokenVerifier.Builder(googleKeys)
                    .setAudience(List.of(clientId.strip()))
                    .build();
        }
    }

    /** Returns the verified email and name in the token, or throws an AuthException. */
    public GoogleIdentity check(String idToken) {
        if (verifier == null) {
            throw new AuthException(NOT_CONFIGURED, HttpStatus.SERVICE_UNAVAILABLE);
        }

        GoogleIdToken token;
        try {
            token = GoogleIdToken.parse(GsonFactory.getDefaultInstance(), idToken.strip());
        } catch (IOException | IllegalArgumentException ex) {
            // Not a JWT at all. The token itself is never logged.
            throw new AuthException(INVALID_TOKEN, HttpStatus.UNAUTHORIZED);
        }

        boolean valid;
        try {
            valid = verifier.verify(token);
        } catch (GeneralSecurityException | IOException ex) {
            // Google's keys could not be downloaded or read: not the user's fault.
            log.warn("Could not check a Google ID token: {}", ex.getMessage());
            throw new AuthException(GOOGLE_UNREACHABLE, HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (!valid) {
            throw new AuthException(INVALID_TOKEN, HttpStatus.UNAUTHORIZED);
        }

        GoogleIdToken.Payload payload = token.getPayload();
        String email = payload.getEmail();
        if (email == null || email.isBlank()) {
            throw new AuthException(INVALID_TOKEN, HttpStatus.UNAUTHORIZED);
        }
        if (!Boolean.TRUE.equals(payload.getEmailVerified())) {
            throw new AuthException(EMAIL_NOT_VERIFIED, HttpStatus.FORBIDDEN);
        }
        return new GoogleIdentity(email.strip().toLowerCase(Locale.ROOT), nameOf(payload));
    }

    /** Google's "name", else given + family name, else empty (the caller then uses the email). */
    private static String nameOf(GoogleIdToken.Payload payload) {
        if (payload.get("name") instanceof String name && !name.isBlank()) {
            return name.strip();
        }
        String given = payload.get("given_name") instanceof String g ? g.strip() : "";
        String family = payload.get("family_name") instanceof String f ? f.strip() : "";
        return (given + " " + family).strip();
    }

    /** What we take from a valid Google ID token. */
    public record GoogleIdentity(String email, String fullName) {
    }
}
