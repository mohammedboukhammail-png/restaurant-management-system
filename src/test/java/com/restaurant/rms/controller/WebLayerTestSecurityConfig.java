package com.restaurant.rms.controller;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

/**
 * Security setup for {@code @WebMvcTest} controller tests.
 *
 * <p>{@code @WebMvcTest} does not load the application's {@code SecurityConfig}
 * (it needs the database-backed user service), so by default every endpoint
 * required a login and every {@code @PreAuthorize} rule was ignored. This
 * configuration reproduces the REST rules of {@code SecurityConfig}: the auth
 * endpoints and menu reads are public, everything else needs a login (401),
 * and method security is enabled so role checks return 403.</p>
 */
@TestConfiguration
@EnableMethodSecurity
public class WebLayerTestSecurityConfig {

    @Bean
    SecurityFilterChain webLayerTestFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.ignoringRequestMatchers("/api/v1/auth/**"))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/v1/auth/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/menu/**", "/api/v1/categories/**").permitAll()
                .anyRequest().authenticated())
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        return http.build();
    }
}
