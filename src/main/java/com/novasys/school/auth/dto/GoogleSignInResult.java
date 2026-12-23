package com.novasys.school.auth.dto;

/** What AuthService.googleSignIn did: signed someone in, created an account, or needs a role. */
public sealed interface GoogleSignInResult {

    /** An existing PARENT or DRIVER account was signed in. */
    record SignedIn(LoginResponse session) implements GoogleSignInResult {
    }

    /** A new account was created from the Google profile and signed in. */
    record Registered(LoginResponse session) implements GoogleSignInResult {
    }

    /** No account yet and no role sent: nothing was created. */
    record RoleRequired(GoogleRoleRequiredResponse details) implements GoogleSignInResult {
    }
}
