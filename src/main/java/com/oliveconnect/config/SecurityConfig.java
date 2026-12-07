package com.oliveconnect.config;

import com.oliveconnect.security.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Replaces the permitAll placeholder from step 1 with stateless JWT
 * authentication. @EnableMethodSecurity turns on @PreAuthorize, first put to
 * use in step 18's CompteController/InscriptionController/
 * UtilisateurController (hasRole('ADMINISTRATEUR') on the provisioning and
 * account-status endpoints).
 *
 * Three things are genuinely public here: /api/auth/login (step 17),
 * POST /api/inscriptions (step 18's V05/A01 "demander une inscription" --
 * the one action a Visitor with no account at all must be able to reach),
 * and GET /api/vergers/recherche (step 19's V03/V04 "carte publique des
 * vergers"). Everything else falls through to anyRequest().authenticated()
 * and is further narrowed by @PreAuthorize at the method level.
 *
 * CORS: added now that the Angular frontend exists (step 23) -- ng serve
 * (localhost:4200) is a different origin from the API (localhost:8081), and
 * the browser blocks that cross-origin call unless the server explicitly
 * allows it. The allowed origin list is externalised via a property
 * (app.cors.allowed-origins), defaulting to just the dev server, so the
 * production origin can be set via config once deployment (a later step)
 * knows what it actually is, without code changes here.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final List<String> corsAllowedOrigins;
    private final boolean permitPrometheus;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                           @Value("${app.cors.allowed-origins:http://localhost:4200}") List<String> corsAllowedOrigins,
                           @Value("${app.actuator.permit-prometheus:false}") boolean permitPrometheus) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.corsAllowedOrigins = corsAllowedOrigins;
        this.permitPrometheus = permitPrometheus;
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> {
                    auth.requestMatchers("/api/auth/**", "/actuator/health",
                            "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/inscriptions",
                            "/api/inscriptions/verifier-email", "/api/inscriptions/renvoyer-code").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/vergers/recherche").permitAll();
                    // Enabled only inside the private Docker network for Prometheus scraping
                    // (Nginx blocks /actuator/prometheus publicly with HTTP 403).
                    if (permitPrometheus) {
                        auth.requestMatchers("/actuator/prometheus").permitAll();
                    }
                    auth.anyRequest().authenticated();
            })
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            // Without this, Spring Security's default entry point for a request with
            // NO credentials at all returns 403, not 401 -- indistinguishable from an
            // authenticated-but-forbidden response. Caught by an actual HTTP-level test,
            // not something obvious from reading the config alone.
            .exceptionHandling(ex -> ex.authenticationEntryPoint(
                    (request, response, authException) -> response.sendError(HttpServletResponse.SC_UNAUTHORIZED)));
        return http.build();
    }

    private CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(corsAllowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /**
     * Unchanged from step 12: the Service layer hashes Utilisateur.motDePasse
     * through this bean before ever persisting it.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
