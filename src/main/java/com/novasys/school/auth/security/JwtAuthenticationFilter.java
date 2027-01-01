package com.novasys.school.auth.security;

import com.novasys.school.auth.service.JwtService;
import com.novasys.school.entity.enums.Role;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Reads "Authorization: Bearer &lt;token&gt;" and, when the token is valid, tells Spring Security
 * who the caller is (user id, email and role). A missing or invalid token never causes an error
 * here: the request simply continues unauthenticated and the security chain answers 401.
 *
 * <p>Not a Spring bean on purpose: Spring Boot would otherwise run every Filter bean for every
 * request. ParentApiSecurityConfig, DriverApiSecurityConfig and TrackingApiSecurityConfig each
 * create their own, so it only runs in those three chains.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** Request attribute set when a token was sent but was not valid, so the 401 can say so. */
    public static final String INVALID_TOKEN_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".INVALID_TOKEN";

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (header != null && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            Optional<AuthenticatedUser> user = jwtService.validateToken(token).flatMap(this::toAuthenticatedUser);

            if (user.isPresent()) {
                authenticate(user.get(), request);
            } else {
                request.setAttribute(INVALID_TOKEN_ATTRIBUTE, Boolean.TRUE);
            }
        }

        chain.doFilter(request, response);
    }

    private void authenticate(AuthenticatedUser user, HttpServletRequest request) {
        UsernamePasswordAuthenticationToken authentication = UsernamePasswordAuthenticationToken.authenticated(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name())));
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }

    /** Turns token claims into a user; empty if the subject is not a number or the role is unknown. */
    private Optional<AuthenticatedUser> toAuthenticatedUser(Claims claims) {
        try {
            Long id = Long.valueOf(claims.getSubject());
            Role role = Role.valueOf(claims.get(JwtService.CLAIM_ROLE, String.class));
            String email = claims.get(JwtService.CLAIM_EMAIL, String.class);
            return Optional.of(new AuthenticatedUser(id, email, role));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }
}
