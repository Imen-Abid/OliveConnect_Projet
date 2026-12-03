package com.oliveconnect.controller.utilisateurs;

import jakarta.validation.constraints.NotBlank;

/** AD02 "modifier...des comptes" for the fields common to every profile -- password changes are a separate, not-yet-built flow (see UtilisateurService). */
public record ModifierProfilRequest(
        @NotBlank String nom,
        @NotBlank String prenom,
        @NotBlank String telephone) {
}
