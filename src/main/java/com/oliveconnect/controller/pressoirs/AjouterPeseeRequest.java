package com.oliveconnect.controller.pressoirs;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AjouterPeseeRequest(
        @NotNull @Positive Double poidsBrut,
        @NotNull @Positive Double poidsNet) {
}
