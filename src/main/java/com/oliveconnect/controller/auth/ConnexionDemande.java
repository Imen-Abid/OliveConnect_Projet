package com.oliveconnect.controller.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * POST /api/auth/login request body. @NotBlank + @Valid on the controller
 * (added after a review: spring-boot-starter-validation has been a project
 * dependency since the original scaffold but was never actually used --
 * without this, a blank/missing email or password fell through all the way
 * to verifierIdentifiants() and came back as a generic 401 instead of a
 * clean 400 pointing at the actual missing field).
 */
public record ConnexionDemande(@NotBlank(message = "L'email est requis.") String email,
                                @NotBlank(message = "Le mot de passe est requis.") String motDePasse) {
}
