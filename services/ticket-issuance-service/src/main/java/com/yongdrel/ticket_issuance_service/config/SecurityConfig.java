package com.yongdrel.ticket_issuance_service.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import jakarta.servlet.DispatcherType;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http
    ) throws Exception {

        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )
                .authorizeHttpRequests(auth -> auth
        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()

        .requestMatchers(
                "/actuator/health",
                "/actuator/info"
        ).permitAll()

        .requestMatchers(
                HttpMethod.GET,
                "/api/tickets/me",
                "/api/tickets/*"
        ).authenticated()

                .requestMatchers(
                HttpMethod.GET,
                "/internal/tickets/eligible",
                "/internal/tickets/draw-candidates",
                "/internal/tickets/user-events",
                "/internal/tickets/numbers"
        ).permitAll()

        .requestMatchers(HttpMethod.PUT, "/internal/tickets/draw-metadata").permitAll()

.anyRequest().denyAll()
)
                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(jwt -> {})
                )
                .build();
    }
}
