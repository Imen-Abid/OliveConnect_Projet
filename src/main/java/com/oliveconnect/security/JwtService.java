package com.oliveconnect.security;

import lombok.extern.slf4j.Slf4j;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * Issues and validates the project's JWTs. Claims embed userId and role
 * directly in the token (not just the email as subject): JwtAuthenticationFilter
 * builds the Authentication straight from these claims on every request,
 * without a Mongo round-trip -- with the spec's ~100 concurrent users, that's
 * one avoided database read per request, for every request. The trade-off: a
 * role change doesn't take effect until the user's current token expires.
 */
@Slf4j
@Component
public class JwtService {

    private final SecretKey cleSignature;
    private final long dureeValiditeMs;

    public JwtService(@Value("${jwt.secret}") String secret, @Value("${jwt.expiration-ms}") long dureeValiditeMs) {
        if (secret.contains("a-ne-jamais-utiliser-en-production")) {
            // The default from application.yml: fine on a developer machine, but it's public (it's in
            // the repository). The "prod" profile has no default, so production can't end up here.
            log.warn("JWT signé avec le secret de DÉVELOPPEMENT (public). Définissez JWT_SECRET et "
                    + "SPRING_PROFILES_ACTIVE=prod pour un vrai déploiement.");
        }
        this.cleSignature = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.dureeValiditeMs = dureeValiditeMs;
    }

    public String genererToken(String utilisateurId, String email, String role) {
        Date maintenant = new Date();
        Date expiration = new Date(maintenant.getTime() + dureeValiditeMs);
        return Jwts.builder()
                .subject(email)
                .claim("userId", utilisateurId)
                .claim("role", role)
                .issuedAt(maintenant)
                .expiration(expiration)
                .signWith(cleSignature)
                .compact();
    }

    /** Throws io.jsonwebtoken.JwtException (expired, malformed, bad signature, ...) for anything invalid. */
    public Claims validerEtExtraireClaims(String token) {
        return Jwts.parser()
                .verifyWith(cleSignature)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
