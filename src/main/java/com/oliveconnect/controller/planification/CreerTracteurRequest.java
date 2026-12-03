package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotBlank;

public record CreerTracteurRequest(
        @NotBlank String reference,
        @NotBlank String immatriculation) {
}
