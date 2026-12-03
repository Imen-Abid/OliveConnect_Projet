package com.oliveconnect.security;

/**
 * The authenticated principal resolved from a JWT's claims -- what
 * SecurityContextHolder carries for the rest of a request's lifetime, and
 * what a future Controller can access via @AuthenticationPrincipal
 * UtilisateurAuthentifie instead of re-parsing the token or the raw email.
 */
public record UtilisateurAuthentifie(String id, String email, String role) {
}
