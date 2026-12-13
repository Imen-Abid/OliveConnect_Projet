package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.enums.StatutPressoir;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** nouvelleCapaciteTotale: daily processing capacity in kg; commentaire is shown to the responsables collecte. */
public record ActualiserCapaciteRequest(
        @NotNull @Positive Double nouvelleCapaciteTotale,
        @NotNull StatutPressoir nouveauStatut,
        @Size(max = 300) String commentaire) {
}
