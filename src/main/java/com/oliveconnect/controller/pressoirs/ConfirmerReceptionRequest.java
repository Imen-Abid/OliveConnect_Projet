package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.enums.QualiteOlives;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record ConfirmerReceptionRequest(
        @NotBlank String pressoirId,
        @NotBlank String tourneeId,
        @NotNull @Positive Double poidsBrut,
        @NotNull @Positive Double poidsNet,
        @NotNull QualiteOlives qualiteGlobale,
        @PositiveOrZero Double tauxOlivesAbimees,
        @PositiveOrZero Double tauxImpuretes,
        @PositiveOrZero Double indiceMaturite,
        String observation) {
}
