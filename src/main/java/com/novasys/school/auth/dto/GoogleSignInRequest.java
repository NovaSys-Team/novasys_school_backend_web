package com.novasys.school.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Body of POST /api/auth/google. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoogleSignInRequest {

    /** The ID token the app got from Google Sign-In. Real ones are about 1 to 1.5 KB. */
    @NotBlank(message = "Google ID token is required")
    @Size(max = 8192, message = "Google ID token is too long")
    private String idToken;

    /**
     * Optional. Needed only the first time (no account yet): PARENT or DRIVER.
     * Ignored for an existing account. Checked in AuthService so ADMIN gets a clear message.
     */
    private String role;
}
