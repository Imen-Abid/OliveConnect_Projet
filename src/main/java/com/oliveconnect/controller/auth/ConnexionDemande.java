package com.oliveconnect.controller.auth;

/** POST /api/auth/login request body. */
public record ConnexionDemande(String email, String motDePasse) {
}
