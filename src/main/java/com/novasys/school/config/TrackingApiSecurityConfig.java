package com.novasys.school.config;

import com.novasys.school.auth.security.JsonAccessDeniedHandler;
import com.novasys.school.auth.security.JsonAuthenticationEntryPoint;
import com.novasys.school.auth.security.JwtAuthenticationFilter;
import com.novasys.school.auth.service.JwtService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * Security for the tracking API (/api/tracking/**): every request needs a valid JWT, and each
 * endpoint is limited to the roles that use it. It runs after the admin, parent and driver chains
 * and before the open SecurityConfig chain.
 *
 * <p>This only checks the role. Whether the trip, route or child belongs to the caller is checked
 * by {@link com.novasys.school.tracking.security.TrackingAccessService}.
 */
@Configuration
public class TrackingApiSecurityConfig {

    static final String WRONG_ROLE = "Your account type cannot use this tracking feature.";

    @Bean
    @Order(4)
    public SecurityFilterChain trackingApiFilterChain(HttpSecurity http, JwtService jwtService,
                                                      ObjectMapper objectMapper) throws Exception {
        http
            .securityMatcher("/api/tracking/**")
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(session ->
                    session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                    // Only the driver's phone sends the bus position.
                    .requestMatchers(HttpMethod.POST, "/api/tracking/location").hasRole("DRIVER")

                    // The way between two places the caller already knows; nothing is saved.
                    .requestMatchers(HttpMethod.POST, "/api/tracking/road-route")
                            .hasAnyRole("DRIVER", "PARENT", "ADMIN")

                    // A parent asks which running trips their own children are on.
                    .requestMatchers(HttpMethod.GET, "/api/tracking/my-trips").hasRole("PARENT")

                    // Absences are reported by the parent.
                    .requestMatchers(HttpMethod.POST, "/api/tracking/trips/**").hasAnyRole("PARENT", "ADMIN")

                    // The full track shows every child's street, so parents do not get it.
                    .requestMatchers(HttpMethod.GET, "/api/tracking/trips/*/location/history")
                            .hasAnyRole("DRIVER", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/tracking/trips/**")
                            .hasAnyRole("DRIVER", "PARENT", "ADMIN")

                    // Drivers read, reorder and recalculate their own route; admins manage routes.
                    .requestMatchers(HttpMethod.GET, "/api/tracking/routes/**", "/api/tracking/geofences/**")
                            .hasAnyRole("DRIVER", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/tracking/routes/*/stops/reorder",
                            "/api/tracking/routes/*/build").hasAnyRole("DRIVER", "ADMIN")
                    .anyRequest().hasRole("ADMIN"))
            .exceptionHandling(errors -> errors
                    .authenticationEntryPoint(new JsonAuthenticationEntryPoint(objectMapper))
                    .accessDeniedHandler(new JsonAccessDeniedHandler(objectMapper, WRONG_ROLE)))
            .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
