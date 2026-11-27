package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.enums.QualiteOlives;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record EnregistrerQualiteRequest(
        @NotNull QualiteOlives qualiteGlobale,
        @PositiveOrZero Double tauxOlivesAbimees,
        @PositiveOrZero Double tauxImpuretes) {
}
