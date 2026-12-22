package com.novasys.school.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Sign-in for the admin pages. This chain handles only /admin/**; everything else
 * (/, static files, /api/tracking) is still handled by the open SecurityConfig chain.
 * CSRF protection and the normal HTTP session stay on.
 */
@Configuration
public class AdminSecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @Order(1)
    public SecurityFilterChain adminFilterChain(HttpSecurity http, AdminUserDetailsService adminUserDetailsService)
            throws Exception {
        http
            .securityMatcher("/admin/**")
            .userDetailsService(adminUserDetailsService)
            .authorizeHttpRequests(auth -> auth
                    .requestMatchers("/admin/sign-in").permitAll()
                    .anyRequest().hasRole("ADMIN"))
            .formLogin(form -> form
                    .loginPage("/admin/sign-in")
                    .usernameParameter("email")
                    .passwordParameter("password")
                    .defaultSuccessUrl("/admin/dashboard")
                    .failureUrl("/admin/sign-in?error=true")
                    .permitAll())
            .rememberMe(remember -> remember
                    .rememberMeParameter("keep")
                    .userDetailsService(adminUserDetailsService))
            .logout(logout -> logout
                    .logoutUrl("/admin/sign-out")
                    .logoutSuccessUrl("/admin/sign-in?signed-out=true"));

        return http.build();
    }
}
