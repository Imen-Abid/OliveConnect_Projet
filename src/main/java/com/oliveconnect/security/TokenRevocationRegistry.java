package com.oliveconnect.security;

import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Closes a real gap flagged in a review: JwtAuthenticationFilter trusts a
 * token's own claims and never re-queries Mongo, which is deliberate for
 * performance (see JwtService) -- but it meant a deactivated account's
 * EXISTING token kept authenticating successfully for up to
 * jwt.expiration-ms (8h by default), since nothing checked "is this account
 * still active" per request.
 *
 * This is the smallest fix that doesn't undo the original performance
 * trade-off: an in-memory, O(1) set of revoked user ids, populated the
 * instant UtilisateurService#desactiverCompte runs, checked by the filter
 * on every request -- no database round-trip added, just a local lookup.
 *
 * Explicit limitation, matching this project's actual deployment shape (one
 * backend instance -- see the planning doc's own "inutile avec une seule
 * instance" reasoning for Redis/RabbitMQ): this registry does NOT survive
 * an app restart and does NOT replicate across multiple instances. A
 * multi-instance deployment would need this backed by something shared
 * (Redis, a "securityStamp"/"tokenValidAfter" field compared against the
 * token's issuedAt claim, etc.) instead of a local ConcurrentHashMap.
 */
@Component
public class TokenRevocationRegistry {

    private final Set<String> utilisateurIdsRevoques = ConcurrentHashMap.newKeySet();

    public void revoquer(String utilisateurId) {
        utilisateurIdsRevoques.add(utilisateurId);
    }

    public void reactiver(String utilisateurId) {
        utilisateurIdsRevoques.remove(utilisateurId);
    }

    public boolean estRevoque(String utilisateurId) {
        return utilisateurIdsRevoques.contains(utilisateurId);
    }
}
