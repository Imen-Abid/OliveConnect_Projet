package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;

public record AffecterRequest(
        @NotBlank String tourneeId,
        @NotBlank String ressourceId,
        @NotNull LocalDate dateAffectation,
        @NotNull @Positive Double quantite) {
}
