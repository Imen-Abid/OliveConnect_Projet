package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.enums.QualiteOlives;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * RP03-RP06. Either poidsBrut/poidsNet (the whole delivery) or pesees (one per
 * verger or per benne, RP04): with pesees, the totals are their sums.
 */
public record ConfirmerReceptionRequest(
        @NotBlank String pressoirId,
        @NotBlank String tourneeId,
        @Positive Double poidsBrut,
        @Positive Double poidsNet,
        @Valid @Size(max = 50) List<PeseeVergerRequest> pesees,
        @NotNull QualiteOlives qualiteGlobale,
        @PositiveOrZero @Max(100) Double tauxOlivesAbimees,
        @PositiveOrZero @Max(100) Double tauxImpuretes,
        @PositiveOrZero Double indiceMaturite,
        @Size(max = 500) String observation) {
}
