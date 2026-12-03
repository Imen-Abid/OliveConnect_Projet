package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotBlank;

public record SignalerIncidentRequest(
        @NotBlank String tourneeId,
        @NotBlank String description,
        @NotBlank String gravite) {
}
