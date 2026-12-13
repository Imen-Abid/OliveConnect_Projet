package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;

/**
 * RL08-RL10. dateAffectation is accepted for compatibility but no longer
 * used: an affectation always takes its tournée's date. quantite is optional.
 */
public record AffecterRequest(
        @NotBlank String tourneeId,
        @NotBlank String ressourceId,
        LocalDate dateAffectation,
        @Positive Double quantite) {
}
