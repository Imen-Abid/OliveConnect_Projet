package com.oliveconnect.controller.auth;

/** POST /api/auth/login response body. */
public record ConnexionReponse(String token, String utilisateurId, String nom, String prenom, String role) {
}
