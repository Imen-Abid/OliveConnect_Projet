package com.oliveconnect.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Deliberately does NOT use Spring Security's UserDetailsService/
 * DaoAuthenticationProvider machinery -- that ceremony exists to bridge a
 * stored-credential lookup into Spring Security's session-based
 * authentication flow, neither of which this stateless API needs. Login
 * (AuthController) already goes straight through
 * UtilisateurService.verifierIdentifiants (step 12); this filter mirrors
 * that simplicity by building the Authentication directly from the token's
 * own claims instead of re-querying Mongo on every request.
 *
 * The one exception: TokenRevocationRegistry (added after a review) is
 * still checked on every request, but it's an in-memory O(1) lookup, not a
 * database round-trip -- so the original no-DB-hit-per-request design goal
 * holds, while a deactivated account's token stops working immediately
 * instead of staying valid until it expires.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final TokenRevocationRegistry tokenRevocationRegistry;

    public JwtAuthenticationFilter(JwtService jwtService, TokenRevocationRegistry tokenRevocationRegistry) {
        this.jwtService = jwtService;
        this.tokenRevocationRegistry = tokenRevocationRegistry;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            try {
                Claims claims = jwtService.validerEtExtraireClaims(token);
                UtilisateurAuthentifie principal = new UtilisateurAuthentifie(
                        claims.get("userId", String.class), claims.getSubject(), claims.get("role", String.class));

                if (tokenRevocationRegistry.estRevoque(principal.id())) {
                    SecurityContextHolder.clearContext();
                    filterChain.doFilter(request, response);
                    return;
                }

                List<GrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_" + principal.role()));
                var authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (JwtException | IllegalArgumentException e) {
                // Token invalide, expiré ou malformé : le contexte reste non authentifié ;
                // la chaîne de sécurité renverra 401/403 pour les endpoints qui l'exigent.
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
