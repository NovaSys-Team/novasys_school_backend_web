package com.novasys.school.config;

import com.novasys.school.auth.security.JsonAccessDeniedHandler;
import com.novasys.school.auth.security.JsonAuthenticationEntryPoint;
import com.novasys.school.auth.security.JwtAuthenticationFilter;
import com.novasys.school.auth.service.JwtService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * Added by the Payment module for the driver payout endpoints, following
 * Kavindu's parent chain pattern (see {@link ParentApiSecurityConfig}).
 *
 * <p>Security for the driver mobile API. This chain handles only /api/driver/**: every request needs
 * a valid JWT ("Authorization: Bearer &lt;token&gt;") from a DRIVER account. It runs after the admin
 * chain (order 1) and the parent chain (order 2), and before the open SecurityConfig chain, which
 * still handles everything else.
 * No session and no CSRF token: each request proves who it is with its JWT. Errors are ApiResponse JSON.
 */
@Configuration
public class DriverApiSecurityConfig {

    static final String DRIVER_ONLY = "This endpoint is only for driver accounts.";

    @Bean
    @Order(3)
    public SecurityFilterChain driverApiFilterChain(HttpSecurity http, JwtService jwtService,
                                                    ObjectMapper objectMapper) throws Exception {
        http
            .securityMatcher("/api/driver/**")
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(session ->
                    session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                    .anyRequest().hasRole("DRIVER"))
            .exceptionHandling(errors -> errors
                    .authenticationEntryPoint(new JsonAuthenticationEntryPoint(objectMapper))
                    .accessDeniedHandler(new JsonAccessDeniedHandler(objectMapper, DRIVER_ONLY)))
            .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
