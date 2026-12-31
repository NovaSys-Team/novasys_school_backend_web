package com.novasys.school.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * The open chain for everything the admin, parent, driver and tracking chains do not handle:
 * sign-in (/api/auth), the public pages and the WebSocket handshake (/ws). The WebSocket itself
 * checks the login token when a client connects: see TrackingChannelInterceptor.
 *
 * <p>Design notes:
 * <ul>
 *   <li>CSRF is disabled globally. We will re-enable it only for
 *       browser form POSTs once the admin UI needs it.</li>
 *   <li>Sessions are STATELESS — the server stores no login
 *       cookie, in line with the JWT plan.</li>
 *   <li>X-Frame-Options is set to <code>SAMEORIGIN</code> so the
 *       same-host SockJS/WebSocket iframe transport (and any
 *       future H2 console) works in a browser.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(cors -> {}) // picks up a CorsConfigurationSource bean when we add one
            .sessionManagement(session ->
                    session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(headers ->
                    headers.frameOptions(frame -> frame.sameOrigin()))
            .authorizeHttpRequests(auth -> auth
                    .anyRequest().permitAll());

        return http.build();
    }
}
