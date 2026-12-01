package com.project.backendapi.security;

import com.project.backendapi.filter.CorrelationFilter;
import com.project.backendapi.filter.DemoAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {
    @Value("${app.security.demo-mode:true}")
    private boolean demoMode;
    @Value("${app.security.audience:}")
    private String audience;
    @Value("${app.security.jwk-set-uri:}")
    private String jwkSetUri;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            CorrelationFilter correlationFilter,
                                            DemoAuthenticationFilter demoFilter) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**",
                                "/actuator/health", "/error").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(correlationFilter, UsernamePasswordAuthenticationFilter.class);

        if (demoMode) {
            http.addFilterBefore(demoFilter, UsernamePasswordAuthenticationFilter.class);
        } else {
            http.oauth2ResourceServer(oauth -> oauth
                    .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                    .jwt(Customizer.withDefaults()));
        }
        return http.build();
    }

    @Bean
    JwtDecoder jwtDecoder(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri:}") String issuer) {
        NimbusJwtDecoder decoder;
        if (jwkSetUri != null && !jwkSetUri.isBlank()) {
            decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
            applyValidators(decoder, issuer);
            return decoder;
        }
        if (issuer == null || issuer.isBlank() || issuer.contains("/common/")) {
            decoder = NimbusJwtDecoder.withJwkSetUri("https://login.microsoftonline.com/common/discovery/v2.0/keys").build();
            return decoder;
        }
        if (issuer.startsWith("http://")) {
            String normalized = issuer.replaceAll("/+$", "");
            decoder = NimbusJwtDecoder.withJwkSetUri(normalized + "/jwks.json").build();
            applyValidators(decoder, issuer);
            return decoder;
        }
        decoder = JwtDecoders.fromIssuerLocation(issuer);
        applyValidators(decoder, issuer);
        return decoder;
    }

    private void applyValidators(NimbusJwtDecoder decoder, String issuer) {
        boolean hasIssuer = issuer != null && !issuer.isBlank() && !issuer.contains("/common/");
        boolean hasAudience = audience != null && !audience.isBlank();
        if (!hasIssuer && !hasAudience) {
            return;
        }
        OAuth2TokenValidator<Jwt> base = hasIssuer
                ? JwtValidators.createDefaultWithIssuer(issuer)
                : JwtValidators.createDefault();
        if (!hasAudience) {
            decoder.setJwtValidator(base);
            return;
        }
        OAuth2TokenValidator<Jwt> audienceValidator = jwt ->
                jwt.getAudience().contains(audience)
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Invalid audience", null));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(base, audienceValidator));
    }
}
