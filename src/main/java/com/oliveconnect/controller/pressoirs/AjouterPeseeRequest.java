package com.oliveconnect.controller.pressoirs;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** demandeId optional: the verger weighed (RP04). */
public record AjouterPeseeRequest(
        @NotNull @Positive Double poidsBrut,
        @NotNull @Positive Double poidsNet,
        String demandeId) {
}
