package com.oliveconnect.controller.utilisateurs;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Shared shape for the four profiles with no subtype-specific field: ResponsableCollecte, ResponsableLogistique, ResponsablePressoir, Administrateur. */
public record CreationCompteRequest(
        @NotBlank String nom,
        @NotBlank String prenom,
        @NotBlank @Email String email,
        @NotBlank String telephone) {
}
