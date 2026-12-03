package com.oliveconnect.controller.utilisateurs;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** AD02 "gérer les comptes": an Administrateur provisioning an Agriculteur account directly, bypassing the demande d'inscription flow (e.g. a walk-in registration). */
public record CreationAgriculteurRequest(
        @NotBlank String nom,
        @NotBlank String prenom,
        @NotBlank @Email String email,
        @NotBlank String telephone,
        @NotBlank @Size(min = 8, message = "doit contenir au moins 8 caractères") String motDePasse,
        String numeroAdherent,
        String adresse) {
}
