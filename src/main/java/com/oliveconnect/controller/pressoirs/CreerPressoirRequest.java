package com.oliveconnect.controller.pressoirs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** AD05 "gérer les référentiels": an Administrateur creates the pressoir and assigns it to the ResponsablePressoir account that will manage it (the diagram's strict 1-1 Pressoir<->ResponsablePressoir). */
public record CreerPressoirRequest(
        @NotBlank String nom,
        @NotBlank String location,
        @NotBlank String adresse,
        @NotNull @Positive Double capaciteTotale,
        @NotBlank String responsableId) {
}
