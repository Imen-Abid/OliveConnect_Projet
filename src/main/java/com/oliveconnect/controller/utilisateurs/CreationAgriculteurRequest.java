package com.oliveconnect.controller.utilisateurs;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** AD02 "gérer les comptes": an Administrateur provisioning an Agriculteur account directly, bypassing the demande d'inscription flow (e.g. a walk-in registration). */
public record CreationAgriculteurRequest(
        @NotBlank String nom,
        @NotBlank String prenom,
        @NotBlank @Email String email,
        @NotBlank String telephone,
        String numeroAdherent,
        String adresse) {
}
