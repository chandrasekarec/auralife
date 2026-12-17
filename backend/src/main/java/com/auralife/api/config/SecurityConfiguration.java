package com.auralife.api.config;

import com.auralife.api.service.AuditTrailService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {
    private static final Logger LOGGER = LoggerFactory.getLogger(SecurityConfiguration.class);

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuditTrailService audit) throws Exception {
        return http
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .addFilterBefore(new AuditCorrelationFilter(), BearerTokenAuthenticationFilter.class)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers("/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/logout").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/wellness/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/programs/**", "/api/v1/public/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/appointments/availability").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/signatures/verify/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/webhooks/notifications/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/public/feedback/*/submit").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/appointments", "/api/v1/appointments/camp", "/api/v1/appointments/voice-extract", "/api/v1/appointments/voice-transcribe", "/api/v1/contact", "/api/v1/testimonials").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/actuator/health/**").permitAll()
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/v1/lead/**").hasRole("LEAD_PRACTITIONER")
                .requestMatchers("/api/v1/healer/**").hasRole("HEALER")
                .requestMatchers("/api/v1/customer/**").hasRole("CUSTOMER")
                .anyRequest().authenticated())
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, failure) -> {
                    recordSecurityFailure(audit, request, "AUTHENTICATION_DENIED", null);
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                })
                .accessDeniedHandler((request, response, failure) -> {
                    UUID actorId = authenticatedUserId();
                    recordSecurityFailure(audit, request, "ACCESS_DENIED", actorId);
                    response.sendError(HttpServletResponse.SC_FORBIDDEN);
                }))
            .oauth2ResourceServer(resourceServer -> resourceServer
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
            .build();
    }

    private UUID authenticatedUserId() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder
            .getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal()
            instanceof org.springframework.security.oauth2.jwt.Jwt jwt)) return null;
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private void recordSecurityFailure(AuditTrailService audit, HttpServletRequest request,
        String action, UUID actorId) {
        if (!request.getRequestURI().startsWith("/api/v1/")) return;
        try {
            String requestId = request.getAttribute(AuditTrailWebConfiguration.REQUEST_ID_ATTRIBUTE)
                instanceof String value ? value : request.getHeader("X-Request-Id");
            audit.record(actorId, action, "SECURITY", null, null,
                Map.of("method", request.getMethod(), "path", request.getRequestURI()), null,
                "FAILURE", requestId, request.getRemoteAddr(),
                request.getHeader("User-Agent"));
        } catch (RuntimeException auditFailure) {
            LOGGER.error("Could not record security event for request {}", request.getRequestURI(),
                auditFailure);
        }
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
        authoritiesConverter.setAuthoritiesClaimName("roles");
        authoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
        return converter;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
        @Value("${app.cors.allowed-origins}") String allowedOrigins
    ) {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
            .map(origin -> origin.trim())
            .filter(origin -> !origin.isEmpty())
            .toList();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
            "Authorization", "Content-Type", "Accept", "Idempotency-Key", "X-Request-Id"));
        configuration.setExposedHeaders(List.of("Location", "X-Request-Id"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
