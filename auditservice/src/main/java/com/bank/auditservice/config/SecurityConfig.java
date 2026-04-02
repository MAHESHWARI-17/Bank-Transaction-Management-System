package com.bank.auditservice.config;

import com.bank.auditservice.filter.InternalApiKeyFilter;
import com.bank.auditservice.filter.JwtAuthFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final InternalApiKeyFilter internalApiKeyFilter;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // Internal endpoint for transaction-service to push events — uses API key, no JWT
                .requestMatchers("/api/v1/audit/events").permitAll()
                .requestMatchers("/actuator/**").permitAll()
                // All other endpoints need a valid JWT (CUSTOMER, COMPLIANCE, or ADMIN)
                .anyRequest().authenticated()
            )
            // InternalApiKeyFilter runs first — sets auth for /api/v1/audit/events calls
            .addFilterBefore(internalApiKeyFilter, UsernamePasswordAuthenticationFilter.class)
            // JwtAuthFilter runs second — handles user/compliance/admin calls
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
