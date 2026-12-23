package com.novasys.school.auth.controller;

import com.novasys.school.auth.dto.GoogleRoleRequiredResponse;
import com.novasys.school.auth.dto.GoogleSignInRequest;
import com.novasys.school.auth.dto.GoogleSignInResult;
import com.novasys.school.auth.dto.LoginRequest;
import com.novasys.school.auth.dto.LoginResponse;
import com.novasys.school.auth.dto.RegisterRequest;
import com.novasys.school.auth.dto.RegisterResponse;
import com.novasys.school.auth.service.AuthService;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    static final String LOGIN_SUCCESSFUL = "Login successful";
    static final String ROLE_REQUIRED = "Choose PARENT or DRIVER to finish creating your account.";

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<RegisterResponse>> register(@Valid @RequestBody RegisterRequest request) {
        RegisterResponse account = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(account, "Registration successful"));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse session = authService.login(request);
        return ResponseEntity.ok(ApiResponse.ok(session, LOGIN_SUCCESSFUL));
    }

    /**
     * Sign in with Google. Answers:
     * <ul>
     *   <li>200 "Login successful": existing account; data is the same LoginResponse as /login.</li>
     *   <li>201 "Registration successful": new account created; data is a LoginResponse.</li>
     *   <li>200 with data.roleRequired = true: no account yet and no role sent; nothing created.</li>
     *   <li>Errors (ApiResponse with success = false): 400 bad body or role, 401 invalid token,
     *       403 unverified email or ADMIN, 409 email taken at the same moment, 503 Google sign-in
     *       not set up or Google unreachable.</li>
     * </ul>
     */
    @PostMapping("/google")
    public ResponseEntity<? extends ApiResponse<?>> google(@Valid @RequestBody GoogleSignInRequest request) {
        return switch (authService.googleSignIn(request)) {
            case GoogleSignInResult.SignedIn(LoginResponse session) ->
                    ResponseEntity.ok(ApiResponse.ok(session, LOGIN_SUCCESSFUL));
            case GoogleSignInResult.Registered(LoginResponse session) ->
                    ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(session, "Registration successful"));
            case GoogleSignInResult.RoleRequired(GoogleRoleRequiredResponse details) ->
                    ResponseEntity.ok(ApiResponse.ok(details, ROLE_REQUIRED));
        };
    }
}
