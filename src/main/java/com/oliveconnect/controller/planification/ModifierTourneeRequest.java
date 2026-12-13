package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

/** RC09/RC15: the whole new plan of a PLANIFIEE tournée (date, chef d'équipe, demandes). */
public record ModifierTourneeRequest(
        @NotBlank String chefEquipeId,
        @NotNull LocalDate datePrevue,
        @NotEmpty List<String> demandeIds,
        String pressoirId) {
}
