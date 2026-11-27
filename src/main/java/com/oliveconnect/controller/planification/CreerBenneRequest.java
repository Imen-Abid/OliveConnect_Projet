package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreerBenneRequest(
        @NotBlank String reference,
        @NotNull @Positive Double capacite) {
}
