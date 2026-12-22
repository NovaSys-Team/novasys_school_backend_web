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
 * Security for the parent mobile API. This chain handles only /api/parent/**: every request needs
 * a valid JWT ("Authorization: Bearer &lt;token&gt;") from a PARENT account. It runs after the admin
 * chain (order 1) and before the open SecurityConfig chain, which still handles everything else.
 * No session and no CSRF token: each request proves who it is with its JWT. Errors are ApiResponse JSON.
 */
@Configuration
public class ParentApiSecurityConfig {

    static final String PARENT_ONLY = "This endpoint is only for parent accounts.";

    @Bean
    @Order(2)
    public SecurityFilterChain parentApiFilterChain(HttpSecurity http, JwtService jwtService,
                                                    ObjectMapper objectMapper) throws Exception {
        http
            .securityMatcher("/api/parent/**")
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(session ->
                    session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                    .anyRequest().hasRole("PARENT"))
            .exceptionHandling(errors -> errors
                    .authenticationEntryPoint(new JsonAuthenticationEntryPoint(objectMapper))
                    .accessDeniedHandler(new JsonAccessDeniedHandler(objectMapper, PARENT_ONLY)))
            .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
