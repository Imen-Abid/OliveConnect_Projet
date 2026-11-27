package com.oliveconnect.config;

import com.oliveconnect.security.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletResponse;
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
 * CORS isn't configured here: the frontend doesn't exist yet, so there's no
 * real origin to allow -- guessing at one now would be worse than
 * configuring it properly once the frontend-integration step knows what it
 * actually needs.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                    .requestMatchers("/api/auth/**", "/actuator/health",
                            "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/inscriptions").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/vergers/recherche").permitAll()
                    .anyRequest().authenticated())
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            // Without this, Spring Security's default entry point for a request with
            // NO credentials at all returns 403, not 401 -- indistinguishable from an
            // authenticated-but-forbidden response. Caught by an actual HTTP-level test,
            // not something obvious from reading the config alone.
            .exceptionHandling(ex -> ex.authenticationEntryPoint(
                    (request, response, authException) -> response.sendError(HttpServletResponse.SC_UNAUTHORIZED)));
        return http.build();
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
