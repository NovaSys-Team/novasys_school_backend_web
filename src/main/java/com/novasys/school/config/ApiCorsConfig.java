package com.novasys.school.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

/**
 * CORS rules for the mobile/web app APIs: which web pages may call the paths in API_PATHS (the
 * auth, parent, driver and tracking APIs, and uploaded files) from a browser, for example the
 * Flutter app running in Chrome on http://localhost:53000.
 *
 * Spring Security's .cors() (in SecurityConfig and the parent, driver and tracking security
 * configs) finds this bean by its name "corsConfigurationSource". Only the paths below are
 * registered, so every other path (/ws/**, /admin/**) gets no CORS rules from here and behaves
 * as before.
 *
 * The allowed origins come from the setting novasys.cors.allowed-origins (comma-separated
 * patterns). The "*" origin (any website) is refused on purpose.
 */
@Configuration
public class ApiCorsConfig {

    static final List<String> API_PATHS = List.of("/api/auth/**", "/api/parent/**", "/api/driver/**",
            "/api/tracking/**", "/uploads/**");

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${novasys.cors.allowed-origins:http://localhost:*,http://127.0.0.1:*}") String[] allowedOrigins) {
        List<String> origins = Arrays.stream(allowedOrigins)
                .map(String::strip)
                .filter(origin -> !origin.isEmpty())
                .toList();
        if (origins.contains("*")) {
            throw new IllegalStateException("novasys.cors.allowed-origins must not contain \"*\" (any website). "
                    + "List the allowed origins instead, for example http://localhost:*");
        }

        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        // The app sends its login token in the Authorization header, not in a cookie.
        config.setAllowCredentials(false);
        config.setMaxAge(Duration.ofHours(1));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        API_PATHS.forEach(path -> source.registerCorsConfiguration(path, config));
        return source;
    }
}
