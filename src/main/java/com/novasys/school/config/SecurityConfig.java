package com.novasys.school.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Temporary open security configuration for the tracking module.
 *
 * <p>Everything is permitted today so the team can integrate without
 * fighting auto-generated passwords. This will be replaced with:
 * <ul>
 *   <li>JWT authentication (bearer tokens for mobile + admin web)</li>
 *   <li>Role-based access: PARENT, DRIVER, ADMIN</li>
 *   <li>Trip- and child-ownership checks at the service layer</li>
 * </ul>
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
