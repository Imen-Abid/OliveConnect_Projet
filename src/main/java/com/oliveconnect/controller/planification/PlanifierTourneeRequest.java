package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

/** chefEquipeId is who the diagram's "ChefEquipe '1' --> '0..*' Tournee : dirige" relationship is actually about -- the ResponsableCollecte planning the tournée assigns it to a specific chef d'équipe, rather than ending up "directing" it themselves. */
public record PlanifierTourneeRequest(
        @NotBlank String chefEquipeId,
        @NotNull LocalDate datePrevue,
        @NotEmpty List<String> demandeIds,
        String pressoirId) {
}
