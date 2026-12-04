package com.oliveconnect.controller.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The token from the invitation link + the password the person chooses for their new account. */
public record ActivationCompteRequest(
        @NotBlank String token,
        @NotBlank @Size(min = 8, message = "doit contenir au moins 8 caractères") String motDePasse) {
}
