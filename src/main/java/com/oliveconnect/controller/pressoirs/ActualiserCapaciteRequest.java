package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.enums.StatutPressoir;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ActualiserCapaciteRequest(
        @NotNull @Positive Double nouvelleCapaciteTotale,
        @NotNull StatutPressoir nouveauStatut) {
}
