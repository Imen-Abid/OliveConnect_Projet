package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotBlank;

public record CreerOuvrierRequest(
        @NotBlank String reference,
        @NotBlank String nom,
        @NotBlank String prenom,
        @NotBlank String role) {
}
