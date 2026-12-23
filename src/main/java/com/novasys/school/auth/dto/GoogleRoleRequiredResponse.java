package com.novasys.school.auth.dto;

/**
 * Answer of POST /api/auth/google when the Google account is valid but has no NovaSys account
 * yet and no role was sent. Nothing was created. The app should ask "parent or driver?" (the
 * Complete profile screen, filled in with this email and name) and then send the same idToken
 * again with the chosen role.
 *
 * @param roleRequired always true; lets the app tell this answer apart from a login answer
 */
public record GoogleRoleRequiredResponse(boolean roleRequired, String email, String fullName) {

    public static GoogleRoleRequiredResponse of(String email, String fullName) {
        return new GoogleRoleRequiredResponse(true, email, fullName);
    }
}
