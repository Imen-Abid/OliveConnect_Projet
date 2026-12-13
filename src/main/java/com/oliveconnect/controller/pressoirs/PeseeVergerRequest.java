package com.oliveconnect.controller.pressoirs;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** RP04/RP05: one weighing at reception; demandeId null for a benne weighed as a whole. */
public record PeseeVergerRequest(
        String demandeId,
        @NotNull @Positive Double poidsBrut,
        @NotNull @Positive Double poidsNet) {
}
